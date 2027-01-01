package io.prouzal.app.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.prouzal.kernel.outbox.OutboxService;
import io.prouzal.kernel.audit.AuditService;
import org.springframework.beans.factory.annotation.Autowired;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.*;

import static org.springframework.http.HttpStatus.*;

@RestController
@RequestMapping("/api/v1")
public class OnlineClassController {
    private static final int MAX_PAGE_SIZE = 100;
    private final JdbcTemplate jdbc;
    private final ObjectMapper json;
    private final String livekitUrl;
    private final String livekitApiKey;
    private final String livekitApiSecret;
    private final OutboxService outbox;
    private final AuditService audit;

    @Autowired
    public OnlineClassController(JdbcTemplate jdbc, ObjectMapper json,
            @Value("${prouzal.livekit.url:}") String livekitUrl,
            @Value("${prouzal.livekit.api-key:}") String livekitApiKey,
            @Value("${prouzal.livekit.api-secret:}") String livekitApiSecret,
            OutboxService outbox, AuditService audit) {
        this.jdbc = jdbc;
        this.json = json;
        this.livekitUrl = livekitUrl == null ? "" : livekitUrl.trim();
        this.livekitApiKey = livekitApiKey == null ? "" : livekitApiKey.trim();
        this.livekitApiSecret = livekitApiSecret == null ? "" : livekitApiSecret.trim();
        this.outbox = outbox;
        this.audit = audit;
    }

    OnlineClassController(JdbcTemplate jdbc, ObjectMapper json, String livekitUrl,
            String livekitApiKey, String livekitApiSecret, OutboxService outbox) {
        this(jdbc, json, livekitUrl, livekitApiKey, livekitApiSecret, outbox, null);
    }

    OnlineClassController(JdbcTemplate jdbc, ObjectMapper json, String livekitUrl,
            String livekitApiKey, String livekitApiSecret) {
        this(jdbc, json, livekitUrl, livekitApiKey, livekitApiSecret, null, null);
    }

    private void recordAudit(String actor, String action, String entityType, String entityId, String details) {
        if (audit != null) {
            audit.record(actor, action, entityType, entityId, "SUCCESS", null, details);
        }
    }

    private void recordAnalyticsEvent(String aggregateId, String eventType) {
        if (outbox != null) {
            outbox.append("ONLINE_SESSION", aggregateId, eventType, "{}");
        }
    }

    @PostMapping("/teacher/classes/{classId}/online-sessions")
    @PreAuthorize("hasRole('TEACHER')")
    @ResponseStatus(CREATED)
    @Transactional
    public SessionView create(@PathVariable String classId, @Valid @RequestBody CreateSessionRequest request,
                              JwtAuthenticationToken authentication) {
        validateId(classId);
        validateId(request.courseId());
        String teacher = subject(authentication);
        Integer assigned = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='TEACHER'",
                Integer.class, classId, teacher);
        if (assigned == null || assigned == 0) throw new ResponseStatusException(NOT_FOUND);
        Integer course = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_COURSES WHERE CLASSROOM_ID=? AND COURSE_ID=?",
                Integer.class, classId, request.courseId());
        if (course == null || course == 0) throw new ResponseStatusException(CONFLICT, "Course is not assigned to this classroom");
        Instant starts = request.startsAt();
        Instant ends = request.endsAt();
        if (!ends.isAfter(starts) || ends.isBefore(Instant.now().minus(Duration.ofMinutes(1))))
            throw new ResponseStatusException(BAD_REQUEST, "Invalid session time range");
        String id = UUID.randomUUID().toString();
        String room = "pz-" + id.replace("-", "");
        jdbc.update("INSERT INTO SCHOOL_ONLINE_SESSIONS (ID,CLASSROOM_ID,COURSE_ID,TITLE,ROOM_NAME,STATUS,STARTS_AT,ENDS_AT,CREATED_BY,CREATED_AT,UPDATED_AT) VALUES (?,?,?,?,?,'SCHEDULED',?,?,?,?,?)",
                id, classId, request.courseId(), request.title().trim(), room, Timestamp.from(starts), Timestamp.from(ends), teacher, Timestamp.from(Instant.now()), Timestamp.from(Instant.now()));
        recordAnalyticsEvent(id, "online.session.scheduled");
        recordAudit(teacher, "ONLINE_SESSION_SCHEDULED", "ONLINE_SESSION", id,
                "classroomId=" + classId + ";courseId=" + request.courseId());
        return new SessionView(id, classId, request.courseId(), request.title().trim(), room, "SCHEDULED", starts, ends, teacher, 0);
    }

    @GetMapping("/teacher/online-sessions")
    @PreAuthorize("hasRole('TEACHER')")
    public Page<SessionView> teacherSessions(JwtAuthenticationToken authentication,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q) {
        String teacher = subject(authentication);
        validatePage(page, size);
        String term = normalizeSearch(q);
        String where = " WHERE EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=s.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER')"
                + (term.isEmpty() ? "" : " AND LOWER(s.TITLE) LIKE ? ESCAPE '\\'");
        List<Object> args = new ArrayList<>();
        args.add(teacher);
        if (!term.isEmpty()) args.add("%" + escapeLike(term.toLowerCase(Locale.ROOT)) + "%");
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_ONLINE_SESSIONS s" + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add((long) page * size);
        pageArgs.add(size);
        List<SessionView> rows = jdbc.query(selectSession() + where + " ORDER BY s.STARTS_AT DESC,s.ID OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (r,n) -> mapSession(r), pageArgs.toArray());
        return page(rows, page, size, total == null ? 0 : total);
    }

    @GetMapping("/me/online-sessions")
    @PreAuthorize("hasRole('LEARNER')")
    public Page<SessionView> learnerSessions(JwtAuthenticationToken authentication,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
            @RequestParam(required = false) String q) {
        String learner = subject(authentication);
        validatePage(page, size);
        String term = normalizeSearch(q);
        String where = " WHERE EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=s.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='LEARNER')"
                + (term.isEmpty() ? "" : " AND LOWER(s.TITLE) LIKE ? ESCAPE '\\'");
        List<Object> args = new ArrayList<>();
        args.add(learner);
        if (!term.isEmpty()) args.add("%" + escapeLike(term.toLowerCase(Locale.ROOT)) + "%");
        Integer total = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_ONLINE_SESSIONS s" + where, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add((long) page * size);
        pageArgs.add(size);
        List<SessionView> rows = jdbc.query(selectSession() + where + " ORDER BY s.STARTS_AT DESC,s.ID OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (r,n) -> mapSession(r), pageArgs.toArray());
        return page(rows, page, size, total == null ? 0 : total);
    }

    @PostMapping("/teacher/online-sessions/{sessionId}/start")
    @PreAuthorize("hasRole('TEACHER')")
    @Transactional
    public SessionView start(@PathVariable String sessionId, JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        validateId(sessionId);
        int changed = jdbc.update("UPDATE SCHOOL_ONLINE_SESSIONS SET STATUS='LIVE',UPDATED_AT=SYSTIMESTAMP WHERE ID=? AND STATUS='SCHEDULED' AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=SCHOOL_ONLINE_SESSIONS.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER')",
                sessionId, teacher);
        if (changed == 0) throw new ResponseStatusException(CONFLICT, "Session cannot be started or is not assigned to this teacher");
        SessionView session = findSession(sessionId);
        prepareAutomaticAttendance(session, teacher);
        recordAnalyticsEvent(sessionId, "online.session.started");
        recordAudit(teacher, "ONLINE_SESSION_STARTED", "ONLINE_SESSION", sessionId, "status=LIVE");
        return session;
    }

    @PostMapping("/teacher/online-sessions/{sessionId}/end")
    @PreAuthorize("hasRole('TEACHER')")
    @Transactional
    public SessionView end(@PathVariable String sessionId, JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        validateId(sessionId);
        int changed = jdbc.update("UPDATE SCHOOL_ONLINE_SESSIONS SET STATUS='ENDED',UPDATED_AT=SYSTIMESTAMP WHERE ID=? AND STATUS='LIVE' AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=SCHOOL_ONLINE_SESSIONS.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER')",
                sessionId, teacher);
        if (changed == 0) throw new ResponseStatusException(CONFLICT, "Session cannot be ended or is not assigned to this teacher");
        jdbc.update("UPDATE SCHOOL_ONLINE_PARTICIPANTS SET DURATION_SECONDS=NVL(DURATION_SECONDS,0)+GREATEST(0,ROUND((CAST(LEAST(SYSTIMESTAMP,NVL(LAST_SEEN_AT,JOINED_AT)+INTERVAL '30' SECOND) AS DATE)-CAST(JOINED_AT AS DATE))*86400)),LEFT_AT=SYSTIMESTAMP WHERE SESSION_ID=? AND LEFT_AT IS NULL", sessionId);
        SessionView session = findSession(sessionId);
        finalizeAutomaticAttendance(session);
        recordAnalyticsEvent(sessionId, "online.session.ended");
        recordAudit(teacher, "ONLINE_SESSION_ENDED", "ONLINE_SESSION", sessionId, "status=ENDED");
        return session;
    }

    @GetMapping("/teacher/online-sessions/{sessionId}/breakouts")
    @PreAuthorize("hasRole('TEACHER')")
    public List<BreakoutView> breakouts(@PathVariable String sessionId, JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        validateId(sessionId);
        requireTeacherSession(sessionId, teacher);
        List<BreakoutBase> groups = jdbc.query("SELECT ID,TITLE,ROOM_NAME FROM SCHOOL_ONLINE_BREAKOUTS WHERE SESSION_ID=? ORDER BY CREATED_AT,ID",
                (r,n) -> new BreakoutBase(r.getString(1), r.getString(2), r.getString(3)), sessionId);
        List<BreakoutView> result = new ArrayList<>();
        for (BreakoutBase group : groups) {
            List<String> learners = jdbc.queryForList("SELECT USER_SUBJECT FROM SCHOOL_ONLINE_BREAKOUT_MEMBERS WHERE BREAKOUT_ID=? ORDER BY USER_SUBJECT",
                    String.class, group.id());
            result.add(new BreakoutView(group.id(), group.title(), group.roomName(), learners));
        }
        return List.copyOf(result);
    }

    @GetMapping("/teacher/online-sessions/{sessionId}/learners")
    @PreAuthorize("hasRole('TEACHER')")
    public List<String> learners(@PathVariable String sessionId, JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        validateId(sessionId);
        SessionView session = requireTeacherSession(sessionId, teacher);
        return jdbc.queryForList("SELECT USER_SUBJECT FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND MEMBER_ROLE='LEARNER' ORDER BY USER_SUBJECT",
                String.class, session.classroomId());
    }

    @PostMapping("/teacher/online-sessions/{sessionId}/breakouts")
    @PreAuthorize("hasRole('TEACHER')")
    @ResponseStatus(CREATED)
    @Transactional
    public BreakoutView createBreakout(@PathVariable String sessionId, @Valid @RequestBody BreakoutRequest request,
                                       JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        validateId(sessionId);
        SessionView session = requireTeacherSession(sessionId, teacher);
        if ("ENDED".equals(session.status())) throw new ResponseStatusException(CONFLICT, "Cannot add a breakout room to an ended session");
        String title = request.title().trim();
        String id = UUID.randomUUID().toString();
        String room = session.roomName() + "-b-" + id.replace("-", "").substring(0, 12);
        try {
            jdbc.update("INSERT INTO SCHOOL_ONLINE_BREAKOUTS (ID,SESSION_ID,TITLE,ROOM_NAME,CREATED_BY,CREATED_AT) VALUES (?,?,?,?,?,SYSTIMESTAMP)",
                    id, sessionId, title, room, teacher);
            recordAnalyticsEvent(sessionId, "online.breakout.created");
            recordAudit(teacher, "ONLINE_BREAKOUT_CREATED", "ONLINE_BREAKOUT", id, "sessionId=" + sessionId);
        } catch (org.springframework.dao.DuplicateKeyException ex) {
            throw new ResponseStatusException(CONFLICT, "Breakout room title already exists");
        }
        return new BreakoutView(id, title, room, List.of());
    }

    @PutMapping("/teacher/online-sessions/{sessionId}/breakouts/{breakoutId}/members")
    @PreAuthorize("hasRole('TEACHER')")
    @Transactional
    public BreakoutView assignBreakoutMembers(@PathVariable String sessionId, @PathVariable String breakoutId,
            @Valid @RequestBody BreakoutMembersRequest request, JwtAuthenticationToken authentication) {
        String teacher = subject(authentication);
        validateId(sessionId);
        validateId(breakoutId);
        SessionView session = requireTeacherSession(sessionId, teacher);
        if ("ENDED".equals(session.status())) throw new ResponseStatusException(CONFLICT, "Cannot change breakout assignments after the session ended");
        Integer groupExists = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_ONLINE_BREAKOUTS WHERE ID=? AND SESSION_ID=?",
                Integer.class, breakoutId, sessionId);
        if (groupExists == null || groupExists == 0) throw new ResponseStatusException(NOT_FOUND);
        List<String> learners = request.learnerSubjects().stream().map(String::trim).distinct().toList();
        if (learners.size() != request.learnerSubjects().size())
            throw new ResponseStatusException(BAD_REQUEST, "Duplicate learner assignments are not allowed");
        for (String learner : learners) {
            if (learner.isBlank()) throw new ResponseStatusException(BAD_REQUEST, "Learner subject must not be blank");
            Integer member = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE='LEARNER'",
                    Integer.class, session.classroomId(), learner);
            if (member == null || member == 0) throw new ResponseStatusException(BAD_REQUEST, "Every assigned user must be a learner in this classroom");
        }
        jdbc.update("DELETE FROM SCHOOL_ONLINE_BREAKOUT_MEMBERS WHERE BREAKOUT_ID=?", breakoutId);
        for (String learner : learners) {
            jdbc.update("DELETE FROM SCHOOL_ONLINE_BREAKOUT_MEMBERS WHERE SESSION_ID=? AND USER_SUBJECT=?", sessionId, learner);
            jdbc.update("INSERT INTO SCHOOL_ONLINE_BREAKOUT_MEMBERS (ID,SESSION_ID,BREAKOUT_ID,USER_SUBJECT,ASSIGNED_BY,CREATED_AT) VALUES (?,?,?,?,?,SYSTIMESTAMP)",
                    UUID.randomUUID().toString(), sessionId, breakoutId, learner, teacher);
        }
        recordAnalyticsEvent(sessionId, "online.breakout.assignments.updated");
        recordAudit(teacher, "ONLINE_BREAKOUT_MEMBERS_ASSIGNED", "ONLINE_BREAKOUT", breakoutId,
                "sessionId=" + sessionId + ";members=" + learners.size());
        String title = jdbc.queryForObject("SELECT TITLE FROM SCHOOL_ONLINE_BREAKOUTS WHERE ID=?", String.class, breakoutId);
        String room = jdbc.queryForObject("SELECT ROOM_NAME FROM SCHOOL_ONLINE_BREAKOUTS WHERE ID=?", String.class, breakoutId);
        return new BreakoutView(breakoutId, title, room, learners);
    }

    private SessionView requireTeacherSession(String sessionId, String teacher) {
        List<SessionView> rows = jdbc.query(selectSession() + " WHERE s.ID=? AND EXISTS (SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m WHERE m.CLASSROOM_ID=s.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER')",
                (r,n) -> mapSession(r), sessionId, teacher);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        return rows.getFirst();
    }

    @PostMapping("/online-sessions/{sessionId}/join")
    @PreAuthorize("hasAnyRole('TEACHER', 'LEARNER')")
    @Transactional
    public JoinResponse join(@PathVariable String sessionId, @RequestParam(required = false) String breakoutId,
                             JwtAuthenticationToken authentication) {
        validateId(sessionId);
        String user = subject(authentication);
        SessionView session = findSession(sessionId);
        String role = membershipRole(session.classroomId(), user);
        if (!"LIVE".equals(session.status())) throw new ResponseStatusException(CONFLICT, "Online class is not live");
        String targetRoom = session.roomName();
        if (breakoutId != null && !breakoutId.isBlank()) validateId(breakoutId);
        if ("TEACHER".equals(role) && breakoutId != null && !breakoutId.isBlank()) {
            List<String> rooms = jdbc.queryForList("SELECT ROOM_NAME FROM SCHOOL_ONLINE_BREAKOUTS WHERE ID=? AND SESSION_ID=?",
                    String.class, breakoutId, sessionId);
            if (rooms.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
            targetRoom = rooms.getFirst();
        } else if ("LEARNER".equals(role)) {
            List<String> assignedRooms = breakoutId == null || breakoutId.isBlank()
                    ? jdbc.queryForList("SELECT b.ROOM_NAME FROM SCHOOL_ONLINE_BREAKOUTS b JOIN SCHOOL_ONLINE_BREAKOUT_MEMBERS m ON m.BREAKOUT_ID=b.ID WHERE m.SESSION_ID=? AND m.USER_SUBJECT=?",
                        String.class, sessionId, user)
                    : jdbc.queryForList("SELECT b.ROOM_NAME FROM SCHOOL_ONLINE_BREAKOUTS b JOIN SCHOOL_ONLINE_BREAKOUT_MEMBERS m ON m.BREAKOUT_ID=b.ID WHERE b.ID=? AND m.SESSION_ID=? AND m.USER_SUBJECT=?",
                        String.class, breakoutId, sessionId, user);
            if (breakoutId != null && !breakoutId.isBlank() && assignedRooms.isEmpty())
                throw new ResponseStatusException(FORBIDDEN, "Learner is not assigned to this breakout room");
            if (!assignedRooms.isEmpty()) targetRoom = assignedRooms.getFirst();
        }
        if (livekitUrl.isBlank() || livekitApiKey.isBlank() || livekitApiSecret.isBlank())
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "LiveKit is not configured");
        Instant now = Instant.now();
        jdbc.update("MERGE INTO SCHOOL_ONLINE_PARTICIPANTS p USING (SELECT ? SESSION_ID, ? USER_SUBJECT FROM DUAL) s ON (p.SESSION_ID=s.SESSION_ID AND p.USER_SUBJECT=s.USER_SUBJECT) WHEN MATCHED THEN UPDATE SET p.DURATION_SECONDS=NVL(p.DURATION_SECONDS,0)+CASE WHEN p.LEFT_AT IS NULL THEN GREATEST(0,ROUND((CAST(LEAST(SYSTIMESTAMP,NVL(p.LAST_SEEN_AT,p.JOINED_AT)+INTERVAL '30' SECOND) AS DATE)-CAST(p.JOINED_AT AS DATE))*86400)) ELSE 0 END,p.MEMBER_ROLE=?,p.JOINED_AT=?,p.LAST_SEEN_AT=?,p.LEFT_AT=NULL WHEN NOT MATCHED THEN INSERT (ID,SESSION_ID,USER_SUBJECT,MEMBER_ROLE,JOINED_AT,LEFT_AT,DURATION_SECONDS,LAST_SEEN_AT) VALUES (?,?,?,?,?,NULL,0,?)",
                sessionId, user, role, Timestamp.from(now), Timestamp.from(now), UUID.randomUUID().toString(), sessionId, user, role, Timestamp.from(now), Timestamp.from(now));
        return new JoinResponse(livekitUrl, createToken(user, role, targetRoom), targetRoom, now.plusSeconds(600));
    }

    @PostMapping("/online-sessions/{sessionId}/heartbeat")
    @PreAuthorize("hasAnyRole('TEACHER', 'LEARNER')")
    @ResponseStatus(NO_CONTENT)
    public void heartbeat(@PathVariable String sessionId, JwtAuthenticationToken authentication) {
        validateId(sessionId);
        String user = subject(authentication);
        int updated = jdbc.update("UPDATE SCHOOL_ONLINE_PARTICIPANTS p SET LAST_SEEN_AT=SYSTIMESTAMP WHERE p.SESSION_ID=? AND p.USER_SUBJECT=? AND p.LEFT_AT IS NULL AND EXISTS (SELECT 1 FROM SCHOOL_ONLINE_SESSIONS s WHERE s.ID=p.SESSION_ID AND s.STATUS='LIVE')",
                sessionId, user);
        if (updated == 0) throw new ResponseStatusException(CONFLICT, "No active online-class presence to heartbeat");
    }

    @PostMapping("/online-sessions/{sessionId}/leave")
    @PreAuthorize("hasAnyRole('TEACHER', 'LEARNER')")
    @ResponseStatus(NO_CONTENT)
    public void leave(@PathVariable String sessionId, JwtAuthenticationToken authentication) {
        validateId(sessionId);
        String user = subject(authentication);
        jdbc.update("UPDATE SCHOOL_ONLINE_PARTICIPANTS SET DURATION_SECONDS=NVL(DURATION_SECONDS,0)+GREATEST(0,ROUND((CAST(LEAST(SYSTIMESTAMP,NVL(LAST_SEEN_AT,JOINED_AT)+INTERVAL '30' SECOND) AS DATE)-CAST(JOINED_AT AS DATE))*86400)),LEFT_AT=SYSTIMESTAMP WHERE SESSION_ID=? AND USER_SUBJECT=? AND LEFT_AT IS NULL",
                sessionId, user);
    }

    @GetMapping("/teacher/online-sessions/{sessionId}/participants")
    @PreAuthorize("hasRole('TEACHER')")
    public List<ParticipantView> participants(@PathVariable String sessionId, JwtAuthenticationToken authentication) {
        validateId(sessionId);
        String teacher = subject(authentication);
        Integer allowed = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_ONLINE_SESSIONS s JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=s.CLASSROOM_ID WHERE s.ID=? AND m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER'",
                Integer.class, sessionId, teacher);
        if (allowed == null || allowed == 0) throw new ResponseStatusException(NOT_FOUND);
        return jdbc.query("SELECT USER_SUBJECT,MEMBER_ROLE,JOINED_AT,LEFT_AT,DURATION_SECONDS FROM SCHOOL_ONLINE_PARTICIPANTS WHERE SESSION_ID=? ORDER BY JOINED_AT",
                (r,n) -> new ParticipantView(r.getString(1), r.getString(2), r.getTimestamp(3).toInstant(),
                        r.getTimestamp(4) == null ? null : r.getTimestamp(4).toInstant(), r.getLong(5)), sessionId);
    }


    private void prepareAutomaticAttendance(SessionView session, String teacher) {
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_ATTENDANCE_SESSIONS WHERE CLASSROOM_ID=? AND COURSE_ID=? AND ATTENDANCE_DATE=TRUNC(CAST(? AS TIMESTAMP))",
                Integer.class, session.classroomId(), session.courseId(), Timestamp.from(session.startsAt()));
        if (existing != null && existing > 0) return; // Never overwrite an attendance register already created manually.
        String attendanceId = UUID.randomUUID().toString();
        try {
            jdbc.update("INSERT INTO SCHOOL_ATTENDANCE_SESSIONS (ID,CLASSROOM_ID,COURSE_ID,ATTENDANCE_DATE,CREATED_BY,CREATED_AT,ONLINE_SESSION_ID) VALUES (?,?,?,TRUNC(CAST(? AS TIMESTAMP)),?,SYSTIMESTAMP,?)",
                    attendanceId, session.classroomId(), session.courseId(), Timestamp.from(session.startsAt()), teacher, session.id());
        } catch (org.springframework.dao.DuplicateKeyException concurrentRegister) {
            // A manual or concurrent register won the unique classroom/course/date constraint; never replace it.
            return;
        }
        List<String> learners = jdbc.queryForList("SELECT USER_SUBJECT FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND MEMBER_ROLE='LEARNER'",
                String.class, session.classroomId());
        String marker = "ONLINE:" + session.id();
        for (String learner : learners) {
            jdbc.update("MERGE INTO SCHOOL_ATTENDANCE_RECORDS r USING (SELECT ? SESSION_ID, ? LEARNER_SUBJECT FROM DUAL) s ON (r.SESSION_ID=s.SESSION_ID AND r.LEARNER_SUBJECT=s.LEARNER_SUBJECT) WHEN NOT MATCHED THEN INSERT (ID,SESSION_ID,LEARNER_SUBJECT,STATUS,NOTE,MARKED_BY,MARKED_AT) VALUES (?,s.SESSION_ID,s.LEARNER_SUBJECT,'ABSENT','عدم اتصال به کلاس آنلاین',?,SYSTIMESTAMP)",
                    attendanceId, learner, UUID.randomUUID().toString(), marker);
        }
    }

    private void finalizeAutomaticAttendance(SessionView session) {
        Integer attendanceCount = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_ATTENDANCE_SESSIONS WHERE ONLINE_SESSION_ID=?",
                Integer.class, session.id());
        if (attendanceCount == null || attendanceCount == 0) return;
        long plannedSeconds = Math.max(1, Duration.between(session.startsAt(), session.endsAt()).toSeconds());
        long minimumSeconds = (long) Math.ceil(plannedSeconds * 0.5d);
        jdbc.update("UPDATE SCHOOL_ATTENDANCE_RECORDS r SET STATUS='PRESENT',NOTE='حضور خودکار: حداقل نیمی از زمان کلاس',MARKED_AT=SYSTIMESTAMP WHERE r.MARKED_BY=? AND EXISTS (SELECT 1 FROM SCHOOL_ONLINE_PARTICIPANTS p WHERE p.SESSION_ID=? AND p.USER_SUBJECT=r.LEARNER_SUBJECT AND p.DURATION_SECONDS>=?)",
                "ONLINE:" + session.id(), session.id(), minimumSeconds);
    }

    private String createToken(String subject, String role, String room) {
        try {
            long now = Instant.now().getEpochSecond();
            Map<String,Object> header = Map.of("alg", "HS256", "typ", "JWT");
            Map<String,Object> video = Map.of("roomJoin", true, "room", room, "canPublish", true,
                    "canSubscribe", true, "canPublishData", true);
            Map<String,Object> claims = Map.of("iss", livekitApiKey, "sub", subject, "name", subject,
                    "nbf", now - 5, "iat", now, "exp", now + 600, "video", video);
            String unsigned = encode(json.writeValueAsBytes(header)) + "." + encode(json.writeValueAsBytes(claims));
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(livekitApiSecret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            return unsigned + "." + Base64.getUrlEncoder().withoutPadding().encodeToString(mac.doFinal(unsigned.getBytes(StandardCharsets.US_ASCII)));
        } catch (Exception ex) {
            throw new ResponseStatusException(SERVICE_UNAVAILABLE, "Unable to issue LiveKit access token");
        }
    }

    private String encode(byte[] bytes) { return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes); }
    private String membershipRole(String classId, String user) {
        List<String> roles = jdbc.queryForList("SELECT MEMBER_ROLE FROM SCHOOL_CLASSROOM_MEMBERS WHERE CLASSROOM_ID=? AND USER_SUBJECT=? AND MEMBER_ROLE IN ('TEACHER','LEARNER')",
                String.class, classId, user);
        if (roles.isEmpty()) throw new ResponseStatusException(FORBIDDEN);
        return roles.contains("TEACHER") ? "TEACHER" : "LEARNER";
    }
    private String selectSession() {
        return "SELECT s.ID,s.CLASSROOM_ID,s.COURSE_ID,s.TITLE,s.ROOM_NAME,s.STATUS,s.STARTS_AT,s.ENDS_AT,s.CREATED_BY," +
                "(SELECT COUNT(*) FROM SCHOOL_ONLINE_PARTICIPANTS p WHERE p.SESSION_ID=s.ID) PARTICIPANTS FROM SCHOOL_ONLINE_SESSIONS s";
    }
    private SessionView findSession(String id) {
        List<SessionView> rows = jdbc.query(selectSession() + " WHERE s.ID=?", (r,n) -> mapSession(r), id);
        if (rows.isEmpty()) throw new ResponseStatusException(NOT_FOUND);
        return rows.getFirst();
    }
    private SessionView mapSession(java.sql.ResultSet r) throws java.sql.SQLException {
        return new SessionView(r.getString("ID"), r.getString("CLASSROOM_ID"), r.getString("COURSE_ID"),
                r.getString("TITLE"), r.getString("ROOM_NAME"), r.getString("STATUS"),
                r.getTimestamp("STARTS_AT").toInstant(), r.getTimestamp("ENDS_AT").toInstant(),
                r.getString("CREATED_BY"), r.getLong("PARTICIPANTS"));
    }
    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(UNAUTHORIZED);
        return value;
    }
    private void validateId(String value) { try { UUID.fromString(value); } catch (RuntimeException ex) { throw new ResponseStatusException(NOT_FOUND); } }
    private String normalizeSearch(String value) {
        String term = value == null ? "" : value.trim();
        if (term.length() > 100) throw new ResponseStatusException(BAD_REQUEST, "Search term must not exceed 100 characters");
        return term;
    }
    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }

    private void validatePage(int page, int size) { if (page < 0 || page > 1_000_000 || size < 1 || size > MAX_PAGE_SIZE) throw new ResponseStatusException(BAD_REQUEST, "Invalid page or size"); }

    public record CreateSessionRequest(@NotBlank String courseId, @NotBlank @Size(max=180) String title,
                                       @NotNull Instant startsAt, @NotNull Instant endsAt) {}
    public record SessionView(String id, String classroomId, String courseId, String title, String roomName,
                              String status, Instant startsAt, Instant endsAt, String createdBy, long participantCount) {}
    private <T> Page<T> page(List<T> content, int page, int size, long total) {
        long pages = total == 0 ? 0 : (total + size - 1) / size;
        return new Page<>(content, page, size, total, pages, page == 0, page + 1 >= pages);
    }
    public record Page<T>(List<T> content, int page, int size, long totalElements, long totalPages, boolean first, boolean last) {}
    public record BreakoutRequest(@NotBlank @Size(max=120) String title) {}
    public record BreakoutMembersRequest(@NotNull @Size(max=100) List<@NotBlank String> learnerSubjects) {}
    public record BreakoutView(String id, String title, String roomName, List<String> learnerSubjects) {}
    private record BreakoutBase(String id, String title, String roomName) {}
    public record JoinResponse(String serverUrl, String token, String roomName, Instant tokenExpiresAt) {}
    public record ParticipantView(String userSubject, String role, Instant joinedAt, Instant leftAt, long durationSeconds) {}
}

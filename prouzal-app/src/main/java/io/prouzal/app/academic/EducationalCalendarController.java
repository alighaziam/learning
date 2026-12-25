package io.prouzal.app.academic;

import io.prouzal.catalog.application.CourseCatalogService;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.sql.Date;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Collectors;

@RestController
@RequestMapping("/api/v1")
public class EducationalCalendarController {
    private static final int MAX_RANGE_DAYS = 62;

    private final JdbcTemplate jdbc;
    private final CourseCatalogService catalog;
    private final ZoneId schoolZone;

    public EducationalCalendarController(JdbcTemplate jdbc, CourseCatalogService catalog,
            @Value("${prouzal.calendar.zone:Asia/Tehran}") String schoolZone) {
        this.jdbc = jdbc;
        this.catalog = catalog;
        this.schoolZone = ZoneId.of(schoolZone);
    }

    @GetMapping("/me/calendar")
    @PreAuthorize("hasRole('LEARNER')")
    public List<CalendarEvent> learnerCalendar(@RequestParam LocalDate from, @RequestParam LocalDate to,
                                               JwtAuthenticationToken authentication) {
        return calendar(from, to, subject(authentication), "LEARNER", false);
    }

    @GetMapping("/teacher/calendar")
    @PreAuthorize("hasRole('TEACHER')")
    public List<CalendarEvent> teacherCalendar(@RequestParam LocalDate from, @RequestParam LocalDate to,
                                               JwtAuthenticationToken authentication) {
        return calendar(from, to, subject(authentication), "TEACHER", true);
    }

    private List<CalendarEvent> calendar(LocalDate from, LocalDate to, String subject,
                                         String memberRole, boolean teacherView) {
        validateRange(from, to);
        List<ScheduleRow> schedules = teacherView
                ? jdbc.query(scheduleSql(true), scheduleMapper(), subject, memberRole, subject,
                        Date.valueOf(to), Date.valueOf(from))
                : jdbc.query(scheduleSql(false), scheduleMapper(), subject, memberRole,
                        Date.valueOf(to), Date.valueOf(from));

        OffsetDateTime rangeStart = from.atStartOfDay(schoolZone).toOffsetDateTime();
        OffsetDateTime rangeEnd = to.plusDays(1).atStartOfDay(schoolZone).toOffsetDateTime();
        List<OnlineRow> sessions = jdbc.query("""
                SELECT s.ID, s.COURSE_ID, s.TITLE, s.STATUS, s.STARTS_AT, s.ENDS_AT,
                       c.TITLE CLASSROOM_TITLE, c.GRADE_CODE, y.TITLE ACADEMIC_YEAR_TITLE
                FROM SCHOOL_ONLINE_SESSIONS s
                JOIN SCHOOL_CLASSROOMS c ON c.ID=s.CLASSROOM_ID
                JOIN SCHOOL_ACADEMIC_YEARS y ON y.ID=c.ACADEMIC_YEAR_ID
                WHERE EXISTS (
                    SELECT 1 FROM SCHOOL_CLASSROOM_MEMBERS m
                    WHERE m.CLASSROOM_ID=s.CLASSROOM_ID AND m.USER_SUBJECT=? AND m.MEMBER_ROLE=?
                )
                  AND s.STARTS_AT < ? AND s.ENDS_AT >= ?
                ORDER BY s.STARTS_AT, s.ID
                """, onlineMapper(), subject, memberRole, rangeEnd, rangeStart);

        Set<String> courseIds = new LinkedHashSet<>();
        schedules.forEach(row -> courseIds.add(row.courseId()));
        sessions.forEach(row -> courseIds.add(row.courseId()));
        Map<String, String> titles = courseIds.isEmpty() ? Map.of() : catalog.findSummariesByIds(courseIds, "").stream()
                .collect(Collectors.toMap(course -> course.id(), course -> course.title()));

        List<CalendarEvent> events = new ArrayList<>();
        for (ScheduleRow schedule : schedules) {
            LocalDate first = from.isAfter(schedule.yearStartsOn()) ? from : schedule.yearStartsOn();
            LocalDate last = to.isBefore(schedule.yearEndsOn()) ? to : schedule.yearEndsOn();
            for (LocalDate day = first; !day.isAfter(last); day = day.plusDays(1)) {
                if (day.getDayOfWeek().getValue() == schedule.dayOfWeek()) {
                    events.add(new CalendarEvent(schedule.id() + "-" + day, "CLASS",
                            titles.getOrDefault(schedule.courseId(), schedule.courseId()),
                            LocalDateTime.of(day, LocalTime.of(schedule.startMinute() / 60, schedule.startMinute() % 60)),
                            (schedule.endMinute() == 1440 ? day.plusDays(1).atStartOfDay() : LocalDateTime.of(day, LocalTime.of(schedule.endMinute() / 60, schedule.endMinute() % 60))),
                            schedule.classroomTitle(), schedule.gradeCode(), schedule.academicYearTitle(),
                            schedule.courseId(), schedule.roomLabel(), "SCHEDULED"));
                }
            }
        }
        for (OnlineRow session : sessions) {
            events.add(new CalendarEvent(session.id(), "ONLINE_CLASS", session.title(),
                    session.startsAt().atZone(schoolZone).toLocalDateTime(),
                    session.endsAt().atZone(schoolZone).toLocalDateTime(),
                    session.classroomTitle(), session.gradeCode(), session.academicYearTitle(),
                    session.courseId(), null, session.status()));
        }
        events.sort(Comparator.comparing(CalendarEvent::startsAt).thenComparing(CalendarEvent::title));
        return List.copyOf(events);
    }

    private String scheduleSql(boolean teacherView) {
        return """
                SELECT s.ID, s.COURSE_ID, s.DAY_OF_WEEK, s.START_MINUTE, s.END_MINUTE, s.ROOM_LABEL,
                       c.TITLE CLASSROOM_TITLE, c.GRADE_CODE, y.TITLE ACADEMIC_YEAR_TITLE,
                       y.STARTS_ON YEAR_STARTS_ON, y.ENDS_ON YEAR_ENDS_ON
                FROM SCHOOL_CLASS_SCHEDULES s
                JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=s.CLASSROOM_ID
                JOIN SCHOOL_CLASSROOMS c ON c.ID=s.CLASSROOM_ID
                JOIN SCHOOL_ACADEMIC_YEARS y ON y.ID=c.ACADEMIC_YEAR_ID
                WHERE m.USER_SUBJECT=? AND m.MEMBER_ROLE=?
                """ + (teacherView ? " AND s.TEACHER_SUBJECT=? " : "")
                + " AND y.STARTS_ON<=? AND y.ENDS_ON>=? ORDER BY s.DAY_OF_WEEK,s.START_MINUTE,s.ID";
    }

    private RowMapper<ScheduleRow> scheduleMapper() {
        return (rs, row) -> new ScheduleRow(rs.getString("ID"), rs.getString("COURSE_ID"),
                rs.getInt("DAY_OF_WEEK"), rs.getInt("START_MINUTE"), rs.getInt("END_MINUTE"),
                rs.getString("ROOM_LABEL"), rs.getString("CLASSROOM_TITLE"), rs.getString("GRADE_CODE"),
                rs.getString("ACADEMIC_YEAR_TITLE"), rs.getDate("YEAR_STARTS_ON").toLocalDate(),
                rs.getDate("YEAR_ENDS_ON").toLocalDate());
    }

    private RowMapper<OnlineRow> onlineMapper() {
        return (rs, row) -> new OnlineRow(rs.getString("ID"), rs.getString("COURSE_ID"),
                rs.getString("TITLE"), rs.getString("STATUS"), rs.getTimestamp("STARTS_AT").toInstant(),
                rs.getTimestamp("ENDS_AT").toInstant(), rs.getString("CLASSROOM_TITLE"),
                rs.getString("GRADE_CODE"), rs.getString("ACADEMIC_YEAR_TITLE"));
    }

    private void validateRange(LocalDate from, LocalDate to) {
        if (from == null || to == null || to.isBefore(from)
                || java.time.temporal.ChronoUnit.DAYS.between(from, to) > MAX_RANGE_DAYS) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "Calendar range must be ordered and no longer than 63 days");
        }
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        }
        return value;
    }

    record ScheduleRow(String id, String courseId, int dayOfWeek, int startMinute, int endMinute,
                       String roomLabel, String classroomTitle, String gradeCode, String academicYearTitle,
                       LocalDate yearStartsOn, LocalDate yearEndsOn) {}
    record OnlineRow(String id, String courseId, String title, String status, java.time.Instant startsAt,
                     java.time.Instant endsAt, String classroomTitle, String gradeCode, String academicYearTitle) {}
    public record CalendarEvent(String id, String type, String title, LocalDateTime startsAt,
                                LocalDateTime endsAt, String classroomTitle, String gradeCode,
                                String academicYearTitle, String courseId, String roomLabel, String status) {}
}

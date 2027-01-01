package io.prouzal.app.academic;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import io.prouzal.kernel.outbox.OutboxService;
import io.prouzal.kernel.audit.AuditService;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class OnlineClassControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final OnlineClassController controller = new OnlineClassController(
            jdbc, new ObjectMapper(), "wss://live.example.test", "api-key", "api-secret");
    private final String classId = UUID.randomUUID().toString();
    private final String courseId = UUID.randomUUID().toString();
    private final String teacher = "teacher-123";
    private final JwtAuthenticationToken auth = new JwtAuthenticationToken(
            Jwt.withTokenValue("token").header("alg", "none").subject(teacher)
                    .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build());

    @Test
    void rejectsInvalidClassIdWithoutDatabaseAccess() {
        assertThatThrownBy(() -> controller.create("invalid",
                new OnlineClassController.CreateSessionRequest(courseId, "ریاضی",
                        Instant.now().plusSeconds(3600), Instant.now().plusSeconds(7200)), auth))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidPaginationBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.teacherSessions(auth, 0, 101, null))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void createsScheduledSessionForAssignedTeacherAndCourse() {
        Instant starts = Instant.now().plusSeconds(3600);
        Instant ends = starts.plusSeconds(3600);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class),
                eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class),
                eq(classId), eq(courseId))).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO SCHOOL_ONLINE_SESSIONS"), any(Object[].class))).thenReturn(1);

        var result = controller.create(classId,
                new OnlineClassController.CreateSessionRequest(courseId, "  کلاس ریاضی  ", starts, ends), auth);

        assertThat(result.classroomId()).isEqualTo(classId);
        assertThat(result.courseId()).isEqualTo(courseId);
        assertThat(result.title()).isEqualTo("کلاس ریاضی");
        assertThat(result.status()).isEqualTo("SCHEDULED");
        assertThat(result.roomName()).startsWith("pz-");
        verify(jdbc).update(contains("INSERT INTO SCHOOL_ONLINE_SESSIONS"), any(Object[].class));
    }


    @Test
    void schedulesSessionAndAuditsOnlyResourceMetadata() {
        Instant starts = Instant.now().plusSeconds(3600);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class),
                eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class),
                eq(classId), eq(courseId))).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO SCHOOL_ONLINE_SESSIONS"), any(Object[].class))).thenReturn(1);
        OnlineClassController audited = new OnlineClassController(
                jdbc, new ObjectMapper(), "wss://live.example.test", "api-key", "api-secret", null, audit);

        var result = audited.create(classId,
                new OnlineClassController.CreateSessionRequest(courseId, "Private session title",
                        starts, starts.plusSeconds(3600)), auth);

        verify(audit).record(teacher, "ONLINE_SESSION_SCHEDULED", "ONLINE_SESSION", result.id(),
                "SUCCESS", null, "classroomId=" + classId + ";courseId=" + courseId);
    }

    @Test
    void schedulesSessionAndAppendsMetadataOnlyAnalyticsEvent() {
        OutboxService outbox = mock(OutboxService.class);
        OnlineClassController withOutbox = new OnlineClassController(
                jdbc, new ObjectMapper(), "wss://live.example.test", "api-key", "api-secret", outbox);
        Instant starts = Instant.now().plusSeconds(3600);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class),
                eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class),
                eq(classId), eq(courseId))).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO SCHOOL_ONLINE_SESSIONS"), any(Object[].class))).thenReturn(1);

        var result = withOutbox.create(classId,
                new OnlineClassController.CreateSessionRequest(courseId, "کلاس ریاضی",
                        starts, starts.plusSeconds(3600)), auth);

        verify(outbox).append("ONLINE_SESSION", result.id(), "online.session.scheduled", "{}");
    }

    @Test
    void rejectsCourseNotAssignedToClass() {
        Instant starts = Instant.now().plusSeconds(3600);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class),
                eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class),
                eq(classId), eq(courseId))).thenReturn(0);

        assertThatThrownBy(() -> controller.create(classId,
                new OnlineClassController.CreateSessionRequest(courseId, "ریاضی",
                        starts, starts.plusSeconds(1800)), auth))
                .isInstanceOf(ResponseStatusException.class);
        verify(jdbc, never()).update(contains("INSERT INTO SCHOOL_ONLINE_SESSIONS"), any(Object[].class));
    }

    @Test
    void rejectsEndBeforeStart() {
        Instant starts = Instant.now().plusSeconds(3600);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class),
                eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class),
                eq(classId), eq(courseId))).thenReturn(1);

        assertThatThrownBy(() -> controller.create(classId,
                new OnlineClassController.CreateSessionRequest(courseId, "ریاضی",
                        starts, starts.minusSeconds(1)), auth))
                .isInstanceOf(ResponseStatusException.class);
        verify(jdbc, never()).update(contains("INSERT INTO SCHOOL_ONLINE_SESSIONS"), any(Object[].class));
    }
    @Test
    void rejectsOverlongSessionSearchBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.teacherSessions(auth, 0, 20, "x".repeat(101)))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsOverlongLearnerSearchBeforeDatabaseAccess() {
        JwtAuthenticationToken learnerAuth = new JwtAuthenticationToken(
                Jwt.withTokenValue("token").header("alg", "none").subject("learner-123")
                        .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build());
        assertThatThrownBy(() -> controller.learnerSessions(learnerAuth, 0, 20, "x".repeat(101)))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidBreakoutSessionIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.createBreakout("invalid",
                new OnlineClassController.BreakoutRequest("گروه یک"), auth))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidBreakoutIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.assignBreakoutMembers(classId, "invalid",
                new OnlineClassController.BreakoutMembersRequest(java.util.List.of("learner-1")), auth))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidJoinSessionIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.join("invalid", null, auth))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void heartbeatRefreshesOnlyTheAuthenticatedActiveParticipant() {
        when(jdbc.update(contains("LAST_SEEN_AT=SYSTIMESTAMP"), eq(classId), eq(teacher))).thenReturn(1);

        controller.heartbeat(classId, auth);

        verify(jdbc).update(contains("LAST_SEEN_AT=SYSTIMESTAMP"), eq(classId), eq(teacher));
    }

    @Test
    void heartbeatRejectsMissingActivePresence() {
        when(jdbc.update(contains("LAST_SEEN_AT=SYSTIMESTAMP"), eq(classId), eq(teacher))).thenReturn(0);

        assertThatThrownBy(() -> controller.heartbeat(classId, auth))
                .isInstanceOf(ResponseStatusException.class);
    }


    @Test
    void onlineClassParticipationEndpointsRequireAuthentication() throws Exception {
        assertAuthenticated("join", String.class, String.class, JwtAuthenticationToken.class);
        assertAuthenticated("heartbeat", String.class, JwtAuthenticationToken.class);
        assertAuthenticated("leave", String.class, JwtAuthenticationToken.class);
    }

    private void assertAuthenticated(String method, Class<?>... parameterTypes) throws Exception {
        var secured = OnlineClassController.class.getMethod(method, parameterTypes)
                .getAnnotation(PreAuthorize.class);
        assertThat(secured).isNotNull();
        assertThat(secured.value()).isEqualTo("hasAnyRole('TEACHER', 'LEARNER')");
    }

}

package io.prouzal.app.academic;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ClassMathGameProgressControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final ClassMathGameProgressController controller = new ClassMathGameProgressController(jdbc);
    private final String classId = "9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c";

    @Test
    void rejectsInvalidClassIdBeforeDatabaseAccess() {
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress("invalid", null, 0, 20, authentication("teacher-1")))
                .getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsMissingTeacherIdentityBeforeDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(classId, null, 0, 20, null)).getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void hidesClassProgressFromTeachersOutsideTheClass() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(classId, null, 0, 20, authentication("teacher-1")))
                .getStatusCode().value());
        verify(jdbc).queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class),
                eq(classId), eq("teacher-1"));
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void validatesPagingAndSearchLength() {
        var auth = authentication("teacher-1");
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(classId, null, -1, 20, auth)).getStatusCode().value());
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class),
                any(Object[].class))).thenReturn(1);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(classId, "x".repeat(101), 0, 20, auth)).getStatusCode().value());
        verify(jdbc).queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class), eq(classId), eq("teacher-1"));
        verifyNoMoreInteractions(jdbc);
    }

    @Test
    void scopesAggregateToTheSelectedClassRosterAndUsesServerSidePagination() {
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class),
                eq(classId), eq("teacher-1"))).thenReturn(1);
        when(jdbc.queryForObject(contains("COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS lm"),
                eq(Long.class), eq(classId))).thenReturn(1L);
        var row = new ClassMathGameProgressController.ProgressRow(
                "learner-1", "Learner One", "learner@example.test", 3, new java.math.BigDecimal("7.33"),
                10, 125, Instant.parse("2026-12-26T10:00:00Z"));
        when(jdbc.query(contains("LEARNING_MATH_GAME_SESSIONS"), any(org.springframework.jdbc.core.RowMapper.class),
                any(Object[].class))).thenReturn(List.of(row));

        var result = controller.getProgress(classId, null, 0, 20, authentication("teacher-1"));

        assertEquals(1, result.totalElements());
        assertEquals(1, result.items().size());
        assertEquals("learner-1", result.items().getFirst().learnerSubject());
        assertEquals(3, result.items().getFirst().sessionCount());
        assertTrue(result.items().getFirst().averageScore().compareTo(new java.math.BigDecimal("7.33")) == 0);
        verify(jdbc).query(contains("enrolled.CLASSROOM_ID=?"), any(org.springframework.jdbc.core.RowMapper.class),
                eq(classId), eq(classId), eq(0L), eq(20));
    }

    @Test
    void auditsSuccessfulTeacherProgressReadWithoutLearnerDetails() {
        var recorder = mock(io.prouzal.app.learning.LearnerProgressReadAuditRecorder.class);
        var audited = new ClassMathGameProgressController(jdbc, recorder);
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class),
                eq(classId), eq("teacher-1"))).thenReturn(1);
        when(jdbc.queryForObject(contains("COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS lm"),
                eq(Long.class), eq(classId))).thenReturn(8L);
        when(jdbc.query(contains("LEARNING_MATH_GAME_SESSIONS"),
                any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class))).thenReturn(List.of());

        audited.getProgress(classId, null, 0, 20, authentication("teacher-1"));

        verify(recorder).record("teacher-1", "TEACHER_CLASS_MATH_PROGRESS_VIEWED",
                "CLASSROOM_LEARNER_PROGRESS", classId, "page=0;size=20;total=8");
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }
}

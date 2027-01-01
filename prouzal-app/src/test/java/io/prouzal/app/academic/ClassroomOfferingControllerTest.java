package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ClassroomOfferingControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final ClassroomOfferingController controller = new ClassroomOfferingController(jdbc, audit);
    private final String offeringId = UUID.randomUUID().toString();
    private final String classroomId = UUID.randomUUID().toString();

    @Test
    void assignsTeacherOnlyWhenTeacherIsCurrentClassMember() {
        when(jdbc.queryForObject(contains("STATUS='ACTIVE'"), eq(String.class), eq(offeringId)))
                .thenReturn(classroomId);
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(String.class),
                eq(classroomId), eq("teacher-1"))).thenReturn(UUID.randomUUID().toString());
        when(jdbc.update(contains("INSERT INTO SCHOOL_CLASSROOM_OFFERING_TEACHERS"), any(Object[].class)))
                .thenReturn(1);

        var result = controller.assignTeacher(offeringId,
                new ClassroomOfferingController.AssignTeacher(" teacher-1 "),
                authentication("admin-1"));

        assertThat(result.offeringId()).isEqualTo(offeringId);
        assertThat(result.teacherSubject()).isEqualTo("teacher-1");
        assertThat(result.assignedBy()).isEqualTo("admin-1");
        verify(jdbc).update(contains("INSERT INTO SCHOOL_CLASSROOM_OFFERING_TEACHERS"), any(Object[].class));
        verify(audit).record("admin-1", "OFFERING_TEACHER_ASSIGNED", "OFFERING_TEACHER_ASSIGNMENT",
                result.id(), "SUCCESS", null, "offeringId=" + offeringId);
    }

    @Test
    void rejectsTeacherNotAssignedToClassroom() {
        when(jdbc.queryForObject(contains("STATUS='ACTIVE'"), eq(String.class), eq(offeringId)))
                .thenReturn(classroomId);
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(String.class),
                eq(classroomId), eq("teacher-1")))
                .thenThrow(new org.springframework.dao.EmptyResultDataAccessException(1));

        assertThatThrownBy(() -> controller.assignTeacher(offeringId,
                new ClassroomOfferingController.AssignTeacher("teacher-1"), authentication("admin-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(jdbc, never()).update(contains("INSERT INTO SCHOOL_CLASSROOM_OFFERING_TEACHERS"), any(Object[].class));
    }

    @Test
    void rejectsInvalidOfferingIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.teachers("invalid"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(jdbc);
    }

    private static JwtAuthenticationToken authentication(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }
}

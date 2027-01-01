package io.prouzal.app.academic;

import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ClassGradebookControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AssessmentService assessments = mock(AssessmentService.class);
    private final AuditService audit = mock(AuditService.class);
    private final ClassGradebookController controller = new ClassGradebookController(jdbc, assessments, audit);

    @Test
    void rejectsInvalidClassIdBeforeDatabaseAccess() {
        var auth = authentication("teacher-1");
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook("not-a-uuid", null, 0, 20, auth)).getStatusCode().value());
        verifyNoInteractions(jdbc, assessments);
    }

    @Test
    void rejectsMissingTeacherIdentityWithoutDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook("9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c", null, 0, 20, null))
                .getStatusCode().value());
        verifyNoInteractions(jdbc, assessments);
    }

    @Test
    void enforcesTeacherMembershipBeforeReadingGradebook() {
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(0);
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook("9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c",
                        null, 0, 20, authentication("teacher-1"))).getStatusCode().value());
        verify(jdbc).queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class),
                eq("9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c"), eq("teacher-1"));
        verifyNoMoreInteractions(jdbc);
        verifyNoInteractions(assessments);
    }

    @Test
    void rejectsInvalidPagingAndOverlongSearch() {
        String classId = "9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c";
        var auth = authentication("teacher-1");
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook(classId, null, -1, 20, auth)).getStatusCode().value());
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class),
                any(Object[].class))).thenReturn(1);
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook(classId, "x".repeat(101), 0, 20, auth)).getStatusCode().value());
        verify(jdbc).queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class), eq(classId), eq("teacher-1"));
        verifyNoMoreInteractions(jdbc);
        verifyNoInteractions(assessments);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }

    @Test
    void gradesOnlyAttemptsInTheTeachersOwnClassroomAndRoster() {
        String classId="9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c";
        var request=new io.prouzal.assessment.api.dto.GradeAttemptRequest(java.util.List.of(
                new io.prouzal.assessment.api.dto.EssayGradeRequest("question-1",8,"Clear explanation")));
        var expected=new io.prouzal.assessment.api.dto.AttemptResponse("attempt-1","assessment-1",
                io.prouzal.assessment.domain.model.AttemptStatus.SUBMITTED,
                java.time.Instant.parse("2026-01-01T00:00:00Z"),null,
                java.time.Instant.parse("2026-01-01T01:00:00Z"),false,8,10,80,true,1);
        when(jdbc.queryForObject(anyString(),eq(Integer.class),any(Object[].class))).thenReturn(1);
        when(assessments.gradeAttempt("attempt-1",request)).thenReturn(expected);

        assertEquals(expected,controller.gradeAssessmentAttempt(classId,"attempt-1",request,authentication("teacher-1")));

        verify(jdbc).queryForObject(contains("AWAITING_REVIEW"),eq(Integer.class),eq(classId),eq("teacher-1"),eq("attempt-1"));
        verify(assessments).gradeAttempt("attempt-1",request);
        verify(audit).record("teacher-1", "TEACHER_ASSESSMENT_ATTEMPT_GRADED", "ASSESSMENT_ATTEMPT",
                "attempt-1", "SUCCESS", null, "classroomId=" + classId);
        try {
            assertNotNull(ClassGradebookController.class.getMethod("gradeAssessmentAttempt", String.class, String.class,
                    io.prouzal.assessment.api.dto.GradeAttemptRequest.class, JwtAuthenticationToken.class)
                    .getAnnotation(Transactional.class));
        } catch (NoSuchMethodException exception) {
            throw new AssertionError(exception);
        }
    }

    @Test
    void hidesAttemptsOutsideTheTeachersClassroomFromManualGrading() {
        when(jdbc.queryForObject(anyString(),eq(Integer.class),any(Object[].class))).thenReturn(0);
        assertEquals(404,assertThrows(ResponseStatusException.class,()->controller.gradeAssessmentAttempt(
                "9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c","attempt-foreign",
                new io.prouzal.assessment.api.dto.GradeAttemptRequest(java.util.List.of(
                        new io.prouzal.assessment.api.dto.EssayGradeRequest("question-1",1,null))),
                authentication("teacher-1"))).getStatusCode().value());
        verifyNoInteractions(assessments);
    }

    @Test
    void auditsSuccessfulGradebookReadsWithoutPersistingSearchTermsOrLearnerData() {
        String classId = "9f3f2a2a-0c1e-4e56-9c2a-0a0c1a0c1a0c";
        TeacherGradebookAuditRecorder readAudit = mock(TeacherGradebookAuditRecorder.class);
        ClassGradebookController audited = new ClassGradebookController(jdbc, assessments, audit, readAudit);
        when(jdbc.queryForObject(anyString(), eq(Integer.class), any(Object[].class))).thenReturn(1);
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(java.util.List.of());

        var result = audited.getGradebook(classId, "private learner search", 0, 20, authentication("teacher-1"));

        assertTrue(result.items().isEmpty());
        verify(readAudit).recordRead("teacher-1", "TEACHER_GRADEBOOK_VIEW", "CLASSROOM",
                classId, "page=0;size=20;items=0");
    }

}

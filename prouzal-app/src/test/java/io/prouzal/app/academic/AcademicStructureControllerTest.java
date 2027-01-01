package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AcademicStructureControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final AcademicStructureController controller = new AcademicStructureController(jdbc, audit);

    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test
    void auditsAcademicYearCreationWithoutStoringItsTitle() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin-subject", "n/a"));
        when(jdbc.update(contains("INSERT INTO SCHOOL_ACADEMIC_YEARS"), any(Object[].class))).thenReturn(1);

        var result = controller.createYear(new AcademicStructureController.CreateYear(
                "۱۴۰۶-۱۴۰۷", LocalDate.of(2027, 9, 1), LocalDate.of(2028, 6, 30)));

        verify(audit).record("admin-subject", "ACADEMIC_YEAR_CREATED", "ACADEMIC_YEAR", result.id(),
                "SUCCESS", null, "status=PLANNED");
    }

    @Test
    void rejectsAcademicYearWithEndBeforeStart() {
        var request = new AcademicStructureController.CreateYear("۱۴۰۵-۱۴۰۶", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 8, 31));
        assertThatThrownBy(() -> controller.createYear(request))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(jdbc);
    }

    @Test
    void addingMemberCreatesHistoricalMembershipInterval() {
        String classId = java.util.UUID.randomUUID().toString();
        when(jdbc.queryForObject(contains("CAPACITY"), eq(Integer.class), eq(classId))).thenReturn(30);
        when(jdbc.queryForObject(contains("COUNT(*) FROM SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class), eq(classId)))
                .thenReturn(2);
        when(jdbc.update(contains("INSERT INTO SCHOOL_CLASSROOM_MEMBERS"), any(Object[].class))).thenReturn(1);
        when(jdbc.update(contains("INSERT INTO SCHOOL_CLASSROOM_MEMBER_HISTORY"), any(Object[].class))).thenReturn(1);

        var member = controller.addMember(classId,
                new AcademicStructureController.AddMember("learner-1", "LEARNER"));

        assertThat(member.classroomId()).isEqualTo(classId);
        assertThat(member.role()).isEqualTo("LEARNER");
        verify(jdbc).update(contains("INSERT INTO SCHOOL_CLASSROOM_MEMBER_HISTORY"), any(Object[].class));
    }

    @Test
    void removingMemberClosesMembershipAndTeacherOfferingHistory() {
        String classId = java.util.UUID.randomUUID().toString();
        String memberId = java.util.UUID.randomUUID().toString();
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOMS"), eq(String.class), eq(classId))).thenReturn(classId);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(String.class), eq(memberId), eq(classId)))
                .thenReturn(memberId);
        when(jdbc.update(contains("UPDATE SCHOOL_CLASSROOM_MEMBER_HISTORY"), eq(memberId), eq(classId))).thenReturn(1);
        when(jdbc.update(contains("UPDATE SCHOOL_CLASSROOM_OFFERING_TEACHERS"), eq(memberId), eq(classId), eq(classId)))
                .thenReturn(1);
        when(jdbc.update(contains("DELETE FROM SCHOOL_CLASSROOM_MEMBERS"), eq(memberId), eq(classId))).thenReturn(1);

        controller.removeMember(classId, memberId);

        verify(jdbc).update(contains("UPDATE SCHOOL_CLASSROOM_MEMBER_HISTORY"), eq(memberId), eq(classId));
        verify(jdbc).update(contains("DELETE FROM SCHOOL_CLASSROOM_MEMBERS"), eq(memberId), eq(classId));
    }

    @Test
    void rejectsInvalidAcademicYearIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.classes("not-a-uuid"))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }
}

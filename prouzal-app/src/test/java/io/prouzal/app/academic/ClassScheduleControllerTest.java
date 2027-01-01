package io.prouzal.app.academic;

import io.prouzal.kernel.audit.AuditService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ClassScheduleControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AuditService audit = mock(AuditService.class);
    private final ClassScheduleController controller = new ClassScheduleController(jdbc, audit);

    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }
    private final String classId = UUID.randomUUID().toString();
    private final String courseId = UUID.randomUUID().toString();
    private final String teacher = "teacher-subject-1";

    @Test
    void rejectsInvalidClassIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.adminSchedule("invalid"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(jdbc);
    }

    @Test
    void createsScheduleWhenCourseAndTeacherBelongToClassAndNoConflictExists() { 
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("admin-subject", "n/a"));
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOMS"), eq(Integer.class), eq(classId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(classId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class), eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForList(contains("ORDER BY CLASSROOM_ID FOR UPDATE"), eq(String.class), eq(teacher))).thenReturn(java.util.List.of(classId));
        when(jdbc.queryForList(contains("ORDER BY CLASSROOM_ID FOR UPDATE"), eq(String.class), eq(teacher))).thenReturn(java.util.List.of(classId));
        when(jdbc.queryForObject(contains("SCHOOL_CLASS_SCHEDULES"), eq(Integer.class),
                eq(1), eq(600), eq(540), eq(classId), eq(teacher))).thenReturn(0);
        when(jdbc.update(contains("INSERT INTO SCHOOL_CLASS_SCHEDULES"), any(Object[].class))).thenReturn(1);

        var result = controller.create(classId, new ClassScheduleController.ScheduleRequest(
                courseId, teacher, 1, LocalTime.of(9,0), LocalTime.of(10,0), "کلاس ۱"));

        assertThat(result.classroomId()).isEqualTo(classId);
        assertThat(result.startsAt()).isEqualTo(LocalTime.of(9,0));
        assertThat(result.endsAt()).isEqualTo(LocalTime.of(10,0));
        verify(jdbc).update(contains("INSERT INTO SCHOOL_CLASS_SCHEDULES"), any(Object[].class));
        verify(audit).record("admin-subject", "CLASS_SCHEDULE_CREATED", "CLASS_SCHEDULE", result.id(),
                "SUCCESS", null, "classroomId=" + classId + ";courseId=" + courseId + ";dayOfWeek=1");
    }

    @Test
    void rejectsOverlappingTeacherOrClassSchedule() {
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOMS"), eq(Integer.class), eq(classId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(classId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class), eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForList(contains("ORDER BY CLASSROOM_ID FOR UPDATE"), eq(String.class), eq(teacher))).thenReturn(java.util.List.of(classId));
        when(jdbc.queryForObject(contains("SCHOOL_CLASS_SCHEDULES"), eq(Integer.class),
                eq(1), eq(600), eq(570), eq(classId), eq(teacher))).thenReturn(1);

        assertThatThrownBy(() -> controller.create(classId, new ClassScheduleController.ScheduleRequest(
                courseId, teacher, 1, LocalTime.of(9,30), LocalTime.of(10,0), null)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(jdbc, never()).update(contains("INSERT INTO SCHOOL_CLASS_SCHEDULES"), any(Object[].class));
    }

    @Test
    void rejectsInvalidTimeRange() {
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOMS"), eq(Integer.class), eq(classId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_COURSES"), eq(Integer.class), eq(classId), eq(courseId))).thenReturn(1);
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOM_MEMBERS"), eq(Integer.class), eq(classId), eq(teacher))).thenReturn(1);
        when(jdbc.queryForList(contains("ORDER BY CLASSROOM_ID FOR UPDATE"), eq(String.class), eq(teacher))).thenReturn(java.util.List.of(classId));

        assertThatThrownBy(() -> controller.create(classId, new ClassScheduleController.ScheduleRequest(
                courseId, teacher, 1, LocalTime.of(10,0), LocalTime.of(9,0), null)))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        ex -> assertThat(ex.getStatusCode()).isEqualTo(HttpStatus.BAD_REQUEST));
    }
}

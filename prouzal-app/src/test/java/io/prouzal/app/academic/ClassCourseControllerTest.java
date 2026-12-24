package io.prouzal.app.academic;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class ClassCourseControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService courses = mock(CourseCatalogService.class);
    private final ClassCourseController controller = new ClassCourseController(jdbc, courses);
    private final String classId = UUID.randomUUID().toString();
    private final String courseId = UUID.randomUUID().toString();

    @Test
    void rejectsInvalidClassIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.adminCourses("not-a-uuid"))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verifyNoInteractions(jdbc, courses);
    }

    @Test
    void teacherCannotReadCoursesForClassTheyDoNotTeach() {
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class), eq(classId), eq("teacher-1")))
                .thenReturn(0);
        assertThatThrownBy(() -> controller.teacherCourses(classId, authentication("teacher-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
        verify(courses, never()).get(anyString());
    }

    @Test
    void adminCanAssignPublishedCourseToExistingClass() {
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOMS"), eq(Integer.class), eq(classId))).thenReturn(1);
        when(courses.get(courseId)).thenReturn(new CourseResponse(courseId, "Mathematics", "math", null,
                CourseStatus.PUBLISHED, Instant.now(), Instant.now(), 0));
        when(courses.isPublished(courseId)).thenReturn(true);
        when(jdbc.update(contains("INSERT INTO SCHOOL_CLASSROOM_COURSES"), any(Object[].class))).thenReturn(1);

        var result = controller.assignCourse(classId, new ClassCourseController.AssignCourse(courseId), authentication("admin-1"));

        assertThat(result.courseId()).isEqualTo(courseId);
        assertThat(result.title()).isEqualTo("Mathematics");
        verify(jdbc).update(contains("INSERT INTO SCHOOL_CLASSROOM_COURSES"), any(Object[].class));
        verify(jdbc).update(contains("INSERT INTO SCHOOL_CLASSROOM_OFFERINGS"), any(Object[].class));
    }

    @Test
    void rejectsArchivedCourseAssignment() {
        when(jdbc.queryForObject(contains("SCHOOL_CLASSROOMS"), eq(Integer.class), eq(classId))).thenReturn(1);
        when(courses.get(courseId)).thenReturn(new CourseResponse(courseId, "Mathematics", "math", null,
                CourseStatus.ARCHIVED, Instant.now(), Instant.now(), 0));
        when(courses.isPublished(courseId)).thenReturn(false);

        assertThatThrownBy(() -> controller.assignCourse(classId, new ClassCourseController.AssignCourse(courseId), authentication("admin-1")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
        verify(jdbc, never()).update(contains("INSERT INTO SCHOOL_CLASSROOM_COURSES"), any(Object[].class));
    }

    private static JwtAuthenticationToken authentication(String subject) {
        var jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject)
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(60)).build();
        return new JwtAuthenticationToken(jwt);
    }
}

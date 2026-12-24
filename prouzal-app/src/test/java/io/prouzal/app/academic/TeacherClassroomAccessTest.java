package io.prouzal.app.academic;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class TeacherClassroomAccessTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AcademicStructureController controller = new AcademicStructureController(jdbc);

    @Test
    void teacherRoutesAreOutsideAdminPrefixAndAdminRoutesRequireAdmin() throws Exception {
        assertThat(AcademicStructureController.class.getAnnotation(RequestMapping.class).value()).containsExactly("/api/v1");
        assertThat(AcademicStructureController.class.getMethod("years").getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('ADMIN')");
        assertThat(AcademicStructureController.class.getMethod("teacherClasses", JwtAuthenticationToken.class).getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('TEACHER')");
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = mock(Jwt.class);
        when(jwt.getSubject()).thenReturn(subject);
        JwtAuthenticationToken authentication = mock(JwtAuthenticationToken.class);
        when(authentication.getToken()).thenReturn(jwt);
        return authentication;
    }

    @Test
    void teacherLearnerRosterRequiresTeacherMembership() {
        when(jdbc.queryForObject(contains("MEMBER_ROLE='TEACHER'"), eq(Integer.class), eq("11111111-1111-4111-8111-111111111111"), eq("teacher-subject")))
                .thenReturn(0);

        assertThatThrownBy(() -> controller.teacherLearners("11111111-1111-4111-8111-111111111111", authentication("teacher-subject")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verify(jdbc, never()).query(contains("MEMBER_ROLE='LEARNER'"), any(org.springframework.jdbc.core.RowMapper.class), any(Object[].class));
    }

    @Test
    void teacherWithoutSubjectIsRejected() {
        assertThatThrownBy(() -> controller.teacherClasses(null))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED));
        verifyNoInteractions(jdbc);
    }
}

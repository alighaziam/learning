package io.prouzal.app.academic;

import io.prouzal.catalog.application.CourseCatalogService;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class TeacherOnlineClassOptionsControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService catalog = mock(CourseCatalogService.class);
    private final TeacherOnlineClassOptionsController controller =
            new TeacherOnlineClassOptionsController(jdbc, catalog);
    private final JwtAuthenticationToken teacher = new JwtAuthenticationToken(
            Jwt.withTokenValue("token").header("alg", "none").subject("teacher-1")
                    .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(3600)).build());

    @Test
    void rejectsInvalidPageBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.getOptions(teacher, -1, 100, null))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc, catalog);
    }

    @Test
    void rejectsOversizedSearchBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.getOptions(teacher, 0, 100, "x".repeat(101)))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc, catalog);
    }

    @Test
    void rejectsMissingIdentityBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.getOptions(null, 0, 100, null))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc, catalog);
    }
}

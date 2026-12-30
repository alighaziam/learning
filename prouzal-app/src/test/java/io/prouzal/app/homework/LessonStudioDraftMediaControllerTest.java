package io.prouzal.app.homework;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class LessonStudioDraftMediaControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final LessonStudioDraftMediaController controller = new LessonStudioDraftMediaController(jdbc);

    @Test
    void rejectsFileWithMisleadingImageTypeBeforeWriting() {
        var file = new MockMultipartFile("file", "photo.png", "image/png", "not an image".getBytes());
        assertThatThrownBy(() -> controller.save("image", file, authentication()))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsUnknownMediaKindBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.read("video", authentication())).isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }

    private JwtAuthenticationToken authentication() {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject("learner")
                .issuedAt(Instant.now()).expiresAt(Instant.now().plusSeconds(300)).build();
        return new JwtAuthenticationToken(jwt);
    }
}

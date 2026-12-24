package io.prouzal.app.learning;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LearnerGradebookControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final LearnerGradebookController controller = new LearnerGradebookController(jdbc);

    @Test
    void returnsAnEmptyPageForTheAuthenticatedLearnerOnly() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        var result = controller.getGradebook(null, 0, 10, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        assertEquals(0, result.totalPages());
        assertTrue(result.items().isEmpty());
        verify(jdbc).queryForObject(contains("LEARNER_SUBJECT=?"), eq(Long.class), eq("learner-123"));
        verify(jdbc).query(argThat(sql -> sql.contains("a.LEARNER_SUBJECT=?")
                && sql.contains("e.LEARNER_SUBJECT=?")), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void rejectsMissingJwtIdentityWithoutQueryingDatabase() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook(null, 0, 10, null)).getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidPagingAndOverlongSearch() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook(null, -1, 10, authentication("learner-123"))).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getGradebook("x".repeat(101), 0, 10, authentication("learner-123"))).getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void treatsLikeWildcardsAsLiteralSearchCharacters() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        controller.getGradebook("%_", 0, 10, authentication("learner-123"));

        verify(jdbc).queryForObject(contains("ESCAPE '\\'"), eq(Long.class),
                eq("learner-123"), eq("%\\%\\_%"));
        verify(jdbc).query(argThat(sql -> sql.contains("WHERE LOWER(mc.TITLE) LIKE LOWER(?) ESCAPE '\\'")),
                any(RowMapper.class), any(Object[].class));
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}

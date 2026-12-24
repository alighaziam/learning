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

class LearnerProgressOverviewControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final LearnerProgressOverviewController controller = new LearnerProgressOverviewController(jdbc);

    @Test
    void scopesProgressQueryToAuthenticatedLearnerAndReturnsEmptyPage() {
        when(jdbc.queryForObject(anyString(), eq(Long.class), any(Object[].class))).thenReturn(0L);
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class))).thenReturn(List.of());

        var result = controller.getProgress(null, 0, 10, authentication("learner-123"));

        assertEquals(0, result.totalElements());
        assertEquals(0, result.totalPages());
        assertTrue(result.items().isEmpty());
        verify(jdbc).queryForObject(contains("e.LEARNER_SUBJECT=?"), eq(Long.class), eq("learner-123"));
        verify(jdbc).query(argThat(sql -> sql.contains("e.LEARNER_SUBJECT=?")
                && sql.contains("p.ENROLLMENT_ID=e.ID")
                && sql.contains("l.STATUS='PUBLISHED'")), any(RowMapper.class), any(Object[].class));
    }

    @Test
    void rejectsMissingIdentityWithoutDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(null, 0, 10, null)).getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidPagingAndOverlongSearch() {
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress(null, -1, 10, authentication("learner-123"))).getStatusCode().value());
        assertEquals(400, assertThrows(ResponseStatusException.class,
                () -> controller.getProgress("x".repeat(101), 0, 10, authentication("learner-123"))).getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}

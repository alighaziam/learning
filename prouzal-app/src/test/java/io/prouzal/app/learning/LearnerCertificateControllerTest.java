package io.prouzal.app.learning;

import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.api.dto.CourseResponse;
import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class LearnerCertificateControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService catalog = mock(CourseCatalogService.class);
    private final LearnerCertificateController controller = new LearnerCertificateController(jdbc, catalog);

    @Test
    void rejectsMissingIdentityBeforeDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class,
                () -> controller.mine(null)).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog);
    }

    @Test
    void listsOnlyCertificatesOwnedByAuthenticatedLearner() {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("learner-1"))).thenReturn(List.of());
        assertTrue(controller.mine(authentication("learner-1")).isEmpty());
        verify(jdbc).query(argThat(sql -> sql.contains("LEARNER_SUBJECT=?")
                && sql.contains("ORDER BY ISSUED_AT DESC")), any(RowMapper.class), eq("learner-1"));
    }

    @Test
    void auditsSuccessfulCertificateCollectionReadsWithoutCertificateDetails() {
        LearnerCertificateReadAuditRecorder recorder = mock(LearnerCertificateReadAuditRecorder.class);
        LearnerCertificateController audited = new LearnerCertificateController(jdbc, catalog, null, recorder);
        when(jdbc.query(anyString(), any(RowMapper.class), eq("learner-1")))
                .thenReturn(List.of(new LearnerCertificateController.CertificateResponse(
                        "id", "enrollment", "course", "Java", "serial", Instant.parse("2026-01-01T00:00:00Z"))));

        var result = audited.mine(authentication("learner-1"));

        assertEquals(1, result.size());
        verify(recorder).record("learner-1", 1);
    }

    @Test
    void refusesToIssueForAnEnrollmentThatIsNotCompleted() {
        when(jdbc.query(anyString(), any(RowMapper.class), eq("enrollment-1"), eq("learner-1")))
                .thenReturn(List.of());
        when(jdbc.queryForObject(anyString(), any(RowMapper.class), eq("enrollment-1"), eq("learner-1")))
                .thenReturn(new LearnerCertificateController.EnrollmentSnapshot("enrollment-1", "course-1", "ACTIVE"));
        var error = assertThrows(ResponseStatusException.class,
                () -> controller.issue("enrollment-1", authentication("learner-1")));
        assertEquals(409, error.getStatusCode().value());
        verifyNoInteractions(catalog);
        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void publicVerificationDoesNotExposeLearnerIdentity() {
        when(jdbc.queryForObject(anyString(), any(RowMapper.class), eq("serial-1")))
                .thenReturn(new LearnerCertificateController.CertificateVerification(
                        "serial-1", "Java", Instant.parse("2026-01-01T00:00:00Z"), true));
        var result = controller.verify("serial-1");
        assertTrue(result.valid());
        assertEquals("Java", result.courseTitle());
        assertFalse(result.toString().contains("learner"));
    }

    @Test
    void returnsNotFoundForUnknownSerial() {
        when(jdbc.queryForObject(anyString(), any(RowMapper.class), eq("missing")))
                .thenThrow(new EmptyResultDataAccessException(1));
        assertEquals(404, assertThrows(ResponseStatusException.class,
                () -> controller.verify("missing")).getStatusCode().value());
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }

}

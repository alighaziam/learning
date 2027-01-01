package io.prouzal.app.academic;

import io.prouzal.assessment.application.AssessmentService;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class GuardianLearningOverviewControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final CourseCatalogService catalog = mock(CourseCatalogService.class);
    private final PublishedLessonLookup lessons = mock(PublishedLessonLookup.class);
    private final AssessmentService assessments = mock(AssessmentService.class);
    private final GuardianLearningOverviewController controller =
            new GuardianLearningOverviewController(jdbc, catalog, lessons, assessments);

    @Test
    void refusesToReadLearnerDataWhenGuardianLinkIsNotActive() {
        when(jdbc.queryForList(contains("SCHOOL_GUARDIAN_LINKS"), eq(String.class),
                eq("guardian-1"), eq("learner-1"))).thenReturn(java.util.List.of());

        assertEquals(404, assertThrows(ResponseStatusException.class, () -> controller.overview(
                "learner-1", authentication("guardian-1"))).getStatusCode().value());

        verify(jdbc, never()).queryForMap(anyString(), any(Object[].class));
        verifyNoInteractions(catalog, lessons, assessments);
    }

    @Test
    void refusesBlankLearnerSubjectBeforeDatabaseAccess() {
        assertEquals(404, assertThrows(ResponseStatusException.class, () -> controller.overview(
                " ", authentication("guardian-1"))).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog, lessons, assessments);
    }

    @Test
    void refusesMissingGuardianIdentityBeforeDatabaseAccess() {
        assertEquals(401, assertThrows(ResponseStatusException.class, () -> controller.overview(
                "learner-1", null)).getStatusCode().value());
        verifyNoInteractions(jdbc, catalog, lessons, assessments);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}

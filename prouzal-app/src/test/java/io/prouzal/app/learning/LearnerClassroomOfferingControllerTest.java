package io.prouzal.app.learning;

import org.junit.jupiter.api.Test;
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

class LearnerClassroomOfferingControllerTest {

    private static final String COURSE_ID = "11111111-1111-4111-8111-111111111111";

    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final LearnerClassroomOfferingController controller =
            new LearnerClassroomOfferingController(jdbc);

    @Test
    void listsOnlyActiveOfferingsForAuthenticatedLearnerRosterMembership() {
        var offering = new LearnerClassroomOfferingController.AvailableOffering(
                "offering-1", "classroom-1", "Grade 8 A", "G8", "2026-2027",
                COURSE_ID, Instant.parse("2026-09-01T08:00:00Z"));
        when(jdbc.query(anyString(), any(RowMapper.class), any(Object[].class)))
                .thenReturn(List.of(offering));

        var result = controller.offerings(COURSE_ID, authentication("learner-123"));

        assertEquals(List.of(offering), result);
        verify(jdbc).query(argThat(sql -> sql.contains("o.STATUS='ACTIVE'")
                        && sql.contains("SCHOOL_CLASSROOM_MEMBERS")
                        && sql.contains("m.USER_SUBJECT=?")
                        && sql.contains("m.MEMBER_ROLE='LEARNER'")
                        && sql.contains("FETCH FIRST 100 ROWS ONLY")),
                any(RowMapper.class), eq(COURSE_ID), eq("learner-123"));
    }

    @Test
    void rejectsMissingIdentityWithoutQueryingDatabase() {
        var error = assertThrows(ResponseStatusException.class,
                () -> controller.offerings(COURSE_ID, null));

        assertEquals(401, error.getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsMalformedCourseIdAsNotFoundWithoutQueryingDatabase() {
        var error = assertThrows(ResponseStatusException.class,
                () -> controller.offerings("not-a-uuid", authentication("learner-123")));

        assertEquals(404, error.getStatusCode().value());
        verifyNoInteractions(jdbc);
    }

    private JwtAuthenticationToken authentication(String subject) {
        Jwt jwt = Jwt.withTokenValue("test-token").header("alg", "none").subject(subject).build();
        return new JwtAuthenticationToken(jwt);
    }
}

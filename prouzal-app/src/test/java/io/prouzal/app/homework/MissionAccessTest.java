package io.prouzal.app.homework;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class MissionAccessTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);

    @Test
    void rejectsLearnerOutsideTarget() {
        when(jdbc.queryForObject(contains("TARGET_SUBJECT"), eq(Integer.class), eq("mission"), eq("learner"), eq("learner"))).thenReturn(1);
        assertThatThrownBy(() -> MissionAccess.requireLearner(jdbc, "mission", "learner"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void rejectsSubmissionAfterClosedDeadline() {
        when(jdbc.queryForObject(contains("CLOSE_AT_DUE"), eq(Integer.class), eq("mission"))).thenReturn(1);
        assertThatThrownBy(() -> MissionAccess.requireOpen(jdbc, "mission"))
                .isInstanceOfSatisfying(ResponseStatusException.class, exception -> assertThat(exception.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));
    }

    @Test
    void acceptsAllowedLearnerAndOpenDeadline() {
        when(jdbc.queryForObject(contains("TARGET_SUBJECT"), eq(Integer.class), eq("mission"), eq("learner"), eq("learner"))).thenReturn(0);
        when(jdbc.queryForObject(contains("CLOSE_AT_DUE"), eq(Integer.class), eq("mission"))).thenReturn(0);
        MissionAccess.requireOpen(jdbc, "mission");
        MissionAccess.requireLearner(jdbc, "mission", "learner");
        verify(jdbc).queryForObject(contains("CLOSE_AT_DUE"), eq(Integer.class), eq("mission"));
    }
}

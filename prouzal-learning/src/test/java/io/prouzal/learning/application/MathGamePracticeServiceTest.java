package io.prouzal.learning.application;

import io.prouzal.learning.api.dto.RecordMathGameSessionRequest;
import io.prouzal.learning.application.port.CurrentLearner;
import io.prouzal.learning.infrastructure.persistence.entity.MathGameSessionEntity;
import io.prouzal.learning.infrastructure.persistence.repository.MathGameSessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

class MathGamePracticeServiceTest {
    private static final Instant NOW = Instant.parse("2026-12-26T04:00:00Z");

    private MathGameSessionRepository sessions;
    private CurrentLearner learner;
    private MathGamePracticeService service;

    @BeforeEach
    void setUp() {
        sessions = mock(MathGameSessionRepository.class);
        learner = mock(CurrentLearner.class);
        service = new MathGamePracticeService(sessions, learner, Clock.fixed(NOW, ZoneOffset.UTC));
    }

    @Test
    void recordsResultAgainstAuthenticatedLearnerAndServerTime() {
        when(learner.subject()).thenReturn("learner-1");
        when(sessions.save(any(MathGameSessionEntity.class))).thenAnswer(invocation -> invocation.getArgument(0));

        var result = service.record(new RecordMathGameSessionRequest(4, 9, 125));

        assertThat(result.id()).isNotBlank();
        assertThat(result.grade()).isEqualTo(4);
        assertThat(result.score()).isEqualTo(9);
        assertThat(result.durationSeconds()).isEqualTo(125);
        assertThat(result.completedAt()).isEqualTo(NOW);
        verify(sessions).save(argThat(session -> session.getLearnerSubject().equals("learner-1")
                && session.getGrade() == 4 && session.getScore() == 9));
    }

    @Test
    void rejectsMissingLearnerIdentity() {
        when(learner.subject()).thenReturn(" ");

        assertThatThrownBy(() -> service.record(new RecordMathGameSessionRequest(2, 8, 50)))
                .isInstanceOf(ResponseStatusException.class)
                .hasMessageContaining("401");

        verifyNoInteractions(sessions);
    }

    @Test
    void rejectsInvalidGradeScoreAndDuration() {
        when(learner.subject()).thenReturn("learner-1");

        assertThatThrownBy(() -> service.record(new RecordMathGameSessionRequest(7, 8, 50)))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.record(new RecordMathGameSessionRequest(2, 11, 50)))
                .isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.record(new RecordMathGameSessionRequest(2, 8, 3601)))
                .isInstanceOf(ResponseStatusException.class);

        verifyNoInteractions(sessions);
    }

    @Test
    void returnsOnlyAuthenticatedLearnersHistoryInStableNewestFirstPages() {
        when(learner.subject()).thenReturn("learner-1");
        var first = new MathGameSessionEntity("learner-1", 3, 10, 90, NOW);
        var second = new MathGameSessionEntity("learner-1", 2, 7, 110, NOW.minusSeconds(60));
        when(sessions.findAllByLearnerSubject(eq("learner-1"), any()))
                .thenReturn(new PageImpl<>(List.of(first, second),
                        PageRequest.of(0, 10, Sort.by(Sort.Direction.DESC, "completedAt")
                                .and(Sort.by(Sort.Direction.DESC, "id"))), 2));

        var result = service.history(0, 10);

        assertThat(result.items()).extracting(io.prouzal.learning.api.dto.MathGameSessionResponse::score).containsExactly(10, 7);
        assertThat(result.totalElements()).isEqualTo(2);
        verify(sessions).findAllByLearnerSubject(eq("learner-1"), any());
    }

    @Test
    void rejectsOutOfRangeHistoryPagination() {
        when(learner.subject()).thenReturn("learner-1");

        assertThatThrownBy(() -> service.history(-1, 10)).isInstanceOf(ResponseStatusException.class);
        assertThatThrownBy(() -> service.history(0, 51)).isInstanceOf(ResponseStatusException.class);

        verifyNoInteractions(sessions);
    }
}

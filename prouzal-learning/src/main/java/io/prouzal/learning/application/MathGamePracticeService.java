package io.prouzal.learning.application;

import io.prouzal.learning.api.dto.MathGameSessionPageResponse;
import io.prouzal.learning.api.dto.MathGameSessionResponse;
import io.prouzal.learning.api.dto.RecordMathGameSessionRequest;
import io.prouzal.learning.application.port.CurrentLearner;
import io.prouzal.learning.infrastructure.persistence.entity.MathGameSessionEntity;
import io.prouzal.learning.infrastructure.persistence.repository.MathGameSessionRepository;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.time.Clock;

@Service
public class MathGamePracticeService {
    private static final int MAX_PAGE_SIZE = 50;

    private final MathGameSessionRepository sessions;
    private final CurrentLearner learner;
    private final Clock clock;

    @Autowired
    public MathGamePracticeService(MathGameSessionRepository sessions, CurrentLearner learner) {
        this(sessions, learner, Clock.systemUTC());
    }

    MathGamePracticeService(MathGameSessionRepository sessions, CurrentLearner learner, Clock clock) {
        this.sessions = sessions;
        this.learner = learner;
        this.clock = clock;
    }

    @Transactional
    public MathGameSessionResponse record(RecordMathGameSessionRequest request) {
        String subject = requireLearner();
        if (request.grade() < 1 || request.grade() > 6
                || request.score() < 0 || request.score() > 10
                || request.durationSeconds() < 0 || request.durationSeconds() > 3600) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid math game result");
        }

        MathGameSessionEntity saved = sessions.save(new MathGameSessionEntity(
                subject, request.grade(), request.score(), request.durationSeconds(), clock.instant()));
        return response(saved);
    }

    @Transactional(readOnly = true)
    public MathGameSessionPageResponse history(int page, int size) {
        String subject = requireLearner();
        if (page < 0 || size < 1 || size > MAX_PAGE_SIZE) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST,
                    "page must be >= 0 and size between 1 and 50");
        }

        var result = sessions.findAllByLearnerSubject(subject,
                PageRequest.of(page, size,
                        Sort.by(Sort.Direction.DESC, "completedAt").and(Sort.by(Sort.Direction.DESC, "id"))));
        return new MathGameSessionPageResponse(
                result.getContent().stream().map(this::response).toList(),
                result.getNumber(), result.getSize(), result.getTotalElements(), result.getTotalPages());
    }

    private String requireLearner() {
        String subject = learner.subject();
        if (subject == null || subject.isBlank()) {
            throw new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Learner identity is missing");
        }
        return subject;
    }

    private MathGameSessionResponse response(MathGameSessionEntity session) {
        return new MathGameSessionResponse(session.getId(), session.getGrade(), session.getScore(),
                session.getDurationSeconds(), session.getCompletedAt());
    }
}

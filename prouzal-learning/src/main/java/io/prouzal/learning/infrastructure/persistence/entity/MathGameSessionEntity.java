package io.prouzal.learning.infrastructure.persistence.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "LEARNING_MATH_GAME_SESSIONS")
public class MathGameSessionEntity {
    @Id
    @Column(name = "ID", length = 36, nullable = false, updatable = false)
    private String id;

    @Column(name = "LEARNER_SUBJECT", length = 255, nullable = false, updatable = false)
    private String learnerSubject;

    @Column(name = "GRADE", nullable = false, updatable = false)
    private int grade;

    @Column(name = "SCORE", nullable = false, updatable = false)
    private int score;

    @Column(name = "DURATION_SECONDS", nullable = false, updatable = false)
    private int durationSeconds;

    @Column(name = "COMPLETED_AT", nullable = false, updatable = false)
    private Instant completedAt;

    @Version
    @Column(name = "VERSION", nullable = false)
    private long version;

    protected MathGameSessionEntity() {
    }

    public MathGameSessionEntity(String learnerSubject, int grade, int score,
                                 int durationSeconds, Instant completedAt) {
        this.id = UUID.randomUUID().toString();
        this.learnerSubject = learnerSubject;
        this.grade = grade;
        this.score = score;
        this.durationSeconds = durationSeconds;
        this.completedAt = completedAt;
    }

    public String getId() {
        return id;
    }

    public String getLearnerSubject() {
        return learnerSubject;
    }

    public int getGrade() {
        return grade;
    }

    public int getScore() {
        return score;
    }

    public int getDurationSeconds() {
        return durationSeconds;
    }

    public Instant getCompletedAt() {
        return completedAt;
    }
}

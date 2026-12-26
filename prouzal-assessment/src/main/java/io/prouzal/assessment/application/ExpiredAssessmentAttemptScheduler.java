package io.prouzal.assessment.application;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.context.annotation.Profile;

/**
 * Finalizes timed-out attempts even when learners do not revisit the exam page.
 * The service locks a bounded batch and performs scoring and outbox writes atomically.
 */
@Component
@Profile("!test")
public class ExpiredAssessmentAttemptScheduler {
    private static final Logger log = LoggerFactory.getLogger(ExpiredAssessmentAttemptScheduler.class);
    private final AssessmentService assessments;

    public ExpiredAssessmentAttemptScheduler(AssessmentService assessments) {
        this.assessments = assessments;
    }

    @Scheduled(fixedDelayString = "${prouzal.assessment.expiry-scan-delay-ms:15000}")
    public void finalizeExpiredAttempts() {
        int finalized = assessments.finalizeExpiredAttempts();
        if (finalized > 0) {
            log.info("Automatically finalized {} expired assessment attempt(s)", finalized);
        }
    }
}

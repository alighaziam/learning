package io.prouzal.assessment.api;

import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;

import static org.assertj.core.api.Assertions.assertThat;

class LearnerAssessmentControllerAuthorizationTest {

    @Test
    void requiresLearnerRoleForEverySelfServiceAssessmentEndpoint() {
        PreAuthorize authorization = LearnerAssessmentController.class.getAnnotation(PreAuthorize.class);

        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("hasRole('LEARNER')");
    }
}

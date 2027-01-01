package io.prouzal.app.security;

import io.prouzal.app.academic.LearnerAttendanceController;
import io.prouzal.app.learning.LearnerCertificateController;
import io.prouzal.app.learning.LearnerClassroomOfferingController;
import io.prouzal.app.learning.LearnerGradebookController;
import io.prouzal.app.learning.LearnerProgressOverviewController;
import io.prouzal.app.media.LearnerLessonController;
import io.prouzal.billing.api.BillingController;
import io.prouzal.users.api.UserProfileController;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import static org.assertj.core.api.Assertions.assertThat;

class LearnerApiRoleBoundaryTest {

    @Test
    void learnerOwnedEndpointsRequireLearnerRole() throws NoSuchMethodException {
        assertLearnerRole(LearnerClassroomOfferingController.class);
        assertLearnerRole(LearnerLessonController.class);
        assertLearnerRole(LearnerAttendanceController.class);
        assertLearnerRole(LearnerGradebookController.class);
        assertLearnerRole(LearnerProgressOverviewController.class);
        assertLearnerRole(BillingController.class);
        assertMethodLearnerRole(LearnerCertificateController.class.getMethod("mine", JwtAuthenticationToken.class));
        assertMethodLearnerRole(LearnerCertificateController.class.getMethod(
                "issue", String.class, JwtAuthenticationToken.class));
    }

    @Test
    void selfProfileRequiresAuthenticationButIsNotLearnerSpecific() {
        PreAuthorize authorization = UserProfileController.class.getAnnotation(PreAuthorize.class);
        assertThat(authorization).isNotNull();
        assertThat(authorization.value()).isEqualTo("isAuthenticated()");
    }

    private void assertLearnerRole(Class<?> controller) {
        PreAuthorize authorization = controller.getAnnotation(PreAuthorize.class);
        assertThat(authorization).as(controller.getSimpleName()).isNotNull();
        assertThat(authorization.value()).as(controller.getSimpleName()).isEqualTo("hasRole('LEARNER')");
    }

    private void assertMethodLearnerRole(java.lang.reflect.Method method) {
        PreAuthorize authorization = method.getAnnotation(PreAuthorize.class);
        assertThat(authorization).as(method.getName()).isNotNull();
        assertThat(authorization.value()).as(method.getName()).isEqualTo("hasRole('LEARNER')");
    }
}

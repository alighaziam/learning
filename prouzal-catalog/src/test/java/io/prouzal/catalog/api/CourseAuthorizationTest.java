package io.prouzal.catalog.api;

import io.prouzal.catalog.application.CourseCatalogService;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.AnnotationConfigApplicationContext;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.TestingAuthenticationToken;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

class CourseAuthorizationTest {
    @Configuration
    @EnableMethodSecurity
    static class TestConfiguration {
        @Bean CourseCatalogService service() { return mock(CourseCatalogService.class); }
        @Bean AdminCourseCatalogController controller(CourseCatalogService service) {
            return new AdminCourseCatalogController(service);
        }
    }

    @AfterEach
    void clearSecurityContext() { SecurityContextHolder.clearContext(); }

    @Test
    void limitsReadAndWriteOperationsByRole() {
        try (var context = new AnnotationConfigApplicationContext(TestConfiguration.class)) {
            var controller = context.getBean(AdminCourseCatalogController.class);
            authenticate("ROLE_COURSES_READ");
            assertThatCode(() -> controller.get("course")).doesNotThrowAnyException();
            assertThatThrownBy(() -> controller.archive("course", currentAuthentication()))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.create(null, currentAuthentication()))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.update("course", null, currentAuthentication()))
                    .isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.changeStatus("course", null, currentAuthentication()))
                    .isInstanceOf(AccessDeniedException.class);

            authenticate("ROLE_COURSES_WRITE");
            assertThatCode(() -> controller.get("course")).doesNotThrowAnyException();
            assertThatCode(() -> controller.archive("course", currentAuthentication())).doesNotThrowAnyException();

            authenticate("ROLE_ADMIN");
            assertThatCode(() -> controller.archive("course", currentAuthentication())).doesNotThrowAnyException();

            authenticate("ROLE_STUDENT");
            assertThatThrownBy(() -> controller.get("course")).isInstanceOf(AccessDeniedException.class);
            assertThatThrownBy(() -> controller.archive("course", currentAuthentication()))
                    .isInstanceOf(AccessDeniedException.class);
        }
    }

    private Authentication currentAuthentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private void authenticate(String role) {
        SecurityContextHolder.getContext().setAuthentication(
                new TestingAuthenticationToken("user", "unused", role));
    }
}

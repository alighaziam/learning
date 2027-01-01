package io.prouzal.app.admin;

import io.prouzal.billing.application.AdminInvoiceQueryService;
import io.prouzal.billing.domain.model.InvoiceStatus;
import io.prouzal.billing.infrastructure.persistence.entity.InvoiceEntity;
import io.prouzal.billing.infrastructure.persistence.repository.InvoiceRepository;
import io.prouzal.learning.application.AdminEnrollmentQueryService;
import io.prouzal.kernel.audit.AuditService;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import io.prouzal.learning.infrastructure.persistence.entity.EnrollmentEntity;
import io.prouzal.learning.infrastructure.persistence.repository.EnrollmentRepository;
import io.prouzal.notification.application.AdminNotificationQueryService;
import io.prouzal.notification.application.NotificationCommandService;
import io.prouzal.notification.domain.model.NotificationStatus;
import io.prouzal.notification.infrastructure.persistence.entity.NotificationEntity;
import io.prouzal.notification.infrastructure.persistence.repository.NotificationRepository;
import org.junit.jupiter.api.Test;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;

import java.math.BigDecimal;
import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;

@DataJpaTest(properties = {"spring.datasource.url=jdbc:h2:mem:admin-lists;DB_CLOSE_DELAY=-1;MODE=Oracle", "spring.jpa.hibernate.ddl-auto=create-drop", "spring.flyway.enabled=false"})
class AdminListsIntegrationTest {
    @SpringBootConfiguration
    @EnableAutoConfiguration
    @EntityScan(basePackageClasses = {EnrollmentEntity.class, NotificationEntity.class, InvoiceEntity.class})
    @EnableJpaRepositories(basePackageClasses = {EnrollmentRepository.class, NotificationRepository.class, InvoiceRepository.class})
    static class TestApplication {}

    @org.springframework.beans.factory.annotation.Autowired EnrollmentRepository enrollments;
    @org.springframework.beans.factory.annotation.Autowired NotificationRepository notifications;
    @org.springframework.beans.factory.annotation.Autowired InvoiceRepository invoices;

    private AdminListsController controller() {
        return new AdminListsController(new AdminEnrollmentQueryService(enrollments),
                new AdminNotificationQueryService(notifications), new AdminInvoiceQueryService(invoices), mock(NotificationCommandService.class), mock(AuditService.class));
    }

    @Test
    void filtersAndPaginatesAcrossLearners() {
        var now = Instant.parse("2026-01-01T00:00:00Z");
        enrollments.save(new EnrollmentEntity("learner-one", "course-a", now));
        enrollments.save(new EnrollmentEntity("learner-two", "course-b", now.plusSeconds(1)));

        var first = controller().enrollments(0, 1, EnrollmentStatus.ACTIVE, "LEARNER", authentication());
        var second = controller().enrollments(1, 1, EnrollmentStatus.ACTIVE, "LEARNER", authentication());
        assertThat(first.getTotalElements()).isEqualTo(2);
        assertThat(first.getContent().getFirst().learnerSubject()).isEqualTo("learner-two");
        assertThat(second.getContent().getFirst().learnerSubject()).isEqualTo("learner-one");
        assertThat(controller().enrollments(0, 10, EnrollmentStatus.CANCELLED, null, authentication())).isEmpty();
        assertThat(controller().enrollments(0, 10, null, "%", authentication())).isEmpty();
    }

    @Test
    void filtersInvoicesAndNotificationsWithoutReturningNotificationPayload() {
        var now = Instant.parse("2026-01-01T00:00:00Z");
        invoices.save(InvoiceEntity.draft("learner-one", "course-a", "Course", new BigDecimal("12.00"), "USD", now));
        notifications.save(NotificationEntity.pending("learner-one", "IN_APP", "welcome", "sensitive payload", "unique-key", now));

        assertThat(controller().invoices(0, 10, InvoiceStatus.DRAFT, "learner-one", authentication()).getTotalElements()).isEqualTo(1);
        var notification = controller().notifications(0, 10, NotificationStatus.PENDING, "WELCOME", authentication()).getContent().getFirst();
        assertThat(notification.templateKey()).isEqualTo("welcome");
        assertThat(notification.toString()).doesNotContain("sensitive payload");
    }
    private UsernamePasswordAuthenticationToken authentication() {
        return new UsernamePasswordAuthenticationToken("admin-subject", "n/a");
    }

}

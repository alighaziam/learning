package io.prouzal.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication(scanBasePackages = "io.prouzal")
@EnableScheduling
@EntityScan(basePackages = {
        "io.prouzal.users.infrastructure.persistence.entity",
        "io.prouzal.catalog.infrastructure.persistence.entity",
        "io.prouzal.learning.infrastructure.persistence.entity",
        "io.prouzal.content.infrastructure.persistence.entity",
        "io.prouzal.assessment.infrastructure.persistence.entity",
        "io.prouzal.billing.infrastructure.persistence.entity",
        "io.prouzal.notification.infrastructure.persistence.entity",
        "io.prouzal.analytics.infrastructure.persistence.entity",
        "io.prouzal.kernel.outbox",
        "io.prouzal.kernel.audit",
        "io.prouzal.app.messaging.inbox"
})
@EnableJpaRepositories(basePackages = {
        "io.prouzal.users.infrastructure.persistence.repository",
        "io.prouzal.catalog.infrastructure.persistence.repository",
        "io.prouzal.learning.infrastructure.persistence.repository",
        "io.prouzal.content.infrastructure.persistence.repository",
        "io.prouzal.assessment.infrastructure.persistence.repository",
        "io.prouzal.billing.infrastructure.persistence.repository",
        "io.prouzal.notification.infrastructure.persistence.repository",
        "io.prouzal.analytics.infrastructure.persistence.repository",
        "io.prouzal.kernel.outbox",
        "io.prouzal.kernel.audit",
        "io.prouzal.app.messaging.inbox"
})
public class ProuzalApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProuzalApplication.class, args);
    }
}

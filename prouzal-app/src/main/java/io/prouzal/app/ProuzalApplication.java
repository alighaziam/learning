package io.prouzal.app;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;

@SpringBootApplication(scanBasePackages = "io.prouzal")
@EntityScan(basePackages = {
        "io.prouzal.users.infrastructure.persistence.entity",
        "io.prouzal.catalog.infrastructure.persistence.entity",
        "io.prouzal.learning.infrastructure.persistence.entity",
        "io.prouzal.content.infrastructure.persistence.entity",
        "io.prouzal.assessment.infrastructure.persistence.entity",
        "io.prouzal.billing.infrastructure.persistence.entity",
        "io.prouzal.notification.infrastructure.persistence.entity"
})
@EnableJpaRepositories(basePackages = {
        "io.prouzal.users.infrastructure.persistence.repository",
        "io.prouzal.catalog.infrastructure.persistence.repository",
        "io.prouzal.learning.infrastructure.persistence.repository",
        "io.prouzal.content.infrastructure.persistence.repository",
        "io.prouzal.assessment.infrastructure.persistence.repository",
        "io.prouzal.billing.infrastructure.persistence.repository",
        "io.prouzal.notification.infrastructure.persistence.repository"
})
public class ProuzalApplication {

    public static void main(String[] args) {
        SpringApplication.run(ProuzalApplication.class, args);
    }
}

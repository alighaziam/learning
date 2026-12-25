package io.prouzal.app.config;

import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.nio.charset.StandardCharsets;

import static org.assertj.core.api.Assertions.assertThat;

class ProductionProfileConfigurationTest {

    @Test
    void productionProfileRequiresExternalInfrastructureAndIdentityConfiguration() throws IOException {
        String configuration;
        try (var input = new ClassPathResource("application-prod.yml").getInputStream()) {
            configuration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(configuration)
                .contains("${DB_URL}", "${DB_USERNAME}", "${DB_PASSWORD}")
                .contains("${OIDC_ISSUER_URI}", "${PROUZAL_CORS_ALLOWED_ORIGINS}")
                .contains("${REDIS_PASSWORD}", "${RABBITMQ_PASSWORD}")
                .contains("${KEYCLOAK_SERVICE_CLIENT_SECRET}")
                .contains("${LIVEKIT_URL}", "${LIVEKIT_API_KEY}", "${LIVEKIT_API_SECRET}")
                .contains("storage: s3")
                .contains("${PROUZAL_MEDIA_S3_SECRET_KEY}")
                .doesNotContain("localhost", "change-me", "start-dev");
    }

    @Test
    void productionProfileUsesForwardedHeadersAndHidesHealthDetails() throws IOException {
        String configuration;
        try (var input = new ClassPathResource("application-prod.yml").getInputStream()) {
            configuration = new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }

        assertThat(configuration)
                .contains("forward-headers-strategy: framework")
                .contains("show-details: never")
                .contains("include: health,info,metrics");
    }
}

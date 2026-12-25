package io.prouzal.identity.infrastructure.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.stream.StreamSupport;

import static org.assertj.core.api.Assertions.assertThat;

class KeycloakRealmConfigurationTest {

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final JsonNode realm = loadRealm();

    @Test
    void enablesRealmBruteForceProtectionAndDisablesSelfRegistration() {
        assertThat(realm.path("realm").asText()).isEqualTo("prouzal");
        assertThat(realm.path("enabled").asBoolean()).isTrue();
        assertThat(realm.path("registrationAllowed").asBoolean()).isFalse();
        assertThat(realm.path("bruteForceProtected").asBoolean()).isTrue();
        assertThat(realm.path("failureFactor").asInt()).isPositive();
    }

    @Test
    void configuresBrowserClientForAuthorizationCodeWithPkceAndNoPasswordGrant() {
        JsonNode client = client("prouzal-web");

        assertThat(client.path("enabled").asBoolean()).isTrue();
        assertThat(client.path("publicClient").asBoolean()).isTrue();
        assertThat(client.path("standardFlowEnabled").asBoolean()).isTrue();
        assertThat(client.path("directAccessGrantsEnabled").asBoolean()).isFalse();
        assertThat(client.path("attributes").path("pkce.code.challenge.method").asText())
                .isEqualTo("S256");
        assertThat(client.has("secret")).isFalse();
    }

    @Test
    void restrictsDevelopmentRedirectsAndWebOriginsToLocalFrontendHosts() {
        JsonNode client = client("prouzal-web");
        List<String> redirectUris = strings(client.path("redirectUris"));
        List<String> webOrigins = strings(client.path("webOrigins"));

        assertThat(redirectUris).isNotEmpty()
                .allSatisfy(uri -> assertThat(uri)
                        .matches("https?://(localhost|127\\.0\\.0\\.1):4200/.*"));
        assertThat(webOrigins).contains("http://localhost:4200", "http://127.0.0.1:4200")
                .allSatisfy(origin -> assertThat(origin)
                        .matches("https?://(localhost|127\\.0\\.0\\.1):4200"));
        assertThat(webOrigins).doesNotContain("*");
    }

    @Test
    void declaresApplicationRolesAndKeepsBootstrapPasswordAsEnvironmentPlaceholder() {
        List<String> roles = StreamSupport.stream(
                        realm.path("roles").path("realm").spliterator(), false)
                .map(role -> role.path("name").asText())
                .toList();
        JsonNode admin = realm.path("users").get(0);
        JsonNode password = admin.path("credentials").get(0).path("value");

        assertThat(roles).contains("ADMIN", "COURSES_READ", "COURSES_WRITE");
        assertThat(admin.path("username").asText()).isEqualTo("prouzal-admin");
        assertThat(password.asText()).isEqualTo("${PROUZAL_ADMIN_PASSWORD}");
    }

    private JsonNode client(String clientId) {
        for (JsonNode candidate : realm.path("clients")) {
            if (clientId.equals(candidate.path("clientId").asText())) {
                return candidate;
            }
        }
        throw new AssertionError("Missing Keycloak client: " + clientId);
    }

    private List<String> strings(JsonNode array) {
        return StreamSupport.stream(array.spliterator(), false)
                .map(JsonNode::asText)
                .toList();
    }

    private static JsonNode loadRealm() {
        Path directory = Path.of("").toAbsolutePath();
        for (int depth = 0; depth < 6 && directory != null; depth++, directory = directory.getParent()) {
            Path realmFile = directory.resolve("infra/keycloak-realm.json");
            if (Files.isRegularFile(realmFile)) {
                try {
                    return OBJECT_MAPPER.readTree(realmFile.toFile());
                } catch (IOException exception) {
                    throw new IllegalStateException("Cannot read " + realmFile, exception);
                }
            }
        }
        throw new IllegalStateException("Cannot locate infra/keycloak-realm.json from the test working directory");
    }
}

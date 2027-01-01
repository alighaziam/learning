package io.prouzal.app.admin;

import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.server.ResponseStatusException;

import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class IdentityAdminControllerTest {
    private static JwtAuthenticationToken administrator() {
        return new JwtAuthenticationToken(Jwt.withTokenValue("test-token").header("alg", "none").subject("admin-subject").build());
    }

    private static IdentityAdminController controller(String url, String secret) {
        return new IdentityAdminController(url, "prouzal", "service", secret, new IdentityAdminAuditRecorder(org.mockito.Mockito.mock(io.prouzal.kernel.audit.AuditService.class)));
    }

    @Test
    void countsAndUpdatesUsersWithoutRetainingEmailVerification() throws Exception {
        var updateBody = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var id = "11111111-1111-1111-1111-111111111111";
        server.createContext("/realms/prouzal/protocol/openid-connect/token", exchange -> {
            var body = "{\"access_token\":\"service-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.createContext("/admin/realms/prouzal/users/count", exchange -> {
            var body = "42".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.createContext("/admin/realms/prouzal/users/" + id, exchange -> {
            if (exchange.getRequestMethod().equals("PUT")) {
                updateBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(204, -1); exchange.close();
            } else {
                var body = "{\"username\":\"student\",\"email\":\"old@example.org\",\"enabled\":true}".getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) { output.write(body); }
            }
        });
        server.start();
        try {
            var controller = controller("http://127.0.0.1:" + server.getAddress().getPort(), "secret");
            assertThat(controller.userCount("student", administrator())).isEqualTo(42);
            controller.updateUser(id, new IdentityAdminController.UserDetails("First", "Last", "new@example.org"), administrator());
            assertThat(updateBody.get()).contains("new@example.org", "\"emailVerified\":false");
            assertThatThrownBy(() -> controller.userCount("x".repeat(101), administrator())).isInstanceOf(ResponseStatusException.class);
        } finally { server.stop(0); }
    }

    @Test
    void rejectsServiceAccountNamesAfterNormalizingInput() {
        var controller = controller("http://localhost:1", "secret");
        var request = new IdentityAdminController.NewUser(" Service-Account-example ", "student@example.org", "First", "Last", "long-password-123");
        assertThatThrownBy(() -> controller.create(request, administrator())).isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(400));
    }

    @Test
    void resetsPasswordAndEndsUserSessions() throws Exception {
        var passwordBody = new AtomicReference<String>();
        var logoutAuthorization = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        var id = "11111111-1111-1111-1111-111111111111";
        server.createContext("/realms/prouzal/protocol/openid-connect/token", exchange -> {
            var body = "{\"access_token\":\"service-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.createContext("/admin/realms/prouzal/users/" + id, exchange -> {
            var path = exchange.getRequestURI().getPath();
            if (path.endsWith("/reset-password")) {
                passwordBody.set(new String(exchange.getRequestBody().readAllBytes(), StandardCharsets.UTF_8));
                exchange.sendResponseHeaders(204, -1);
            } else if (path.endsWith("/logout")) {
                logoutAuthorization.set(exchange.getRequestHeaders().getFirst("Authorization"));
                exchange.sendResponseHeaders(204, -1);
            } else {
                var body = ("{\"id\":\"" + id + "\",\"username\":\"student\",\"enabled\":true}").getBytes(StandardCharsets.UTF_8);
                exchange.getResponseHeaders().set("Content-Type", "application/json");
                exchange.sendResponseHeaders(200, body.length);
                try (var output = exchange.getResponseBody()) { output.write(body); }
            }
            exchange.close();
        });
        server.start();
        try {
            var controller = controller("http://127.0.0.1:" + server.getAddress().getPort(), "secret");
            controller.resetPassword(id, new IdentityAdminController.PasswordRequest("new-password-123"), administrator());
            assertThat(passwordBody.get()).contains("new-password-123", "\"temporary\":false");
            assertThat(logoutAuthorization.get()).isEqualTo("Bearer service-token");
        } finally { server.stop(0); }
    }

    @Test
    void deniesManagementWhenServiceAccountIsNotConfigured() {
        var controller = controller("http://localhost:1", "");
        assertThatThrownBy(() -> controller.users(0, 20, "", administrator())).isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(503));
        assertThat(IdentityAdminController.class.getAnnotation(PreAuthorize.class).value()).isEqualTo("hasRole('ADMIN')");
    }

    @Test
    void queriesUsersUsingServiceTokenAndBoundsPagination() throws Exception {
        var authHeader = new AtomicReference<String>();
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/realms/prouzal/protocol/openid-connect/token", exchange -> {
            var body = "{\"access_token\":\"service-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.createContext("/admin/realms/prouzal/users", exchange -> {
            authHeader.set(exchange.getRequestHeaders().getFirst("Authorization"));
            var body = "[{\"id\":\"123\",\"username\":\"student\",\"enabled\":true}]".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json"); exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.start();
        try {
            var controller = controller("http://127.0.0.1:" + server.getAddress().getPort(), "secret");
            assertThat(controller.users(0, 20, "student", administrator())).extracting(IdentityAdminController.User::username).containsExactly("student");
            assertThat(authHeader.get()).isEqualTo("Bearer service-token");
            assertThatThrownBy(() -> controller.users(0, 101, "", administrator())).isInstanceOf(ResponseStatusException.class);
        } finally { server.stop(0); }
    }

    @Test
    void auditsSuccessfulIdentityDirectoryReadsWithoutStoringSearchTerms() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/realms/prouzal/protocol/openid-connect/token", exchange -> {
            var body = "{\"access_token\":\"service-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.createContext("/admin/realms/prouzal/users", exchange -> {
            var body = "[]".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        var auditRecorder = org.mockito.Mockito.spy(new IdentityAdminAuditRecorder(
                org.mockito.Mockito.mock(io.prouzal.kernel.audit.AuditService.class)));
        server.start();
        try {
            var controller = new IdentityAdminController("http://127.0.0.1:" + server.getAddress().getPort(),
                    "prouzal", "service", "secret", auditRecorder);
            assertThat(controller.users(0, 20, "private-search-term", administrator())).isEmpty();
            org.mockito.Mockito.verify(auditRecorder).recordIntent("admin-subject", "IDENTITY_USERS_LIST", "REALM");
            org.mockito.Mockito.verify(auditRecorder).recordOutcome("admin-subject", "IDENTITY_USERS_LIST", "REALM", true);
        } finally { server.stop(0); }
    }

    @Test
    void recordsFailedIdentityDirectoryReadsForReconciliation() throws Exception {
        var server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
        server.createContext("/realms/prouzal/protocol/openid-connect/token", exchange -> {
            var body = "{\"access_token\":\"service-token\"}".getBytes(StandardCharsets.UTF_8);
            exchange.getResponseHeaders().set("Content-Type", "application/json");
            exchange.sendResponseHeaders(200, body.length);
            try (var output = exchange.getResponseBody()) { output.write(body); }
        });
        server.createContext("/admin/realms/prouzal/users", exchange -> {
            exchange.sendResponseHeaders(503, -1);
            exchange.close();
        });
        var auditRecorder = org.mockito.Mockito.spy(new IdentityAdminAuditRecorder(
                org.mockito.Mockito.mock(io.prouzal.kernel.audit.AuditService.class)));
        server.start();
        try {
            var controller = new IdentityAdminController("http://127.0.0.1:" + server.getAddress().getPort(),
                    "prouzal", "service", "secret", auditRecorder);
            assertThatThrownBy(() -> controller.users(0, 20, "", administrator()))
                    .isInstanceOf(ResponseStatusException.class);
            org.mockito.Mockito.verify(auditRecorder).recordIntent("admin-subject", "IDENTITY_USERS_LIST", "REALM");
            org.mockito.Mockito.verify(auditRecorder).recordOutcome("admin-subject", "IDENTITY_USERS_LIST", "REALM", false);
        } finally { server.stop(0); }
    }

}

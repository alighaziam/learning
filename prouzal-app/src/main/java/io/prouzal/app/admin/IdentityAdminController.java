package io.prouzal.app.admin;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.util.LinkedMultiValueMap;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

@RestController
@RequestMapping("/api/v1/admin/identity")
@PreAuthorize("hasRole('ADMIN')")
public class IdentityAdminController {
    private static final Logger log = LoggerFactory.getLogger(IdentityAdminController.class);
    private static final String REALM_ENTITY = "REALM";
    private final RestClient client;
    private final String realm;
    private final String clientId;
    private final String secret;
    private final IdentityAdminAuditRecorder auditRecorder;

    public IdentityAdminController(@Value("${prouzal.identity.admin-url:http://localhost:8081}") String url,
                                   @Value("${prouzal.identity.realm:prouzal}") String realm,
                                   @Value("${prouzal.identity.client-id:prouzal-admin-service}") String clientId,
                                   @Value("${prouzal.identity.client-secret:}") String secret,
                                   IdentityAdminAuditRecorder auditRecorder) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000); factory.setReadTimeout(10000);
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
        this.realm = realm; this.clientId = clientId; this.secret = secret;
        this.auditRecorder = auditRecorder;
    }

    @GetMapping("/users")
    public List<User> users(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
                            @RequestParam(defaultValue = "") String q, JwtAuthenticationToken authentication) {
        if (page < 0 || size < 1 || size > 100 || page > 100000 || q.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return executeAuditedRead(authentication, "IDENTITY_USERS_LIST", REALM_ENTITY,
                () -> get("/admin/realms/{realm}/users?first={first}&max={max}&search={search}",
                        new ParameterizedTypeReference<List<User>>() {}, realm, page * size, size, q));
    }

    @GetMapping("/users/count")
    public Integer userCount(@RequestParam(defaultValue = "") String q, JwtAuthenticationToken authentication) {
        if (q.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return executeAuditedRead(authentication, "IDENTITY_USERS_COUNT", REALM_ENTITY, () -> {
            Integer count = get("/admin/realms/{realm}/users/count?search={search}",
                    new ParameterizedTypeReference<Integer>() {}, realm, q);
            if (count == null || count < 0) throw unavailable();
            return count;
        });
    }

    @PutMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateUser(@PathVariable String id, @Valid @RequestBody UserDetails request, JwtAuthenticationToken authentication) {
        User user = requireUser(id);
        var changes = new HashMap<String, Object>();
        changes.put("firstName", request.firstName().trim());
        changes.put("lastName", request.lastName().trim());
        changes.put("email", request.email().trim());
        if (!request.email().trim().equalsIgnoreCase(user.email())) changes.put("emailVerified", false);
        executeAudited(authentication, "IDENTITY_USER_UPDATE", id, () -> {
            try {
                client.put().uri("/admin/realms/{realm}/users/{id}", realm, id)
                        .headers(headers -> headers.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON)
                        .body(changes).retrieve().toBodilessEntity();
            } catch (RestClientException exception) { throw unavailable(); }
        });
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public void create(@Valid @RequestBody NewUser request, JwtAuthenticationToken authentication) {
        if (request.username().trim().toLowerCase(Locale.ROOT).startsWith("service-account-")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String operationId = UUID.randomUUID().toString();
        executeAudited(authentication, "IDENTITY_USER_CREATE", operationId, () ->
                post("/admin/realms/{realm}/users", Map.of("username", request.username().trim(), "email", request.email().trim(),
                        "firstName", request.firstName().trim(), "lastName", request.lastName().trim(), "enabled", true,
                        "credentials", List.of(Map.of("type", "password", "value", request.password(), "temporary", false))), realm));
    }

    @GetMapping("/roles")
    public List<Role> roles(JwtAuthenticationToken authentication) {
        return executeAuditedRead(authentication, "IDENTITY_ROLES_LIST", REALM_ENTITY,
                () -> get("/admin/realms/{realm}/roles", new ParameterizedTypeReference<List<Role>>() {}, realm));
    }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public void createRole(@Valid @RequestBody RoleRequest request, JwtAuthenticationToken authentication) {
        if (!request.name().matches("[A-Za-z][A-Za-z0-9_-]{0,99}") || request.name().startsWith("default-roles-"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        executeAudited(authentication, "IDENTITY_ROLE_CREATE", request.name(), () -> post("/admin/realms/{realm}/roles", Map.of("name", request.name()), realm));
    }

    @PatchMapping("/users/{id}/enabled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setEnabled(@PathVariable String id, @Valid @RequestBody EnableRequest request, JwtAuthenticationToken authentication) {
        requireUser(id);
        if (!request.enabled() && authentication.getToken().getSubject().equals(id)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        executeAudited(authentication, request.enabled() ? "IDENTITY_USER_ENABLE" : "IDENTITY_USER_DISABLE", id, () -> {
            try { client.put().uri("/admin/realms/{realm}/users/{id}", realm, id).headers(headers -> headers.setBearerAuth(token()))
                    .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", request.enabled())).retrieve().toBodilessEntity(); }
            catch (RestClientException exception) { throw unavailable(); }
        });
    }

    @GetMapping("/users/{id}/roles")
    public List<Role> userRoles(@PathVariable String id, JwtAuthenticationToken authentication) {
        requireUser(id);
        return executeAuditedRead(authentication, "IDENTITY_USER_ROLES_READ", id,
                () -> get("/admin/realms/{realm}/users/{id}/role-mappings/realm",
                        new ParameterizedTypeReference<List<Role>>() {}, realm, id));
    }

    @PutMapping("/users/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable String id, @Valid @RequestBody PasswordRequest request, JwtAuthenticationToken authentication) {
        requireUser(id);
        executeAudited(authentication, "IDENTITY_USER_PASSWORD_RESET", id, () -> {
            try {
                client.put().uri("/admin/realms/{realm}/users/{id}/reset-password", realm, id)
                        .headers(headers -> headers.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON)
                        .body(Map.of("type", "password", "value", request.password(), "temporary", false))
                        .retrieve().toBodilessEntity();
                post("/admin/realms/{realm}/users/{id}/logout", Map.of(), realm, id);
            } catch (RestClientException exception) { throw unavailable(); }
        });
    }

    @PostMapping("/users/{id}/roles")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addRole(@PathVariable String id, @Valid @RequestBody RoleRequest request, JwtAuthenticationToken authentication) {
        requireUser(id); Role role = role(request.name());
        executeAudited(authentication, "IDENTITY_USER_ROLE_ADD", id, () -> post("/admin/realms/{realm}/users/{id}/role-mappings/realm", List.of(role), realm, id));
    }

    @DeleteMapping("/users/{id}/roles/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeRole(@PathVariable String id, @PathVariable String name, JwtAuthenticationToken authentication) {
        requireUser(id); Role role = role(name);
        executeAudited(authentication, "IDENTITY_USER_ROLE_REMOVE", id, () -> {
            try { client.method(org.springframework.http.HttpMethod.DELETE).uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", realm, id)
                    .headers(headers -> headers.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON).body(List.of(role)).retrieve().toBodilessEntity(); }
            catch (RestClientException exception) { throw unavailable(); }
        });
    }

    private void executeAudited(JwtAuthenticationToken authentication, String action, String entityId, Runnable externalOperation) {
        executeAuditedRead(authentication, action, entityId, () -> {
            externalOperation.run();
            return null;
        });
    }

    private <T> T executeAuditedRead(JwtAuthenticationToken authentication, String action, String entityId, Supplier<T> externalOperation) {
        String actor = authentication.getToken().getSubject();
        auditRecorder.recordIntent(actor, action, entityId);
        final T result;
        try {
            result = externalOperation.get();
        } catch (RuntimeException exception) {
            try {
                auditRecorder.recordOutcome(actor, action, entityId, false);
            } catch (RuntimeException auditException) {
                exception.addSuppressed(auditException);
                log.error("Unable to persist identity administration failure outcome for action {}", action, auditException);
            }
            throw exception;
        }
        try {
            auditRecorder.recordOutcome(actor, action, entityId, true);
        } catch (RuntimeException auditException) {
            // The committed intent remains as a reconciliation signal. Do not
            // report failure after a read or external side effect has completed.
            log.error("Identity administration action completed but its audit outcome is pending reconciliation for action {}", action, auditException);
        }
        return result;
    }

    private User requireUser(String id) {
        try { UUID.fromString(id); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.BAD_REQUEST); }
        User user = get("/admin/realms/{realm}/users/{id}", new ParameterizedTypeReference<User>() {}, realm, id);
        if (user == null || user.username() == null || user.username().startsWith("service-account-")) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        return user;
    }

    private Role role(String name) {
        if (name == null || name.isBlank() || name.length() > 100 || name.startsWith("default-roles-")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Role role = get("/admin/realms/{realm}/roles/{name}", new ParameterizedTypeReference<Role>() {}, realm, name);
        if (role == null || role.id() == null || role.name() == null) throw unavailable();
        return role;
    }

    private String token() {
        if (secret.isBlank()) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity administration is not configured");
        var form = new LinkedMultiValueMap<String, String>(); form.add("grant_type", "client_credentials"); form.add("client_id", clientId); form.add("client_secret", secret);
        try {
            Map<?, ?> body = client.post().uri("/realms/{realm}/protocol/openid-connect/token", realm)
                    .contentType(MediaType.APPLICATION_FORM_URLENCODED).body(form).retrieve().body(Map.class);
            if (body == null || !(body.get("access_token") instanceof String value) || value.isBlank()) throw unavailable();
            return value;
        } catch (RestClientException exception) { throw unavailable(); }
    }

    private <T> T get(String path, ParameterizedTypeReference<T> type, Object... parameters) {
        try { return client.get().uri(path, parameters).headers(headers -> headers.setBearerAuth(token())).retrieve().body(type); }
        catch (RestClientException exception) { throw unavailable(); }
    }
    private void post(String path, Object body, Object... parameters) {
        try { client.post().uri(path, parameters).headers(headers -> headers.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON).body(body).retrieve().toBodilessEntity(); }
        catch (RestClientException exception) { throw unavailable(); }
    }
    private ResponseStatusException unavailable() { return new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "Identity administration unavailable"); }
    public record User(String id, String username, String email, String firstName, String lastName, boolean enabled) {}
    public record Role(String id, String name) {}
    public record RoleRequest(@NotBlank @Size(max = 100) String name) {}
    public record EnableRequest(@NotNull Boolean enabled) {}
    public record UserDetails(@NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName,
                              @NotBlank @Email @Size(max = 320) String email) {}
    public record PasswordRequest(@NotBlank @Size(min = 12, max = 128) String password) {}
    public record NewUser(@NotBlank @Size(max = 100) String username, @NotBlank @Email @Size(max = 320) String email,
                          @NotBlank @Size(max = 100) String firstName, @NotBlank @Size(max = 100) String lastName,
                          @NotBlank @Size(min = 12, max = 128) String password) {}
}

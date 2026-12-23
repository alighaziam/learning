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

@RestController
@RequestMapping("/api/v1/admin/identity")
@PreAuthorize("hasRole('ADMIN')")
public class IdentityAdminController {
    private final RestClient client;
    private final String realm;
    private final String clientId;
    private final String secret;

    public IdentityAdminController(@Value("${prouzal.identity.admin-url:http://localhost:8081}") String url,
                                   @Value("${prouzal.identity.realm:prouzal}") String realm,
                                   @Value("${prouzal.identity.client-id:prouzal-admin-service}") String clientId,
                                   @Value("${prouzal.identity.client-secret:}") String secret) {
        var factory = new SimpleClientHttpRequestFactory();
        factory.setConnectTimeout(5000); factory.setReadTimeout(10000);
        this.client = RestClient.builder().baseUrl(url).requestFactory(factory).build();
        this.realm = realm; this.clientId = clientId; this.secret = secret;
    }

    @GetMapping("/users")
    public List<User> users(@RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size,
                            @RequestParam(defaultValue = "") String q) {
        if (page < 0 || size < 1 || size > 100 || page > 100000 || q.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        return get("/admin/realms/{realm}/users?first={first}&max={max}&search={search}",
                new ParameterizedTypeReference<List<User>>() {}, realm, page * size, size, q);
    }

    @GetMapping("/users/count")
    public Integer userCount(@RequestParam(defaultValue = "") String q) {
        if (q.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        Integer count = get("/admin/realms/{realm}/users/count?search={search}", new ParameterizedTypeReference<Integer>() {}, realm, q);
        if (count == null || count < 0) throw unavailable();
        return count;
    }

    @PutMapping("/users/{id}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void updateUser(@PathVariable String id, @Valid @RequestBody UserDetails request) {
        User user = requireUser(id);
        var changes = new HashMap<String, Object>();
        changes.put("firstName", request.firstName().trim());
        changes.put("lastName", request.lastName().trim());
        changes.put("email", request.email().trim());
        if (!request.email().trim().equalsIgnoreCase(user.email())) changes.put("emailVerified", false);
        try {
            client.put().uri("/admin/realms/{realm}/users/{id}", realm, id)
                    .headers(headers -> headers.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON)
                    .body(changes)
                    .retrieve().toBodilessEntity();
        } catch (RestClientException exception) { throw unavailable(); }
    }

    @PostMapping("/users")
    @ResponseStatus(HttpStatus.CREATED)
    public void create(@Valid @RequestBody NewUser request) {
        if (request.username().trim().toLowerCase(Locale.ROOT).startsWith("service-account-")) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        post("/admin/realms/{realm}/users", Map.of("username", request.username().trim(), "email", request.email().trim(),
                "firstName", request.firstName().trim(), "lastName", request.lastName().trim(), "enabled", true,
                "credentials", List.of(Map.of("type", "password", "value", request.password(), "temporary", false))), realm);
    }

    @GetMapping("/roles")
    public List<Role> roles() { return get("/admin/realms/{realm}/roles", new ParameterizedTypeReference<List<Role>>() {}, realm); }

    @PostMapping("/roles")
    @ResponseStatus(HttpStatus.CREATED)
    public void createRole(@Valid @RequestBody RoleRequest request) {
        if (!request.name().matches("[A-Za-z][A-Za-z0-9_-]{0,99}") || request.name().startsWith("default-roles-"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        post("/admin/realms/{realm}/roles", Map.of("name", request.name()), realm);
    }

    @PatchMapping("/users/{id}/enabled")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void setEnabled(@PathVariable String id, @Valid @RequestBody EnableRequest request, JwtAuthenticationToken authentication) {
        requireUser(id);
        if (!request.enabled() && authentication.getToken().getSubject().equals(id)) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        try { client.put().uri("/admin/realms/{realm}/users/{id}", realm, id).headers(headers -> headers.setBearerAuth(token()))
                .contentType(MediaType.APPLICATION_JSON).body(Map.of("enabled", request.enabled())).retrieve().toBodilessEntity(); }
        catch (RestClientException exception) { throw unavailable(); }
    }

    @GetMapping("/users/{id}/roles")
    public List<Role> userRoles(@PathVariable String id) {
        requireUser(id); return get("/admin/realms/{realm}/users/{id}/role-mappings/realm", new ParameterizedTypeReference<List<Role>>() {}, realm, id);
    }

    @PutMapping("/users/{id}/password")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void resetPassword(@PathVariable String id, @Valid @RequestBody PasswordRequest request) {
        requireUser(id);
        try {
            client.put().uri("/admin/realms/{realm}/users/{id}/reset-password", realm, id)
                    .headers(headers -> headers.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON)
                    .body(Map.of("type", "password", "value", request.password(), "temporary", false))
                    .retrieve().toBodilessEntity();
            post("/admin/realms/{realm}/users/{id}/logout", Map.of(), realm, id);
        } catch (RestClientException exception) { throw unavailable(); }
    }

    @PostMapping("/users/{id}/roles")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void addRole(@PathVariable String id, @Valid @RequestBody RoleRequest request) {
        requireUser(id); Role role = role(request.name()); post("/admin/realms/{realm}/users/{id}/role-mappings/realm", List.of(role), realm, id);
    }

    @DeleteMapping("/users/{id}/roles/{name}")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void removeRole(@PathVariable String id, @PathVariable String name) {
        requireUser(id); Role role = role(name);
        try { client.method(org.springframework.http.HttpMethod.DELETE).uri("/admin/realms/{realm}/users/{id}/role-mappings/realm", realm, id)
                .headers(headers -> headers.setBearerAuth(token())).contentType(MediaType.APPLICATION_JSON).body(List.of(role)).retrieve().toBodilessEntity(); }
        catch (RestClientException exception) { throw unavailable(); }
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

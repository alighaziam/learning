package io.prouzal.identity.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jwt.Jwt;

import java.time.Instant;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

class RealmRoleMappingTest {

    private final ResourceServerSecurityConfiguration configuration =
            new ResourceServerSecurityConfiguration();

    @Test
    void mapsKeycloakRealmRolesToSpringRoleAuthoritiesAndPreservesScopes() {
        Jwt jwt = token(Map.of(
                "scope", "openid profile",
                "realm_access", Map.of("roles", List.of("ADMIN", "COURSES_READ", "COURSES_WRITE"))
        ));

        var authentication = configuration.jwtAuthenticationConverter().convert(jwt);

        assertThat(authorities(authentication.getAuthorities()))
                .contains("SCOPE_openid", "SCOPE_profile", "ROLE_ADMIN", "ROLE_COURSES_READ",
                        "ROLE_COURSES_WRITE", "FACTOR_BEARER")
                .doesNotContain("ROLE_ROLE_ADMIN");
    }

    @Test
    void ignoresMalformedRealmRoleEntriesWithoutLosingValidRoles() {
        Jwt jwt = token(Map.of(
                "realm_access", Map.of("roles", List.of("ADMIN", 42, true, "COURSES_READ"))
        ));

        var authentication = configuration.jwtAuthenticationConverter().convert(jwt);

        assertThat(authorities(authentication.getAuthorities()))
                .containsExactlyInAnyOrder("ROLE_ADMIN", "ROLE_COURSES_READ", "FACTOR_BEARER");
    }

    @Test
    void keepsAuthenticationWithoutRealmRolesWhenClaimIsMissing() {
        Jwt jwt = token(Map.of("scope", "openid"));

        var authentication = configuration.jwtAuthenticationConverter().convert(jwt);

        assertThat(authorities(authentication.getAuthorities()))
                .containsExactlyInAnyOrder("SCOPE_openid", "FACTOR_BEARER");
    }

    private Jwt token(Map<String, Object> claims) {
        Instant now = Instant.now();
        return Jwt.withTokenValue("test-token")
                .header("alg", "none")
                .issuedAt(now.minusSeconds(1))
                .expiresAt(now.plusSeconds(60))
                .claims(values -> values.putAll(claims))
                .build();
    }

    private List<String> authorities(Iterable<GrantedAuthority> authorities) {
        var values = new java.util.ArrayList<String>();
        authorities.forEach(authority -> values.add(authority.getAuthority()));
        return values;
    }
}

package io.prouzal.identity.infrastructure.security;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.cors.CorsConfiguration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class CorsConfigurationSourceTest {

    private final ResourceServerSecurityConfiguration configuration =
            new ResourceServerSecurityConfiguration();

    @Test
    void configuresOnlyExplicitOrigins() {
        var source = configuration.corsConfigurationSource("https://school.example, https://admin.school.example");
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.setRequestURI("/api/v1/courses");

        CorsConfiguration cors = source.getCorsConfiguration(request);

        assertThat(cors).isNotNull();
        assertThat(cors.getAllowedOrigins())
                .containsExactly("https://school.example", "https://admin.school.example");
        assertThat(cors.getAllowedHeaders()).containsExactly("Authorization", "Content-Type", "X-Request-ID");
    }

    @Test
    void rejectsWildcardOrigin() {
        assertThatThrownBy(() -> configuration.corsConfigurationSource("*"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("wildcard is not permitted");
    }

    @Test
    void rejectsEmptyOriginList() {
        assertThatThrownBy(() -> configuration.corsConfigurationSource(" , "))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("one or more exact allowed origins");
    }
}

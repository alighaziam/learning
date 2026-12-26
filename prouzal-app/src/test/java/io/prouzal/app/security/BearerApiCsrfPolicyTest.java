package io.prouzal.app.security;

import io.prouzal.identity.infrastructure.security.ResourceServerSecurityConfiguration;
import io.prouzal.users.application.UserProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;
import org.springframework.test.context.web.WebAppConfiguration;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.context.WebApplicationContext;
import org.springframework.web.servlet.config.annotation.EnableWebMvc;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.springframework.security.test.web.servlet.setup.SecurityMockMvcConfigurers.springSecurity;

@SpringJUnitConfig(BearerApiCsrfPolicyTest.TestConfig.class)
@WebAppConfiguration
@ActiveProfiles("security-test")
class BearerApiCsrfPolicyTest {
    @Autowired MockMvc mvc;
    @Autowired UserProfileService profiles;

    @Test
    void allowsAnonymousReadsOnlyForPublishedCourseCatalog() throws Exception {
        mvc.perform(org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get("/api/v1/catalog/courses"))
                .andExpect(status().isOk());
        verifyNoInteractions(profiles);
    }

    @Test
    void acceptsBearerAuthenticatedApiMutationWithoutCookieCsrfToken() throws Exception {
        when(profiles.canAccess("learner-1")).thenReturn(true);

        mvc.perform(post("/api/security-probe")
                        .with(jwt().jwt(token -> token.subject("learner-1")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    @Test
    void keepsCsrfProtectionEnabledForNonApiPostRequests() throws Exception {
        mvc.perform(post("/non-api/security-probe")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void rejectsInactiveLocalAccountsEvenWithAValidJwt() throws Exception {
        when(profiles.canAccess("suspended-user")).thenReturn(false);

        mvc.perform(post("/api/security-probe")
                        .with(jwt().jwt(token -> token.subject("suspended-user")))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());
    }

    @Configuration(proxyBeanMethods = false)
    @EnableWebMvc
    @EnableWebSecurity
    @Import({ResourceServerSecurityConfiguration.class, ProbeController.class, MockBeans.class})
    static class TestConfig {
        @Bean
        MockMvc mockMvc(WebApplicationContext context) {
            return MockMvcBuilders.webAppContextSetup(context).apply(springSecurity()).build();
        }
    }

    @RestController
    static class ProbeController {
        @GetMapping("/api/v1/catalog/courses")
        String publicCatalog() { return "catalog"; }

        @PostMapping("/api/security-probe")
        String mutate() { return "ok"; }
    }

    @Configuration(proxyBeanMethods = false)
    static class MockBeans {
        @Bean UserProfileService userProfileService() { return mock(UserProfileService.class); }
        @Bean JwtDecoder jwtDecoder() { return mock(JwtDecoder.class); }
    }
}

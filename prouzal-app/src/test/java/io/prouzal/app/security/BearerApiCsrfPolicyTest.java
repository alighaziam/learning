package io.prouzal.app.security;

import io.prouzal.identity.infrastructure.security.ResourceServerSecurityConfiguration;
import io.prouzal.users.application.UserProfileService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RestController;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = BearerApiCsrfPolicyTest.ProbeController.class)
@Import({ResourceServerSecurityConfiguration.class, BearerApiCsrfPolicyTest.MockBeans.class})
@ActiveProfiles("security-test")
class BearerApiCsrfPolicyTest {
    @Autowired MockMvc mvc;
    @Autowired UserProfileService profiles;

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
                        .with(jwt().jwt(token -> token.subject("learner-1")))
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

    @RestController
    static class ProbeController {
        @PostMapping("/api/security-probe")
        String mutate() { return "ok"; }
    }

    @TestConfiguration(proxyBeanMethods = false)
    @EnableWebSecurity
    static class MockBeans {
        @Bean UserProfileService userProfileService() { return mock(UserProfileService.class); }
        @Bean JwtDecoder jwtDecoder() { return mock(JwtDecoder.class); }
    }
}

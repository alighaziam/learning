package io.prouzal.app.assessment;

import io.prouzal.assessment.application.port.CurrentLearner;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;

@Component
public class SecurityAssessmentLearner implements CurrentLearner {
    @Override
    public String subject() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken jwt) {
            return jwt.getToken().getSubject();
        }
        throw new org.springframework.security.access.AccessDeniedException("JWT authentication is required");
    }
}

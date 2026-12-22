package io.prouzal.users.application.port;

public record AuthenticatedIdentity(String subject, String email, String displayName) {
}

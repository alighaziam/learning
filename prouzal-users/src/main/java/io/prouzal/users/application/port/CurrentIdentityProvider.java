package io.prouzal.users.application.port;

public interface CurrentIdentityProvider {
    AuthenticatedIdentity currentIdentity();
}

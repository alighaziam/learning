package io.prouzal.users.api;

import io.prouzal.users.api.dto.UpdateMyProfileRequest;
import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.UserProfileService;
import io.prouzal.users.application.port.AuthenticatedIdentity;
import io.prouzal.users.application.port.CurrentIdentityProvider;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class UserProfileControllerTest {

    private final UserProfileService profiles = mock(UserProfileService.class);
    private final CurrentIdentityProvider identities = mock(CurrentIdentityProvider.class);
    private final UserProfileController controller = new UserProfileController(profiles, identities);
    private final AuthenticatedIdentity identity =
            new AuthenticatedIdentity("subject-42", "learner@example.test", "Learner");

    @Test
    void resolvesCurrentProfileOnlyFromAuthenticatedIdentity() {
        var expected = new UserProfileResponse("user-1", "subject-42",
                "learner@example.test", "Learner", "ACTIVE",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-02T00:00:00Z"));
        when(identities.currentIdentity()).thenReturn(identity);
        when(profiles.getOrProvision("subject-42", "learner@example.test", "Learner"))
                .thenReturn(expected);

        var result = controller.currentUser();

        assertThat(result).isSameAs(expected);
        verify(identities).currentIdentity();
        verify(profiles).getOrProvision("subject-42", "learner@example.test", "Learner");
        verifyNoMoreInteractions(identities, profiles);
    }

    @Test
    void updatesDisplayNameForAuthenticatedSubjectOnly() {
        var request = new UpdateMyProfileRequest("Updated Learner");
        var expected = new UserProfileResponse("user-1", "subject-42",
                "learner@example.test", "Updated Learner", "ACTIVE",
                Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-03T00:00:00Z"));
        when(identities.currentIdentity()).thenReturn(identity);
        when(profiles.updateDisplayName("subject-42", "Updated Learner")).thenReturn(expected);

        var result = controller.updateMyProfile(request);

        assertThat(result).isSameAs(expected);
        verify(identities).currentIdentity();
        verify(profiles).updateDisplayName("subject-42", "Updated Learner");
        verifyNoMoreInteractions(identities, profiles);
    }
}

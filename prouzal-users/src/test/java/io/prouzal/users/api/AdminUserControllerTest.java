package io.prouzal.users.api;

import io.prouzal.users.api.dto.UpdateUserStatusRequest;
import io.prouzal.users.api.dto.UserPageResponse;
import io.prouzal.users.api.dto.UserProfileResponse;
import io.prouzal.users.application.AdminUserService;
import io.prouzal.users.domain.model.UserStatus;
import org.junit.jupiter.api.Test;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminUserControllerTest {

    private final AdminUserService service = mock(AdminUserService.class);
    private final AdminUserController controller = new AdminUserController(service);

    @Test
    void searchesUsersWithEveryFilterAndPaginationParameter() {
        var expected = new UserPageResponse(List.of(), 2, 15, 31, 3);
        when(service.search("  learner  ", UserStatus.ACTIVE, 2, 15)).thenReturn(expected);

        var result = controller.search("  learner  ", UserStatus.ACTIVE, 2, 15);

        assertThat(result).isSameAs(expected);
        verify(service).search("  learner  ", UserStatus.ACTIVE, 2, 15);
        verifyNoMoreInteractions(service);
    }

    @Test
    void retrievesRequestedUserById() {
        var expected = profile("user-17", "ACTIVE");
        when(service.get("user-17")).thenReturn(expected);

        var result = controller.get("user-17");

        assertThat(result).isSameAs(expected);
        verify(service).get("user-17");
        verifyNoMoreInteractions(service);
    }

    @Test
    void changesStatusAndUsesAuthenticatedAdministratorAsActor() {
        var request = new UpdateUserStatusRequest(UserStatus.SUSPENDED);
        var authentication = new UsernamePasswordAuthenticationToken("admin-subject", "n/a");
        var expected = profile("user-17", "SUSPENDED");
        when(service.changeStatus("user-17", UserStatus.SUSPENDED, "admin-subject")).thenReturn(expected);

        var result = controller.changeStatus("user-17", request, authentication);

        assertThat(result).isSameAs(expected);
        verify(service).changeStatus("user-17", UserStatus.SUSPENDED, "admin-subject");
        verifyNoMoreInteractions(service);
    }

    @Test
    void boundsUserSearchTextAtTheControllerBoundary() throws Exception {
        var parameter = AdminUserController.class
                .getMethod("search", String.class, UserStatus.class, int.class, int.class)
                .getParameters()[0];
        assertThat(parameter.getAnnotation(Size.class).max()).isEqualTo(100);
    }

    @Test
    void requiresAdminRoleAndBeanValidationAtControllerBoundary() {
        assertThat(AdminUserController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");
        assertThat(AdminUserController.class.isAnnotationPresent(Validated.class)).isTrue();
    }

    private UserProfileResponse profile(String id, String status) {
        return new UserProfileResponse(id, "external-" + id, id + "@example.test", "User",
                status, Instant.parse("2026-01-01T00:00:00Z"), Instant.parse("2026-01-02T00:00:00Z"));
    }
}

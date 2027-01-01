package io.prouzal.catalog.api;

import io.prouzal.catalog.api.dto.ChangeCourseStatusRequest;
import io.prouzal.catalog.api.dto.CoursePageResponse;
import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.api.dto.CreateCourseRequest;
import io.prouzal.catalog.api.dto.UpdateCourseRequest;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.catalog.domain.model.CourseStatus;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import org.junit.jupiter.api.Test;
import org.springframework.data.domain.Sort;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.validation.annotation.Validated;\nimport org.springframework.security.core.Authentication;

import java.time.Instant;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

class AdminCourseCatalogControllerTest {

    private final CourseCatalogService service = mock(CourseCatalogService.class);
    private final AdminCourseCatalogController controller = new AdminCourseCatalogController(service);\n    private final Authentication authentication = org.mockito.Mockito.mock(Authentication.class);

    @Test
    void searchesCatalogWithFiltersPaginationAndSort() {
        var expected = new CoursePageResponse(List.of(), 2, 15, 31, 3);
        when(service.search("java", CourseStatus.PUBLISHED, 2, 15,
                "updatedAt", Sort.Direction.ASC)).thenReturn(expected);

        var result = controller.search("java", CourseStatus.PUBLISHED, 2, 15,
                "updatedAt", Sort.Direction.ASC);

        assertThat(result).isSameAs(expected);
        verify(service).search("java", CourseStatus.PUBLISHED, 2, 15,
                "updatedAt", Sort.Direction.ASC);
        verifyNoMoreInteractions(service);
    }

    @Test
    void retrievesCourseByIdentifier() {
        var expected = course("course-1");
        when(service.get("course-1")).thenReturn(expected);

        assertThat(controller.get("course-1")).isSameAs(expected);

        verify(service).get("course-1");
        verifyNoMoreInteractions(service);
    }

    @Test
    void createsCourseUsingValidatedRequestFields() {
        var request = new CreateCourseRequest("Java", "java", "Java fundamentals");
        var expected = course("course-1");
        when(authentication.getName()).thenReturn("admin-subject");\n        when(service.create("Java", "java", "Java fundamentals", "admin-subject")).thenReturn(expected);

        assertThat(controller.create(request, authentication)).isSameAs(expected);

        verify(service).create("Java", "java", "Java fundamentals", "admin-subject");
        verifyNoMoreInteractions(service);
    }

    @Test
    void updatesCourseUsingIdentifierAndRequestFields() {
        var request = new UpdateCourseRequest("Advanced Java", "advanced-java", "Advanced topics");
        var expected = course("course-1");
        when(authentication.getName()).thenReturn("admin-subject");\n        when(service.update("course-1", "Advanced Java", "advanced-java", "Advanced topics", "admin-subject"))
                .thenReturn(expected);

        assertThat(controller.update("course-1", request, authentication)).isSameAs(expected);

        verify(service).update("course-1", "Advanced Java", "advanced-java", "Advanced topics", "admin-subject");
        verifyNoMoreInteractions(service);
    }

    @Test
    void changesCourseStatusUsingRequestedValue() {
        var request = new ChangeCourseStatusRequest(CourseStatus.PUBLISHED);
        var expected = course("course-1");
        when(authentication.getName()).thenReturn("admin-subject");\n        when(service.changeStatus("course-1", CourseStatus.PUBLISHED, "admin-subject")).thenReturn(expected);

        assertThat(controller.changeStatus("course-1", request, authentication)).isSameAs(expected);

        verify(service).changeStatus("course-1", CourseStatus.PUBLISHED, "admin-subject");
        verifyNoMoreInteractions(service);
    }

    @Test
    void archivesCourseByIdentifier() {
        when(authentication.getName()).thenReturn("admin-subject");\n        controller.archive("course-1", authentication);

        verify(service).archive("course-1", "admin-subject");
        verifyNoMoreInteractions(service);
    }

    @Test
    void enforcesAdminRoleAndPaginationBounds() throws NoSuchMethodException {
        assertThat(AdminCourseCatalogController.class.isAnnotationPresent(Validated.class)).isTrue();
        assertThat(AdminCourseCatalogController.class.getAnnotation(PreAuthorize.class).value())
                .isEqualTo("hasRole('ADMIN')");

        var method = AdminCourseCatalogController.class.getMethod("search", String.class,
                CourseStatus.class, int.class, int.class, String.class, Sort.Direction.class);
        var parameters = method.getParameters();
        assertThat(parameters[2].getAnnotation(Min.class).value()).isZero();
        assertThat(parameters[3].getAnnotation(Min.class).value()).isEqualTo(1);
        assertThat(parameters[3].getAnnotation(Max.class).value()).isEqualTo(100);
    }

    private CourseResponse course(String id) {
        var now = Instant.parse("2026-01-02T00:00:00Z");
        return new CourseResponse(id, "Java", "java", "Java fundamentals",
                CourseStatus.DRAFT, now, now, 0);
    }
}

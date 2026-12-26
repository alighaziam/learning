package io.prouzal.catalog.api;

import io.prouzal.catalog.api.dto.CoursePageResponse;
import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.validation.annotation.Validated;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@Validated
@RequestMapping("/api/v1/catalog/courses")
public class PublishedCourseCatalogController {

    private final CourseCatalogService courses;

    public PublishedCourseCatalogController(CourseCatalogService courses) {
        this.courses = courses;
    }

    @GetMapping
    public CoursePageResponse search(
            @RequestParam(required = false) @Size(max = 100) String q,
            @RequestParam(defaultValue = "0") @Min(0) int page,
            @RequestParam(defaultValue = "20") @Min(1) @Max(100) int size) {
        return courses.searchPublished(q, page, size);
    }

    @GetMapping("/{id}")
    public CourseResponse get(@PathVariable String id) {
        return courses.getPublished(id);
    }
}

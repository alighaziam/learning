package io.prouzal.app.academic;

import io.prouzal.catalog.api.dto.CourseResponse;
import io.prouzal.catalog.application.CourseCatalogService;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/teacher/online-class-options")
@PreAuthorize("hasRole('TEACHER')")
public class TeacherOnlineClassOptionsController {
    private static final int MAX_PAGE_SIZE = 100;
    private final JdbcTemplate jdbc;
    private final CourseCatalogService catalog;

    public TeacherOnlineClassOptionsController(JdbcTemplate jdbc, CourseCatalogService catalog) {
        this.jdbc = jdbc;
        this.catalog = catalog;
    }

    @GetMapping
    public Page<ClassOption> getOptions(JwtAuthenticationToken authentication,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "100") int size,
            @RequestParam(required = false) String q) {
        String subject = authentication == null ? null : authentication.getToken().getSubject();
        if (subject == null || subject.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        if (page < 0 || page > 1_000_000 || size < 1 || size > MAX_PAGE_SIZE)
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Invalid page or size");
        String term = q == null ? "" : q.trim();
        if (term.length() > 100) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Search term must not exceed 100 characters");
        String filter = term.isEmpty() ? "" : " AND LOWER(c.TITLE) LIKE ? ESCAPE '\\\\'";
        List<Object> args = new ArrayList<>();
        args.add(subject);
        if (!term.isEmpty()) args.add("%" + escapeLike(term.toLowerCase(Locale.ROOT)) + "%");
        String from = " FROM SCHOOL_CLASSROOMS c JOIN SCHOOL_CLASSROOM_MEMBERS m ON m.CLASSROOM_ID=c.ID "
                + "WHERE m.USER_SUBJECT=? AND m.MEMBER_ROLE='TEACHER'" + filter;
        Integer total = jdbc.queryForObject("SELECT COUNT(*)" + from, Integer.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add((long) page * size);
        pageArgs.add(size);
        List<ClassBase> classes = jdbc.query("SELECT c.ID,c.TITLE" + from + " ORDER BY c.TITLE,c.ID OFFSET ? ROWS FETCH NEXT ? ROWS ONLY",
                (r,n) -> new ClassBase(r.getString(1), r.getString(2)), pageArgs.toArray());
        if (classes.isEmpty()) return page(List.of(), page, size, total == null ? 0 : total);

        String placeholders = String.join(",", java.util.Collections.nCopies(classes.size(), "?"));
        List<Object> classIds = classes.stream().map(ClassBase::id).map(x -> (Object) x).toList();
        List<ClassCourseRef> refs = jdbc.query("SELECT CLASSROOM_ID,COURSE_ID FROM SCHOOL_CLASSROOM_COURSES "
                        + "WHERE CLASSROOM_ID IN (" + placeholders + ") ORDER BY CLASSROOM_ID,CREATED_AT",
                (r,n) -> new ClassCourseRef(r.getString(1), r.getString(2)), classIds.toArray());
        List<String> courseIds = refs.stream().map(ClassCourseRef::courseId).distinct().toList();
        Map<String,String> titles = new LinkedHashMap<>();
        if (!courseIds.isEmpty()) {
            for (CourseResponse course : catalog.findSummariesByIds(courseIds, null)) titles.put(course.id(), course.title());
        }
        Map<String,List<CourseOption>> byClass = new LinkedHashMap<>();
        for (ClassCourseRef ref : refs) {
            String title = titles.get(ref.courseId());
            if (title != null) byClass.computeIfAbsent(ref.classId(), ignored -> new ArrayList<>())
                    .add(new CourseOption(ref.courseId(), title));
        }
        List<ClassOption> result = classes.stream()
                .map(item -> new ClassOption(item.id(), item.title(), byClass.getOrDefault(item.id(), List.of())))
                .toList();
        return page(result, page, size, total == null ? 0 : total);
    }

    private String escapeLike(String value) {
        return value.replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
    }
    private <T> Page<T> page(List<T> content, int page, int size, long total) {
        long pages = total == 0 ? 0 : (total + size - 1) / size;
        return new Page<>(content, page, size, total, pages, page == 0, page + 1 >= pages);
    }
    private record ClassBase(String id, String title) {}
    private record ClassCourseRef(String classId, String courseId) {}
    public record CourseOption(String courseId, String title) {}
    public record ClassOption(String classId, String title, List<CourseOption> courses) {}
    public record Page<T>(List<T> content, int page, int size, long totalElements, long totalPages, boolean first, boolean last) {}
}

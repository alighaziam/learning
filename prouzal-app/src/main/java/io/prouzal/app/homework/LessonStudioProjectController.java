package io.prouzal.app.homework;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/me/lesson-studio/projects")
@PreAuthorize("hasAnyRole('TEACHER','LEARNER')")
public class LessonStudioProjectController {
    private final JdbcTemplate jdbc;
    public LessonStudioProjectController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public List<Project> list(JwtAuthenticationToken authentication) {
        return jdbc.query("SELECT ID,TITLE FROM SCHOOL_STUDIO_PROJECTS WHERE USER_SUBJECT=? ORDER BY UPDATED_AT DESC FETCH FIRST 100 ROWS ONLY",
                (row, index) -> new Project(row.getString(1), row.getString(2)), subject(authentication));
    }

    @PutMapping("/{id}")
    @Transactional
    public void save(@PathVariable String id, @Valid @RequestBody SceneData request, JwtAuthenticationToken authentication) {
        validateId(id);
        String user = subject(authentication);
        Integer existing = jdbc.queryForObject("SELECT COUNT(*) FROM SCHOOL_STUDIO_PROJECTS WHERE ID=? AND USER_SUBJECT<>?", Integer.class, id, user);
        if (existing != null && existing > 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        jdbc.update("DELETE FROM SCHOOL_STUDIO_PROJECTS WHERE ID=? AND USER_SUBJECT=?", id, user);
        int inserted = jdbc.update("INSERT INTO SCHOOL_STUDIO_PROJECTS (ID,USER_SUBJECT,TITLE,SCENARIO,QUESTION_TEXT,CORRECT_ANSWER,WRONG_ANSWER,SCENE_SECONDS,SCENES_JSON,EXTRA_QUIZ_JSON,UPDATED_AT) SELECT ?,USER_SUBJECT,TITLE,SCENARIO,QUESTION_TEXT,CORRECT_ANSWER,WRONG_ANSWER,SCENE_SECONDS,?,EXTRA_QUIZ_JSON,SYSTIMESTAMP FROM SCHOOL_LESSON_STUDIO_DRAFTS WHERE USER_SUBJECT=?", id, request.scenes(), user);
        if (inserted == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        jdbc.update("INSERT INTO SCHOOL_STUDIO_PROJECT_MEDIA (PROJECT_ID,MEDIA_KIND,FILE_NAME,CONTENT_TYPE,FILE_CONTENT) SELECT ?,MEDIA_KIND,FILE_NAME,CONTENT_TYPE,FILE_CONTENT FROM SCHOOL_STUDIO_DRAFT_MEDIA WHERE USER_SUBJECT=?", id, user);
    }

    @PostMapping("/{id}/open")
    @Transactional
    public SceneData open(@PathVariable String id, JwtAuthenticationToken authentication) {
        validateId(id);
        String user = subject(authentication);
        List<String> scenes = jdbc.query("SELECT SCENES_JSON FROM SCHOOL_STUDIO_PROJECTS WHERE ID=? AND USER_SUBJECT=? FOR UPDATE", (row, index) -> row.getString(1), id, user);
        if (scenes.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        jdbc.update("DELETE FROM SCHOOL_LESSON_STUDIO_DRAFTS WHERE USER_SUBJECT=?", user);
        jdbc.update("INSERT INTO SCHOOL_LESSON_STUDIO_DRAFTS (USER_SUBJECT,TITLE,SCENARIO,QUESTION_TEXT,CORRECT_ANSWER,WRONG_ANSWER,SCENE_SECONDS,SCENES_JSON,EXTRA_QUIZ_JSON,UPDATED_AT) SELECT USER_SUBJECT,TITLE,SCENARIO,QUESTION_TEXT,CORRECT_ANSWER,WRONG_ANSWER,SCENE_SECONDS,SCENES_JSON,EXTRA_QUIZ_JSON,SYSTIMESTAMP FROM SCHOOL_STUDIO_PROJECTS WHERE ID=? AND USER_SUBJECT=?", id, user);
        jdbc.update("DELETE FROM SCHOOL_STUDIO_DRAFT_MEDIA WHERE USER_SUBJECT=?", user);
        jdbc.update("INSERT INTO SCHOOL_STUDIO_DRAFT_MEDIA (USER_SUBJECT,MEDIA_KIND,FILE_NAME,CONTENT_TYPE,FILE_CONTENT,UPDATED_AT) SELECT ?,MEDIA_KIND,FILE_NAME,CONTENT_TYPE,FILE_CONTENT,SYSTIMESTAMP FROM SCHOOL_STUDIO_PROJECT_MEDIA WHERE PROJECT_ID=?", user, id);
        return new SceneData(scenes.getFirst());
    }

    @DeleteMapping("/{id}")
    @Transactional
    public void delete(@PathVariable String id, JwtAuthenticationToken authentication) {
        validateId(id);
        if (jdbc.update("DELETE FROM SCHOOL_STUDIO_PROJECTS WHERE ID=? AND USER_SUBJECT=?", id, subject(authentication)) == 0) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }

    private void validateId(String id) { try { UUID.fromString(id); } catch (IllegalArgumentException exception) { throw new ResponseStatusException(HttpStatus.NOT_FOUND); } }
    private String subject(JwtAuthenticationToken authentication) {
        String user = authentication == null ? null : authentication.getToken().getSubject();
        if (user == null || user.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return user;
    }
    public record Project(String id, String title) {}
    public record SceneData(@NotNull @Size(max=150000) String scenes) {}
}

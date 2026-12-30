package io.prouzal.app.homework;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/me/lesson-studio/draft")
@PreAuthorize("hasAnyRole('TEACHER','LEARNER')")
public class LessonStudioDraftController {
    private final JdbcTemplate jdbc;

    public LessonStudioDraftController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @GetMapping
    public Draft read(JwtAuthenticationToken authentication) {
        return jdbc.query("SELECT TITLE,SCENARIO,QUESTION_TEXT,CORRECT_ANSWER,WRONG_ANSWER,SCENE_SECONDS,SCENES_JSON,EXTRA_QUIZ_JSON FROM SCHOOL_LESSON_STUDIO_DRAFTS WHERE USER_SUBJECT=?",
                (row, number) -> new Draft(row.getString(1), row.getString(2), row.getString(3), row.getString(4), row.getString(5), row.getInt(6), row.getString(7), row.getString(8)), subject(authentication))
                .stream().findFirst().orElseThrow(() -> new ResponseStatusException(HttpStatus.NOT_FOUND));
    }

    @PutMapping
    @Transactional
    public Draft save(@Valid @RequestBody Draft request, JwtAuthenticationToken authentication) {
        jdbc.update("MERGE INTO SCHOOL_LESSON_STUDIO_DRAFTS target USING (SELECT ? USER_SUBJECT FROM DUAL) source ON (target.USER_SUBJECT=source.USER_SUBJECT) WHEN MATCHED THEN UPDATE SET target.TITLE=?,target.SCENARIO=?,target.QUESTION_TEXT=?,target.CORRECT_ANSWER=?,target.WRONG_ANSWER=?,target.SCENE_SECONDS=?,target.SCENES_JSON=?,target.EXTRA_QUIZ_JSON=?,target.UPDATED_AT=SYSTIMESTAMP WHEN NOT MATCHED THEN INSERT (USER_SUBJECT,TITLE,SCENARIO,QUESTION_TEXT,CORRECT_ANSWER,WRONG_ANSWER,SCENE_SECONDS,SCENES_JSON,EXTRA_QUIZ_JSON,UPDATED_AT) VALUES (source.USER_SUBJECT,?,?,?,?,?,?,?,?,SYSTIMESTAMP)",
                subject(authentication), request.title(), request.scenario(), request.question(), request.correct(), request.wrong(), request.sceneSeconds(), request.scenes(), request.extraQuiz(),
                request.title(), request.scenario(), request.question(), request.correct(), request.wrong(), request.sceneSeconds(), request.scenes(), request.extraQuiz());
        return request;
    }

    @DeleteMapping
    @Transactional
    public void delete(JwtAuthenticationToken authentication) {
        String user=subject(authentication);
        jdbc.update("DELETE FROM SCHOOL_STUDIO_DRAFT_MEDIA WHERE USER_SUBJECT=?",user);
        jdbc.update("DELETE FROM SCHOOL_LESSON_STUDIO_DRAFTS WHERE USER_SUBJECT=?",user);
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    public record Draft(@Size(max=100) String title, @Size(max=3000) String scenario,
                        @Size(max=200) String question, @Size(max=120) String correct,
                        @Size(max=120) String wrong, @Min(3) @Max(20) int sceneSeconds, @Size(max=150000) String scenes, @Size(max=12000) String extraQuiz) {}
}

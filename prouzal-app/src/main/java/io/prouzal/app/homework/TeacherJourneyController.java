package io.prouzal.app.homework;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/me/teacher-journey")
@PreAuthorize("hasRole('LEARNER')")
public class TeacherJourneyController {
    private static final Map<String, String> ANSWERS = Map.of(
            "goal", "مشخص کردن هدف", "simple", "جمله کوتاه و روشن",
            "example", "شمردن چند سیب", "question", "او را تشویق به تلاش دوباره می‌کنم");
    private final JdbcTemplate jdbc;
    public TeacherJourneyController(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @GetMapping
    public Progress progress(JwtAuthenticationToken authentication) {
        return progressFor(subject(authentication));
    }

    @PostMapping("/skills/{skill}")
    @Transactional
    public Progress completeSkill(@PathVariable String skill, @Valid @RequestBody SkillAnswer request,
                                  JwtAuthenticationToken authentication) {
        String learner = subject(authentication);
        if (!ANSWERS.containsKey(skill) || !ANSWERS.get(skill).equals(request.answer())) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "Incorrect answer");
        }
        complete(learner, skill);
        return progressFor(learner);
    }

    private void complete(String learner, String step) {
        jdbc.update("MERGE INTO SCHOOL_TEACHER_JOURNEY_PROGRESS target USING (SELECT ? USER_SUBJECT, ? STEP_CODE FROM DUAL) source ON (target.USER_SUBJECT=source.USER_SUBJECT AND target.STEP_CODE=source.STEP_CODE) WHEN NOT MATCHED THEN INSERT (USER_SUBJECT,STEP_CODE,COMPLETED_AT) VALUES (source.USER_SUBJECT,source.STEP_CODE,SYSTIMESTAMP)", learner, step);
    }

    private Progress progressFor(String learner) {
        List<String> completed = jdbc.queryForList("SELECT STEP_CODE FROM SCHOOL_TEACHER_JOURNEY_PROGRESS WHERE USER_SUBJECT=?", String.class, learner);
        int points = (int) completed.stream().filter(ANSWERS::containsKey).count() * 10 + (completed.contains("lesson") ? 20 : 0);
        Integer missionPoints = jdbc.queryForObject("SELECT COALESCE(SUM(m.POINTS),0) FROM SCHOOL_CLASS_MISSIONS m JOIN SCHOOL_HOMEWORK_SUBMISSIONS s ON s.HOMEWORK_ID=m.HOMEWORK_ID JOIN SCHOOL_CLASSROOM_MEMBERS lm ON lm.CLASSROOM_ID=m.CLASSROOM_ID AND lm.USER_SUBJECT=s.LEARNER_SUBJECT AND lm.MEMBER_ROLE='LEARNER' WHERE s.LEARNER_SUBJECT=? AND s.REVIEWED_AT IS NOT NULL AND (m.TARGET_SUBJECT IS NULL OR m.TARGET_SUBJECT=s.LEARNER_SUBJECT) AND s.MAX_SCORE>0 AND s.SCORE*100>=m.MIN_PERCENT*s.MAX_SCORE", Integer.class, learner);
        points += missionPoints == null ? 0 : missionPoints;
        return new Progress(completed, points);
    }

    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }

    public record SkillAnswer(@NotBlank @Size(max=200) String answer) {}
    public record Progress(List<String> completed, int points) {}
}

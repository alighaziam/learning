package io.prouzal.app.homework;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/me/lesson-studio")
@PreAuthorize("hasAnyRole('TEACHER', 'LEARNER')")
public class LessonStudioPlanningController {
    private final ObjectMapper mapper;

    public LessonStudioPlanningController(ObjectMapper mapper) { this.mapper = mapper; }

    @PostMapping("/plan-scenes")
    public Plan plan(@Valid @RequestBody PlanRequest request) {
        Path output = null;
        Process process = null;
        try {
            Path python = Path.of(System.getProperty("lesson.voice.python", ".venv-lesson-voice/Scripts/python.exe")).toAbsolutePath();
            Path script = Path.of(System.getProperty("lesson.plan.script", "infra/lesson-voice/plan_scenes.py")).toAbsolutePath();
            if (!Files.isRegularFile(python) || !Files.isRegularFile(script)) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "موتور صحنه‌بندی نصب نشده است.");
            output = Files.createTempFile("prouzal-scenes-", ".json");
            ProcessBuilder builder = new ProcessBuilder(python.toString(), script.toString());
            builder.environment().put("PYTHONIOENCODING", "utf-8");
            builder.redirectOutput(output.toFile());
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            process = builder.start();
            try (var stdin = process.getOutputStream()) { stdin.write(mapper.writeValueAsBytes(request)); }
            if (!process.waitFor(15, TimeUnit.SECONDS) || process.exitValue() != 0) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "صحنه‌بندی متن ناموفق بود.");
            if (Files.size(output) > 30000) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "خروجی صحنه‌بندی معتبر نیست.");
            return mapper.readValue(Files.readString(output, StandardCharsets.UTF_8), Plan.class);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "صحنه‌بندی متن ممکن نشد.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "صحنه‌بندی متوقف شد.", exception);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (output != null) try { Files.deleteIfExists(output); } catch (IOException ignored) { }
        }
    }

    public record PlanRequest(@NotBlank @Size(max = 3000) String text) {}
    public record Scene(String text, int seconds) {}
    public record Plan(List<Scene> scenes) {}
}

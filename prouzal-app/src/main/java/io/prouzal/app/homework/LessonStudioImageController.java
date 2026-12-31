package io.prouzal.app.homework;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/me/lesson-studio")
@PreAuthorize("hasAnyRole('TEACHER', 'LEARNER')")
public class LessonStudioImageController {
    private final Semaphore capacity = new Semaphore(1);
    private final ObjectMapper mapper;

    public LessonStudioImageController(ObjectMapper mapper) { this.mapper = mapper; }

    @PostMapping(value = "/generate-image", produces = MediaType.IMAGE_PNG_VALUE)
    public ResponseEntity<byte[]> generate(@Valid @RequestBody ImageRequest request) {
        if (!capacity.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "موتور تصویرسازی مشغول است.");
        Path output = null;
        Process process = null;
        try {
            Path python = Path.of(System.getProperty("lesson.voice.python", ".venv-lesson-voice/Scripts/python.exe")).toAbsolutePath();
            Path script = Path.of(System.getProperty("lesson.image.script", "infra/lesson-voice/generate_image.py")).toAbsolutePath();
            if (!Files.isRegularFile(python) || !Files.isRegularFile(script)) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "موتور پایتون تصویرسازی آماده نیست.");
            output = Files.createTempFile("prouzal-image-", ".png");
            ProcessBuilder builder = new ProcessBuilder(python.toString(), script.toString());
            builder.environment().put("PROUZAL_IMAGE_FILE", output.toString());
            builder.environment().put("PYTHONIOENCODING", "utf-8");
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            process = builder.start();
            try (var stdin = process.getOutputStream()) { stdin.write(mapper.writeValueAsBytes(request)); }
            if (!process.waitFor(20, TimeUnit.MINUTES)) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "زمان ساخت تصویر به پایان رسید.");
            if (process.exitValue() != 0 || Files.size(output) == 0 || Files.size(output) > 10 * 1024 * 1024) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ساخت تصویر ناموفق بود؛ مدل و حافظه دستگاه را بررسی کنید.");
            return ResponseEntity.ok().contentType(MediaType.IMAGE_PNG).body(Files.readAllBytes(output));
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ساخت تصویر ممکن نشد.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ساخت تصویر متوقف شد.", exception);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (output != null) try { Files.deleteIfExists(output); } catch (IOException ignored) { }
            capacity.release();
        }
    }

    public record ImageRequest(@NotBlank @Size(max = 1000) String prompt) {}
}

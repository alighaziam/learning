package io.prouzal.app.homework;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.concurrent.Semaphore;
import java.util.concurrent.TimeUnit;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/me/lesson-studio")
@PreAuthorize("hasAnyRole('TEACHER', 'LEARNER')")
public class LessonStudioTranscriptionController {
    private final Semaphore capacity = new Semaphore(1);

    @PostMapping(value = "/transcribe", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public Transcript transcribe(@RequestPart("file") MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "حجم فایل صدا باید حداکثر ۱۰ مگابایت باشد.");
        }
        if (!capacity.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "تبدیل صدا مشغول است؛ دوباره تلاش کنید.");
        Path input = null;
        Path output = null;
        Process process = null;
        try {
            Path python = Path.of(System.getProperty("lesson.voice.python", ".venv-lesson-voice/Scripts/python.exe")).toAbsolutePath();
            Path script = Path.of(System.getProperty("lesson.transcribe.script", "infra/lesson-voice/transcribe.py")).toAbsolutePath();
            if (!Files.isRegularFile(python) || !Files.isRegularFile(script)) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "موتور تبدیل صدا به متن نصب نشده است.");
            input = Files.createTempFile("prouzal-transcribe-", ".audio");
            output = Files.createTempFile("prouzal-transcribe-", ".txt");
            file.transferTo(input);
            ProcessBuilder builder = new ProcessBuilder(python.toString(), script.toString());
            builder.environment().put("PROUZAL_AUDIO_FILE", input.toString());
            builder.environment().put("PROUZAL_TRANSCRIPT_FILE", output.toString());
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            process = builder.start();
            if (!process.waitFor(300, TimeUnit.SECONDS)) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "زمان تبدیل صدا به متن به پایان رسید.");
            if (process.exitValue() == 2) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "فایل صدا معتبر نیست یا بیشتر از پنج دقیقه است.");
            if (process.exitValue() == 3) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "گفتاری در فایل صدا پیدا نشد.");
            if (process.exitValue() == 4) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "متن صدا بیش از ۳۰۰۰ نویسه است؛ فایل را کوتاه‌تر کنید.");
            if (process.exitValue() != 0) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "موتور تبدیل صدا به متن آماده نیست.");
            String transcript = Files.readString(output, StandardCharsets.UTF_8).strip();
            if (transcript.isEmpty() || transcript.length() > 3000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "متن صدا خالی یا بیش از حد طولانی است.");
            return new Transcript(transcript);
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "تبدیل صدا به متن ممکن نشد.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "تبدیل صدا متوقف شد.", exception);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (input != null) try { Files.deleteIfExists(input); } catch (IOException ignored) { }
            if (output != null) try { Files.deleteIfExists(output); } catch (IOException ignored) { }
            capacity.release();
        }
    }

    public record Transcript(String text) {}
}

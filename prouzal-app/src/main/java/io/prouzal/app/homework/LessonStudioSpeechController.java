package io.prouzal.app.homework;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import jakarta.validation.constraints.Pattern;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Base64;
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
public class LessonStudioSpeechController {
    private final Semaphore capacity = new Semaphore(2);
    private static final String SCRIPT = """
        $ErrorActionPreference = 'Stop'
        [Console]::InputEncoding = [System.Text.Encoding]::UTF8
        $text = [Console]::In.ReadToEnd()
        Add-Type -AssemblyName System.Speech
        $speech = [System.Speech.Synthesis.SpeechSynthesizer]::new()
        try {
          $voice = $speech.GetInstalledVoices() | Where-Object { $_.Enabled -and $_.VoiceInfo.Culture.TwoLetterISOLanguageName -eq 'fa' } | Select-Object -First 1
          if (-not $voice) { exit 2 }
          $speech.SelectVoice($voice.VoiceInfo.Name)
          $speech.SetOutputToWaveFile($env:PROUZAL_SPEECH_FILE)
          $speech.Speak($text)
        } finally { $speech.Dispose() }
        """;

    @PostMapping(value = "/system-speech", produces = "audio/wav")
    public ResponseEntity<byte[]> synthesize(@Valid @RequestBody SpeechRequest request) {
        if (!capacity.tryAcquire()) throw new ResponseStatusException(HttpStatus.TOO_MANY_REQUESTS, "ساخت صدا مشغول است؛ دوباره تلاش کنید.");
        Path output = null;
        Process process = null;
        try {
            output = Files.createTempFile("prouzal-speech-", ".wav");
            Path python = Path.of(System.getProperty("lesson.voice.python", ".venv-lesson-voice/Scripts/python.exe")).toAbsolutePath();
            boolean charon = "fa_charon".equals(request.voice());
            if (charon && (System.getenv("GEMINI_API_KEY") == null || System.getenv("GEMINI_API_KEY").isBlank())) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "برای صدای Charon کلید GEMINI_API_KEY لازم است.");
            Path script = Path.of(charon ? System.getProperty("lesson.charon.script", "infra/lesson-voice/charon_speech.py") : System.getProperty("lesson.voice.script", "infra/lesson-voice/synthesize.py")).toAbsolutePath();
            ProcessBuilder builder;
            if (Files.isRegularFile(python) && Files.isRegularFile(script)) {
                builder = new ProcessBuilder(python.toString(), script.toString());
                builder.environment().put("PROUZAL_SPEECH_VOICE", request.voice() == null ? "fa_female" : request.voice());
            } else if (System.getProperty("os.name", "").toLowerCase().startsWith("windows") && request.voice() == null) {
                String encoded = Base64.getEncoder().encodeToString(SCRIPT.getBytes(StandardCharsets.UTF_16LE));
                builder = new ProcessBuilder("powershell.exe", "-NoProfile", "-NonInteractive", "-EncodedCommand", encoded);
            } else {
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "مدل صدای فارسی نصب یا آماده نشده است.");
            }
            builder.environment().put("PROUZAL_SPEECH_FILE", output.toAbsolutePath().toString());
            builder.redirectError(ProcessBuilder.Redirect.DISCARD);
            builder.redirectOutput(ProcessBuilder.Redirect.DISCARD);
            process = builder.start();
            try (var stdin = process.getOutputStream()) { stdin.write(request.text().getBytes(StandardCharsets.UTF_8)); }
            if (!process.waitFor(180, TimeUnit.SECONDS)) {
                process.destroyForcibly();
                throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "زمان ساخت صدا به پایان رسید.");
            }
            if (process.exitValue() != 0) throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "صدای فارسی سیستم در دسترس نیست.");
            long size = Files.size(output);
            if (size == 0 || size > 10 * 1024 * 1024) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "صدای تولیدشده بیش از حد طولانی است.");
            return ResponseEntity.ok().contentType(MediaType.parseMediaType("audio/wav")).body(Files.readAllBytes(output));
        } catch (IOException exception) {
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ساخت صدای سیستم ممکن نشد.", exception);
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            throw new ResponseStatusException(HttpStatus.SERVICE_UNAVAILABLE, "ساخت صدا متوقف شد.", exception);
        } finally {
            if (process != null && process.isAlive()) process.destroyForcibly();
            if (output != null) try { Files.deleteIfExists(output); } catch (IOException ignored) { }
            capacity.release();
        }
    }

    public record SpeechRequest(@NotBlank @Size(max = 3000) String text,
                                @Pattern(regexp = "fa_male|fa_female|fa_child|fa_charon") String voice) {}
}

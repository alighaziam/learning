package io.prouzal.app.homework;

import org.springframework.http.CacheControl;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

@RestController
@RequestMapping("/api/v1/me/lesson-studio/draft/media")
@PreAuthorize("hasAnyRole('TEACHER','LEARNER')")
public class LessonStudioDraftMediaController {
    private final JdbcTemplate jdbc;
    public LessonStudioDraftMediaController(JdbcTemplate jdbc) { this.jdbc = jdbc; }

    @PutMapping(value="/{kind}", consumes=MediaType.MULTIPART_FORM_DATA_VALUE)
    @Transactional
    public void save(@PathVariable String kind, @RequestPart("file") MultipartFile file,
                     JwtAuthenticationToken authentication) throws IOException {
        validateKind(kind);
        String user = subject(authentication);
        if (file.isEmpty() || file.getSize() > 10L * 1024 * 1024) throw new ResponseStatusException(HttpStatus.PAYLOAD_TOO_LARGE);
        byte[] bytes = file.getBytes();
        String contentType = contentType(kind, bytes);
        String rawName = file.getOriginalFilename() == null ? "file" : file.getOriginalFilename();
        String name = rawName.replace('\\', '/');
        name = name.substring(name.lastIndexOf('/') + 1).replaceAll("[\\r\\n\\p{Cntrl}]", "").trim();
        if (name.isBlank() || name.length() > 180) throw new ResponseStatusException(HttpStatus.BAD_REQUEST);
        String finalName = name;
        jdbc.update(connection -> {
            var statement = connection.prepareStatement("MERGE INTO SCHOOL_STUDIO_DRAFT_MEDIA target USING (SELECT ? USER_SUBJECT, ? MEDIA_KIND FROM DUAL) source ON (target.USER_SUBJECT=source.USER_SUBJECT AND target.MEDIA_KIND=source.MEDIA_KIND) WHEN MATCHED THEN UPDATE SET target.FILE_NAME=?,target.CONTENT_TYPE=?,target.FILE_CONTENT=?,target.UPDATED_AT=SYSTIMESTAMP WHEN NOT MATCHED THEN INSERT (USER_SUBJECT,MEDIA_KIND,FILE_NAME,CONTENT_TYPE,FILE_CONTENT,UPDATED_AT) VALUES (source.USER_SUBJECT,source.MEDIA_KIND,?,?,?,SYSTIMESTAMP)");
            statement.setString(1, user); statement.setString(2, kind);
            statement.setString(3, finalName); statement.setString(4, contentType); statement.setBinaryStream(5, new ByteArrayInputStream(bytes), bytes.length);
            statement.setString(6, finalName); statement.setString(7, contentType); statement.setBinaryStream(8, new ByteArrayInputStream(bytes), bytes.length);
            return statement;
        });
    }

    @GetMapping("/{kind}")
    public ResponseEntity<byte[]> read(@PathVariable String kind, JwtAuthenticationToken authentication) {
        validateKind(kind);
        List<Media> rows = jdbc.query("SELECT CONTENT_TYPE,FILE_CONTENT FROM SCHOOL_STUDIO_DRAFT_MEDIA WHERE USER_SUBJECT=? AND MEDIA_KIND=?",
                (row, number) -> new Media(row.getString(1), row.getBytes(2)), subject(authentication), kind);
        if (rows.isEmpty()) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
        Media media = rows.getFirst();
        return ResponseEntity.ok().contentType(MediaType.parseMediaType(media.contentType())).cacheControl(CacheControl.noStore())
                .header("X-Content-Type-Options", "nosniff").body(media.bytes());
    }

    @DeleteMapping("/{kind}")
    @Transactional
    public void delete(@PathVariable String kind, JwtAuthenticationToken authentication) {
        validateKind(kind);
        jdbc.update("DELETE FROM SCHOOL_STUDIO_DRAFT_MEDIA WHERE USER_SUBJECT=? AND MEDIA_KIND=?", subject(authentication), kind);
    }

    private String contentType(String kind, byte[] bytes) {
        if (kind.equals("image")) {
            if (starts(bytes, new byte[]{(byte)0x89,0x50,0x4e,0x47,0x0d,0x0a,0x1a,0x0a})) return "image/png";
            if (starts(bytes, new byte[]{(byte)0xff,(byte)0xd8,(byte)0xff})) return "image/jpeg";
        } else {
            if (starts(bytes, "RIFF".getBytes(StandardCharsets.US_ASCII)) && bytes.length >= 12 && new String(bytes, 8, 4, StandardCharsets.US_ASCII).equals("WAVE")) return "audio/wav";
            if (starts(bytes, "OggS".getBytes(StandardCharsets.US_ASCII))) return "audio/ogg";
            if (starts(bytes, "ID3".getBytes(StandardCharsets.US_ASCII)) || (bytes.length >= 2 && (bytes[0]&255)==255 && (bytes[1]&224)==224)) return "audio/mpeg";
            if (starts(bytes, new byte[]{0x1a,0x45,(byte)0xdf,(byte)0xa3})) return "audio/webm";
            if (bytes.length >= 12 && new String(bytes, 4, 4, StandardCharsets.US_ASCII).equals("ftyp")) return "audio/mp4";
        }
        throw new ResponseStatusException(HttpStatus.UNSUPPORTED_MEDIA_TYPE);
    }

    private boolean starts(byte[] value, byte[] prefix) {
        if (value.length < prefix.length) return false;
        for (int index = 0; index < prefix.length; index++) if (value[index] != prefix[index]) return false;
        return true;
    }

    private void validateKind(String kind) {
        if (!kind.equals("image") && !kind.equals("audio")) throw new ResponseStatusException(HttpStatus.NOT_FOUND);
    }
    private String subject(JwtAuthenticationToken authentication) {
        String value = authentication == null ? null : authentication.getToken().getSubject();
        if (value == null || value.isBlank()) throw new ResponseStatusException(HttpStatus.UNAUTHORIZED);
        return value;
    }
    private record Media(String contentType, byte[] bytes) {}
}

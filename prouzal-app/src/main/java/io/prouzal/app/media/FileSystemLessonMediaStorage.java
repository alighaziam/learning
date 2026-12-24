package io.prouzal.app.media;

import org.springframework.core.io.FileSystemResource;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.LinkOption;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.stream.Stream;

@Component
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        name = "prouzal.media.storage", havingValue = "filesystem", matchIfMissing = true)
public class FileSystemLessonMediaStorage implements LessonMediaStorage {
    private final Path root;

    @org.springframework.beans.factory.annotation.Autowired
    public FileSystemLessonMediaStorage(
            @org.springframework.beans.factory.annotation.Value("${prouzal.media.directory:./data/media}") String directory) {
        this(Path.of(directory));
    }

    FileSystemLessonMediaStorage(Path directory) {
        this.root = directory.toAbsolutePath().normalize();
    }

    @Override
    public List<MediaObject> list(String courseId, String lessonId) throws IOException {
        Path directory = directory(courseId, lessonId);
        if (!Files.isDirectory(directory, LinkOption.NOFOLLOW_LINKS)) return List.of();
        try (Stream<Path> paths = Files.list(directory)) {
            return paths.filter(path -> Files.isRegularFile(path, LinkOption.NOFOLLOW_LINKS))
                    .map(this::describe).sorted(Comparator.comparing(MediaObject::createdAt).reversed()).toList();
        }
    }

    @Override
    public void store(String courseId, String lessonId, String name, MultipartFile file) throws IOException {
        Path directory = directory(courseId, lessonId);
        Files.createDirectories(directory);
        Path temporary = Files.createTempFile(directory, "upload-", ".tmp");
        Path destination = directory.resolve(name);
        try {
            try (var input = file.getInputStream()) {
                Files.copy(input, temporary, StandardCopyOption.REPLACE_EXISTING);
            }
            Files.move(temporary, destination);
        } finally {
            Files.deleteIfExists(temporary);
        }
    }

    @Override
    public MediaContent read(String courseId, String lessonId, String name) throws IOException {
        Path file = directory(courseId, lessonId).resolve(name);
        if (!Files.isRegularFile(file, LinkOption.NOFOLLOW_LINKS)) throw new java.nio.file.NoSuchFileException(name);
        return new MediaContent(new FileSystemResource(file), Files.size(file), LessonMediaTypes.contentType(name));
    }

    private Path directory(String courseId, String lessonId) {
        return root.resolve(courseId).resolve(lessonId).normalize();
    }

    private MediaObject describe(Path path) {
        try {
            String name = path.getFileName().toString();
            return new MediaObject(name, LessonMediaTypes.contentType(name), Files.size(path),
                    Files.getLastModifiedTime(path).toInstant());
        } catch (IOException exception) {
            throw new java.io.UncheckedIOException(exception);
        }
    }
}

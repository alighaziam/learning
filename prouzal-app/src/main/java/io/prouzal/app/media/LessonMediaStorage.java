package io.prouzal.app.media;

import org.springframework.core.io.Resource;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.Instant;
import java.util.List;

public interface LessonMediaStorage {
    List<MediaObject> list(String courseId, String lessonId) throws IOException;
    void store(String courseId, String lessonId, String name, MultipartFile file) throws IOException;
    MediaContent read(String courseId, String lessonId, String name) throws IOException;

    record MediaObject(String name, String contentType, long size, Instant createdAt) {}
    record MediaContent(Resource resource, long size, String contentType) {}
}

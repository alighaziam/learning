package io.prouzal.app.media;

import org.springframework.http.MediaType;

final class LessonMediaTypes {
    private LessonMediaTypes() {}

    static String contentType(String name) {
        if (name.endsWith(".jpg")) return MediaType.IMAGE_JPEG_VALUE;
        if (name.endsWith(".png")) return MediaType.IMAGE_PNG_VALUE;
        if (name.endsWith(".awebm")) return "audio/webm";
        if (name.endsWith(".webm")) return "video/webm";
        return "video/mp4";
    }
}

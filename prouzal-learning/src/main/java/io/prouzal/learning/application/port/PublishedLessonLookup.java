package io.prouzal.learning.application.port;

import java.util.Set;

/** Read-only boundary to the Content bounded context. */
public interface PublishedLessonLookup {
    boolean isPublished(String courseId, String lessonId);
    Set<String> publishedLessonIds(String courseId);
}

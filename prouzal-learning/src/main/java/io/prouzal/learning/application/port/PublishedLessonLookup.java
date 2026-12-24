package io.prouzal.learning.application.port;

import java.util.Map;
import java.util.Set;

/** Read-only boundary to the Content bounded context. */
public interface PublishedLessonLookup {
    boolean isPublished(String courseId, String lessonId);
    Set<String> publishedLessonIds(String courseId);
    Map<String, Set<String>> publishedLessonIds(Set<String> courseIds);
}

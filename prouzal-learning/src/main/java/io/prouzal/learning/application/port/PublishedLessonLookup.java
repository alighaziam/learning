package io.prouzal.learning.application.port;

/**
 * Read-only boundary to the Content bounded context.
 */
public interface PublishedLessonLookup {
    boolean isPublished(String courseId, String lessonId);

    long countPublishedLessons(String courseId);
}

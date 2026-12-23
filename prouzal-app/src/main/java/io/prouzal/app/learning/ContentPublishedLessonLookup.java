package io.prouzal.app.learning;

import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import org.springframework.stereotype.Component;

@Component
public class ContentPublishedLessonLookup implements PublishedLessonLookup {
    private final LessonCatalogService lessons;

    public ContentPublishedLessonLookup(LessonCatalogService lessons) {
        this.lessons = lessons;
    }

    @Override
    public boolean isPublished(String courseId, String lessonId) {
        return lessons.isPublished(courseId, lessonId);
    }

    @Override
    public long countPublishedLessons(String courseId) {
        return lessons.countPublishedLessons(courseId);
    }
}

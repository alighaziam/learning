package io.prouzal.app.learning;

import io.prouzal.content.application.LessonCatalogService;
import io.prouzal.learning.application.port.PublishedLessonLookup;
import org.springframework.stereotype.Component;

import java.util.Map;
import java.util.Set;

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
    public Set<String> publishedLessonIds(String courseId) {
        return lessons.publishedLessonIds(courseId);
    }

    @Override
    public Map<String, Set<String>> publishedLessonIds(Set<String> courseIds) {
        return lessons.publishedLessonIds(courseIds);
    }
}

package io.prouzal.app.learning;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.learning.application.port.PublishedCourseLookup;
import org.springframework.stereotype.Component;
@Component
public class CatalogPublishedCourseLookup implements PublishedCourseLookup {
 private final CourseCatalogService catalog;
 public CatalogPublishedCourseLookup(CourseCatalogService catalog){this.catalog=catalog;}
 @Override public boolean isPublished(String courseId){return catalog.isPublished(courseId);}
}

package io.prouzal.app.assessment;
import io.prouzal.assessment.application.port.PublishedCourseLookup;
import io.prouzal.catalog.application.CourseCatalogService;
import org.springframework.stereotype.Component;
@Component("assessmentCatalogPublishedCourseLookup")
public class CatalogPublishedCourseLookup implements PublishedCourseLookup {
 private final CourseCatalogService catalog;
 public CatalogPublishedCourseLookup(CourseCatalogService catalog){this.catalog=catalog;}
 @Override public boolean isPublished(String courseId){return catalog.isPublished(courseId);}
}

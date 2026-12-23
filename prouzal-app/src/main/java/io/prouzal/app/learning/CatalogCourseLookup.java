package io.prouzal.app.learning;
import io.prouzal.catalog.application.CourseCatalogService;
import io.prouzal.content.application.port.CourseLookup;
import org.springframework.stereotype.Component;
@Component
public class CatalogCourseLookup implements CourseLookup {
 private final CourseCatalogService catalog;
 public CatalogCourseLookup(CourseCatalogService catalog){this.catalog=catalog;}
 @Override public boolean exists(String courseId){try{catalog.get(courseId);return true;}catch(org.springframework.web.server.ResponseStatusException ex){if(ex.getStatusCode().value()==404)return false;throw ex;}}
}
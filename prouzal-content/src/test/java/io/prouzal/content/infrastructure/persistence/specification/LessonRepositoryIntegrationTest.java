package io.prouzal.content.infrastructure.persistence.specification;

import io.prouzal.content.domain.model.LessonStatus;
import io.prouzal.content.infrastructure.persistence.entity.LessonEntity;
import io.prouzal.content.infrastructure.persistence.repository.LessonRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.SpringBootConfiguration;
import org.springframework.boot.autoconfigure.EnableAutoConfiguration;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.persistence.autoconfigure.EntityScan;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.test.context.ContextConfiguration;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest(properties={"spring.flyway.enabled=false","spring.jpa.hibernate.ddl-auto=create-drop","spring.datasource.url=jdbc:h2:mem:content;DB_CLOSE_DELAY=-1","spring.datasource.driver-class-name=org.h2.Driver"})
@ContextConfiguration(classes=LessonRepositoryIntegrationTest.JpaTestApplication.class)
class LessonRepositoryIntegrationTest {
 private final LessonRepository repository;
 @Autowired LessonRepositoryIntegrationTest(LessonRepository repository){this.repository=repository;}
 @Test void searchesTitleAndSlugWithinCourseAndCombinesStatus(){
  save("course-a","Spring Boot","spring-boot",1,LessonStatus.DRAFT);
  save("course-a","Advanced Java","advanced-java",2,LessonStatus.PUBLISHED);
  save("course-b","Spring Database","spring-database",1,LessonStatus.PUBLISHED);
  var all=repository.findAll(LessonSpecifications.matching("course-a","SPRING",null));
  var published=repository.findAll(LessonSpecifications.matching("course-a","spring",LessonStatus.PUBLISHED));
  assertThat(all).extracting(LessonEntity::getSlug).containsExactly("spring-boot");
  assertThat(published).isEmpty();
 }
 @Test void treatsLikeWildcardsAsLiteralCharacters(){
  save("course-a","100%_safe lesson","safe-lesson",1,LessonStatus.DRAFT);
  save("course-a","Other lesson","other",2,LessonStatus.DRAFT);
  assertThat(repository.findAll(LessonSpecifications.matching("course-a","%_",null))).extracting(LessonEntity::getSlug).containsExactly("safe-lesson");
 }
 @Test void appliesDatabasePaginationAndStableSorting(){
  save("course-a","Zulu","zulu",3,LessonStatus.DRAFT);
  save("course-a","Alpha","alpha",1,LessonStatus.DRAFT);
  save("course-a","Mike","mike",2,LessonStatus.PUBLISHED);
  Page<LessonEntity> first=repository.findAll(LessonSpecifications.matching("course-a",null,null),PageRequest.of(0,2,Sort.by("title").and(Sort.by("id"))));
  Page<LessonEntity> second=repository.findAll(LessonSpecifications.matching("course-a","",null),PageRequest.of(1,2,Sort.by("title").and(Sort.by("id"))));
  assertThat(first.getTotalElements()).isEqualTo(3);assertThat(first.getTotalPages()).isEqualTo(2);
  assertThat(first.getContent()).extracting(LessonEntity::getTitle).containsExactly("Alpha","Mike");
  assertThat(second.getContent()).extracting(LessonEntity::getTitle).containsExactly("Zulu");
 }
 @Test void enforcesCourseScopedSlugAndOrderUniqueness(){
  save("course-a","First","first",1,LessonStatus.DRAFT);
  assertThat(repository.existsByCourseIdAndSlug("course-a","first")).isTrue();
  assertThat(repository.existsByCourseIdAndOrder("course-a",1)).isTrue();
  assertThat(repository.existsByCourseIdAndSlug("course-b","first")).isFalse();
  assertThat(repository.existsByCourseIdAndOrder("course-b",1)).isFalse();
 }
 @Test void countsOnlyPublishedLessonsForTheSelectedCourse(){
  save("course-a","Draft","draft",1,LessonStatus.DRAFT);
  save("course-a","Published","published",2,LessonStatus.PUBLISHED);
  save("course-b","Other published","other",1,LessonStatus.PUBLISHED);
  assertThat(repository.countByCourseIdAndStatus("course-a",LessonStatus.PUBLISHED)).isEqualTo(1);
  assertThat(repository.countByCourseIdAndStatus("course-b",LessonStatus.PUBLISHED)).isEqualTo(1);
 }
 @Test void databaseRejectsDuplicateCourseSlug(){
  save("course-a","First","first",1,LessonStatus.DRAFT);
  assertThatThrownBy(()->repository.saveAndFlush(new LessonEntity("course-a","Duplicate slug","first",null,"body",2,Instant.parse("2026-01-03T00:00:00Z")))).isInstanceOf(DataIntegrityViolationException.class);
 }
 @Test void databaseRejectsDuplicateCourseOrder(){
  save("course-a","First","first",1,LessonStatus.DRAFT);
  assertThatThrownBy(()->repository.saveAndFlush(new LessonEntity("course-a","Second","second",null,"body",1,Instant.parse("2026-01-03T00:00:00Z")))).isInstanceOf(DataIntegrityViolationException.class);
 }
 private void save(String courseId,String title,String slug,int order,LessonStatus status){
  LessonEntity lesson=new LessonEntity(courseId,title,slug,null,"body",order,Instant.parse("2026-01-01T00:00:00Z"));
  if(status!=LessonStatus.DRAFT)lesson.changeStatus(status,Instant.parse("2026-01-02T00:00:00Z"));
  repository.saveAndFlush(lesson);
 }
 @SpringBootConfiguration @EnableAutoConfiguration @EntityScan(basePackageClasses=LessonEntity.class) @EnableJpaRepositories(basePackageClasses=LessonRepository.class)
 static class JpaTestApplication {}
}

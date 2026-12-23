package io.prouzal.learning.infrastructure.persistence.entity;
import io.prouzal.learning.domain.model.EnrollmentStatus;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.assertj.core.api.Assertions.*;
class EnrollmentEntityTest {
 @Test void newEnrollmentStartsActiveAndTracksResumeLesson(){var now=Instant.parse("2026-01-01T00:00:00Z");var e=new EnrollmentEntity("oidc-subject","course-id",now);assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);e.recordProgress("lesson-1",false,now.plusSeconds(5));assertThat(e.getLastLessonId()).isEqualTo("lesson-1");assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);}
 @Test void completingLessonMarksEnrollmentCompletedAndCanResumeWhenReopened(){var now=Instant.parse("2026-01-01T00:00:00Z");var e=new EnrollmentEntity("oidc-subject","course-id",now);e.recordProgress("lesson-1",true,now.plusSeconds(5));assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.COMPLETED);e.recordProgress("lesson-2",false,now.plusSeconds(10));assertThat(e.getStatus()).isEqualTo(EnrollmentStatus.ACTIVE);assertThat(e.getLastLessonId()).isEqualTo("lesson-2");}
 }

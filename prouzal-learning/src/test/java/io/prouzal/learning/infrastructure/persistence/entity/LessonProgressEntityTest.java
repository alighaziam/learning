package io.prouzal.learning.infrastructure.persistence.entity;
import org.junit.jupiter.api.Test;
import java.time.Instant;
import static org.assertj.core.api.Assertions.assertThat;
class LessonProgressEntityTest {
 @Test void updatesResumePositionAndCompletion(){var now=Instant.parse("2026-01-01T00:00:00Z");var p=new LessonProgressEntity("enrollment-id","lesson-1",20,false,now);p.update(75,true,now.plusSeconds(30));assertThat(p.getLastPositionSeconds()).isEqualTo(75);assertThat(p.isCompleted()).isTrue();assertThat(p.getUpdatedAt()).isEqualTo(now.plusSeconds(30));}
}

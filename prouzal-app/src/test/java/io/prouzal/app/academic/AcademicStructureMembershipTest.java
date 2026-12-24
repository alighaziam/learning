package io.prouzal.app.academic;

import org.junit.jupiter.api.Test;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

class AcademicStructureMembershipTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AcademicStructureController controller = new AcademicStructureController(jdbc);

    @Test
    void locksClassBeforeCountingLearnersAndInsertingMember() {
        when(jdbc.queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq("11111111-1111-4111-8111-111111111111"))).thenReturn(30);
        when(jdbc.queryForObject(contains("COUNT(*)"), eq(Integer.class), eq("11111111-1111-4111-8111-111111111111"))).thenReturn(29);
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);

        var member = controller.addMember("11111111-1111-4111-8111-111111111111",
                new AcademicStructureController.AddMember("user-subject", "LEARNER"));

        assertThat(member.classroomId()).isEqualTo("11111111-1111-4111-8111-111111111111");
        assertThat(member.userSubject()).isEqualTo("user-subject");
        assertThat(member.role()).isEqualTo("LEARNER");
        var order = inOrder(jdbc);
        order.verify(jdbc).queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq("11111111-1111-4111-8111-111111111111"));
        order.verify(jdbc).queryForObject(contains("COUNT(*)"), eq(Integer.class), eq("11111111-1111-4111-8111-111111111111"));
        order.verify(jdbc).update(contains("INSERT INTO SCHOOL_CLASSROOM_MEMBERS"), any(Object[].class));
        order.verify(jdbc).update(contains("INSERT INTO SCHOOL_CLASSROOM_MEMBER_HISTORY"), any(Object[].class));
    }

    @Test
    void rejectsLearnerWhenClassCapacityIsReachedWithoutInserting() {
        when(jdbc.queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq("11111111-1111-4111-8111-111111111111"))).thenReturn(30);
        when(jdbc.queryForObject(contains("COUNT(*)"), eq(Integer.class), eq("11111111-1111-4111-8111-111111111111"))).thenReturn(30);

        assertThatThrownBy(() -> controller.addMember("11111111-1111-4111-8111-111111111111",
                new AcademicStructureController.AddMember("user-subject", "LEARNER")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.CONFLICT));

        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }

    @Test
    void returnsNotFoundWhenClassDoesNotExist() {
        when(jdbc.queryForObject(contains("FOR UPDATE"), eq(Integer.class), eq("22222222-2222-4222-8222-222222222222")))
                .thenThrow(new EmptyResultDataAccessException(1));

        assertThatThrownBy(() -> controller.addMember("22222222-2222-4222-8222-222222222222",
                new AcademicStructureController.AddMember("user-subject", "TEACHER")))
                .isInstanceOfSatisfying(ResponseStatusException.class,
                        error -> assertThat(error.getStatusCode()).isEqualTo(HttpStatus.NOT_FOUND));

        verify(jdbc, never()).update(anyString(), any(Object[].class));
    }
}

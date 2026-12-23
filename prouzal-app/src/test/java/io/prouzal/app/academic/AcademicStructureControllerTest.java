package io.prouzal.app.academic;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.web.server.ResponseStatusException;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.*;

class AcademicStructureControllerTest {
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private final AcademicStructureController controller = new AcademicStructureController(jdbc);

    @Test
    void rejectsAcademicYearWithEndBeforeStart() {
        var request = new AcademicStructureController.CreateYear("۱۴۰۵-۱۴۰۶", LocalDate.of(2026, 9, 1), LocalDate.of(2026, 8, 31));
        assertThatThrownBy(() -> controller.createYear(request))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(error -> assertThat(((ResponseStatusException) error).getStatusCode().value()).isEqualTo(400));
        verifyNoInteractions(jdbc);
    }

    @Test
    void rejectsInvalidAcademicYearIdBeforeDatabaseAccess() {
        assertThatThrownBy(() -> controller.classes("not-a-uuid"))
                .isInstanceOf(ResponseStatusException.class);
        verifyNoInteractions(jdbc);
    }
}

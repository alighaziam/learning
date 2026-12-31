package io.prouzal.app.homework;

import java.io.ByteArrayOutputStream;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.PDPage;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.web.server.ResponseStatusException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class LessonStudioPdfControllerTest {
    private final LessonStudioPdfController controller = new LessonStudioPdfController();

    @Test
    void rendersPdfPages() throws Exception {
        var result = controller.readPdf(pdfWithPages(2));
        assertThat(result.pages()).hasSize(2);
        assertThat(result.pages().getFirst().image()).startsWith("data:image/jpeg;base64,");
    }

    @Test
    void rejectsInvalidAndOversizedPageCount() throws Exception {
        assertThatThrownBy(() -> controller.readPdf(new MockMultipartFile("file", "bad.pdf", "application/pdf", new byte[]{1, 2, 3})))
                .isInstanceOf(ResponseStatusException.class);
        var tooManyPages = pdfWithPages(11);
        assertThatThrownBy(() -> controller.readPdf(tooManyPages)).isInstanceOf(ResponseStatusException.class);
    }

    private MockMultipartFile pdfWithPages(int count) throws Exception {
        try (var document = new PDDocument(); var output = new ByteArrayOutputStream()) {
            for (int index = 0; index < count; index++) document.addPage(new PDPage());
            document.save(output);
            return new MockMultipartFile("file", "lesson.pdf", "application/pdf", output.toByteArray());
        }
    }
}

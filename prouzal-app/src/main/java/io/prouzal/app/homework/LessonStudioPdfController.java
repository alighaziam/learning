package io.prouzal.app.homework;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import javax.imageio.ImageIO;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.pdmodel.PDDocument;
import org.apache.pdfbox.pdmodel.common.PDRectangle;
import org.apache.pdfbox.rendering.ImageType;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.server.ResponseStatusException;

@RestController
@RequestMapping("/api/v1/me/lesson-studio")
@PreAuthorize("hasAnyRole('TEACHER', 'LEARNER')")
public class LessonStudioPdfController {
    @PostMapping(value = "/pdf", consumes = "multipart/form-data")
    public PdfLesson readPdf(@RequestPart("file") MultipartFile file) {
        if (file.isEmpty() || file.getSize() > 10 * 1024 * 1024) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "حجم PDF باید بین ۱ بایت تا ۱۰ مگابایت باشد.");
        }
        try (PDDocument document = Loader.loadPDF(file.getBytes())) {
            if (document.getNumberOfPages() < 1 || document.getNumberOfPages() > 10) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "فایل باید بین ۱ تا ۱۰ صفحه داشته باشد.");
            }
            if (!document.getCurrentAccessPermission().canExtractContent()) {
                throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "استخراج محتوای این فایل مجاز نیست.");
            }
            PDFRenderer renderer = new PDFRenderer(document);
            PDFTextStripper stripper = new PDFTextStripper();
            stripper.setSortByPosition(true);
            List<PdfPage> pages = new ArrayList<>();
            for (int index = 0; index < document.getNumberOfPages(); index++) {
                PDRectangle size = document.getPage(index).getCropBox();
                if (size.getWidth() <= 0 || size.getHeight() <= 0 || size.getWidth() > 20000 || size.getHeight() > 20000) {
                    throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "اندازه صفحه PDF پشتیبانی نمی‌شود.");
                }
                float scale = Math.min(1000f / size.getWidth(), 1440f / size.getHeight());
                BufferedImage image = renderer.renderImage(index, scale, ImageType.RGB);
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                ImageIO.write(image, "jpg", bytes);
                stripper.setStartPage(index + 1);
                stripper.setEndPage(index + 1);
                String text = stripper.getText(document).strip();
                if (text.length() > 10000) throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "متن یکی از صفحه‌ها بیش از حد طولانی است.");
                pages.add(new PdfPage("data:image/jpeg;base64," + Base64.getEncoder().encodeToString(bytes.toByteArray()), text));
            }
            return new PdfLesson(pages);
        } catch (IOException | IllegalArgumentException exception) {
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "خواندن PDF ممکن نیست؛ فایل سالم و بدون رمز انتخاب کنید.", exception);
        }
    }

    public record PdfPage(String image, String text) {}
    public record PdfLesson(List<PdfPage> pages) {}
}

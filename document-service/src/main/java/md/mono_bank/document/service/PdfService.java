package md.mono_bank.document.service;

import com.openhtmltopdf.pdfboxout.PdfRendererBuilder;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Locale;
import md.mono_bank.document.entity.BankDocument;
import md.mono_bank.document.entity.DocumentType;
import org.springframework.stereotype.Service;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

@Service
public class PdfService {
    private final TemplateEngine templates;

    public PdfService(TemplateEngine templates) {
        this.templates = templates;
    }

    public byte[] render(BankDocument document) {
        Context context = new Context(Locale.forLanguageTag("ru"));
        context.setVariable("document", document);
        context.setVariable("data", document.data());
        String template = document.type() == DocumentType.STATEMENT ? "statement" : "agreement";
        String html = templates.process(template, context);
        try (var output = new ByteArrayOutputStream()) {
            var builder = new PdfRendererBuilder();
            builder.withHtmlContent(html, null);
            builder.useFont(() -> {
                InputStream font = PdfService.class.getResourceAsStream("/fonts/DejaVuSans.ttf");
                if (font == null) {
                    throw new IllegalStateException("Bundled Cyrillic font is missing");
                }
                return font;
            }, "DejaVu Sans");
            builder.toStream(output);
            builder.run();
            return output.toByteArray();
        } catch (Exception exception) {
            throw new IllegalStateException("PDF rendering failed", exception);
        }
    }
}

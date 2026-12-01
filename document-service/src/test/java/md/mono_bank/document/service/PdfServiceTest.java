package md.mono_bank.document.service;

import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import javax.imageio.ImageIO;
import md.mono_bank.document.entity.AccountSnapshot;
import md.mono_bank.document.entity.BankDocument;
import md.mono_bank.document.entity.CustomerSnapshot;
import md.mono_bank.document.entity.DocumentData;
import md.mono_bank.document.entity.DocumentType;
import md.mono_bank.document.entity.LoanSnapshot;
import md.mono_bank.document.entity.ScheduleEntry;
import md.mono_bank.document.entity.StatementEntry;
import md.mono_bank.document.entity.StatementSnapshot;
import org.apache.pdfbox.Loader;
import org.apache.pdfbox.rendering.PDFRenderer;
import org.apache.pdfbox.text.PDFTextStripper;
import org.junit.jupiter.api.Test;
import org.thymeleaf.spring6.SpringTemplateEngine;
import org.thymeleaf.templatemode.TemplateMode;
import org.thymeleaf.templateresolver.ClassLoaderTemplateResolver;

import static org.assertj.core.api.Assertions.assertThat;

class PdfServiceTest {
    private final PdfService service;

    PdfServiceTest() {
        var resolver = new ClassLoaderTemplateResolver();
        resolver.setPrefix("templates/");
        resolver.setSuffix(".html");
        resolver.setCharacterEncoding("UTF-8");
        resolver.setTemplateMode(TemplateMode.XML);
        var engine = new SpringTemplateEngine();
        engine.setTemplateResolver(resolver);
        service = new PdfService(engine);
    }

    @Test
    void statementEmbedsCyrillicAndEscapesTheCustomerName() throws Exception {
        var entry = new StatementEntry(Instant.parse("2026-12-01T12:00:00Z"), "CARD_PAYMENT",
                new BigDecimal("200.00"), "MDL", "Покупка в магазине");
        var data = new DocumentData(new CustomerSnapshot("Иван", "Петров & Сын"),
                new AccountSnapshot("MD-TEST-001", "MDL"),
                new StatementSnapshot(new BigDecimal("1000.00"), new BigDecimal("800.00"), List.of(entry)), null);
        byte[] bytes = service.render(new BankDocument(UUID.randomUUID(), UUID.randomUUID(),
                DocumentType.STATEMENT, UUID.randomUUID(), LocalDate.of(2026, 12, 1),
                LocalDate.of(2026, 12, 1), data, Instant.parse("2026-12-01T12:00:00Z")));
        inspect(bytes, "statement", "Выписка по счёту", "Иван Петров & Сын");
    }

    @Test
    void agreementHasReadableCyrillicAndSchedule() throws Exception {
        var row = new ScheduleEntry(1, LocalDate.of(2027, 1, 1), new BigDecimal("1618.90"),
                new BigDecimal("116.67"), new BigDecimal("1735.57"), false);
        var loan = new LoanSnapshot("Потребительский", new BigDecimal("10000.00"), new BigDecimal("14"),
                6, new BigDecimal("1735.57"), Instant.parse("2026-12-01T12:00:00Z"), List.of(row));
        var data = new DocumentData(new CustomerSnapshot("Иван", "Петров"), null, null, loan);
        byte[] bytes = service.render(new BankDocument(UUID.randomUUID(), UUID.randomUUID(),
                DocumentType.CREDIT_AGREEMENT, UUID.randomUUID(), null, null, data, Instant.now()));
        inspect(bytes, "agreement", "Кредитный договор", "Потребительский");
    }

    private void inspect(byte[] bytes, String name, String heading, String phrase) throws Exception {
        Path directory = Path.of("target", "pdf-preview");
        Files.createDirectories(directory);
        Files.write(directory.resolve(name + ".pdf"), bytes);
        try (var document = Loader.loadPDF(bytes)) {
            assertThat(document.getNumberOfPages()).isPositive();
            assertThat(new PDFTextStripper().getText(document)).contains(heading, phrase);
            var renderer = new PDFRenderer(document);
            for (int page = 0; page < document.getNumberOfPages(); page++) {
                ImageIO.write(renderer.renderImageWithDPI(page, 110), "png",
                        directory.resolve(name + "-" + (page + 1) + ".png").toFile());
            }
        }
    }
}

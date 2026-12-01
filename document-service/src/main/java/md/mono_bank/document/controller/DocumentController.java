package md.mono_bank.document.controller;

import jakarta.validation.Valid;
import java.util.List;
import java.util.UUID;
import md.mono_bank.common.Caller;
import md.mono_bank.document.dto.CreateDocumentRequest;
import md.mono_bank.document.dto.DocumentSummary;
import md.mono_bank.document.dto.PdfFile;
import md.mono_bank.document.service.DocumentService;
import org.springframework.http.ContentDisposition;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/documents")
public class DocumentController {
    private final DocumentService service;

    public DocumentController(DocumentService service) {
        this.service = service;
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    public DocumentSummary create(@RequestHeader("X-User-Id") UUID userId,
            @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role, @Valid @RequestBody CreateDocumentRequest request) {
        return service.create(Caller.customer(customerId, role), request, userId);
    }

    @GetMapping
    public List<DocumentSummary> list(@RequestHeader(value = "X-Customer-Id", required = false) UUID customerId,
            @RequestHeader("X-Role") String role,
            @RequestParam(value = "customerId", required = false) UUID targetCustomerId) {
        return service.list(Caller.listCustomer(customerId, role, targetCustomerId));
    }

    @GetMapping(value = "/{id}/pdf", produces = MediaType.APPLICATION_PDF_VALUE)
    public ResponseEntity<byte[]> download(@PathVariable UUID id,
            @RequestHeader(value = "X-Customer-Id", required = false) UUID customerId, @RequestHeader("X-Role") String role) {
        PdfFile file = service.download(id, Caller.readCustomer(customerId, role));
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        ContentDisposition.attachment().filename(file.filename()).build().toString())
                .body(file.content());
    }
}

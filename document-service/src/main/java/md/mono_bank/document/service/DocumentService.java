package md.mono_bank.document.service;

import java.time.Clock;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.Caller;
import md.mono_bank.common.Events;
import md.mono_bank.document.client.AccountClient;
import md.mono_bank.document.client.CreditClient;
import md.mono_bank.document.client.CustomerClient;
import md.mono_bank.document.dto.AccountInfoResponse;
import md.mono_bank.document.dto.AccountStatementResponse;
import md.mono_bank.document.dto.CreateDocumentRequest;
import md.mono_bank.document.dto.CustomerNameResponse;
import md.mono_bank.document.dto.DocumentSummary;
import md.mono_bank.document.dto.LoanDetailsResponse;
import md.mono_bank.document.dto.PdfFile;
import md.mono_bank.document.entity.BankDocument;
import md.mono_bank.document.entity.DocumentData;
import md.mono_bank.document.entity.DocumentType;
import md.mono_bank.document.repository.DocumentRepository;
import org.springframework.stereotype.Service;

@Service
public class DocumentService {
    private final DocumentRepository documents;
    private final AccountClient accounts;
    private final CustomerClient customers;
    private final CreditClient credits;
    private final PdfService pdf;
    private final Events events;
    private final Clock clock;

    public DocumentService(DocumentRepository documents, AccountClient accounts, CustomerClient customers,
            CreditClient credits, PdfService pdf, Events events, Clock clock) {
        this.documents = documents;
        this.accounts = accounts;
        this.customers = customers;
        this.credits = credits;
        this.pdf = pdf;
        this.events = events;
        this.clock = clock;
    }

    public DocumentSummary create(UUID customerId, CreateDocumentRequest request, UUID userId) {
        DocumentData snapshot;
        if (request.type() == DocumentType.STATEMENT) {
            if (request.from() == null || request.to() == null || request.to().isBefore(request.from())
                    || ChronoUnit.DAYS.between(request.from(), request.to()) >= 31) {
                throw new IllegalArgumentException("Statement period must contain 1..31 calendar days");
            }
            AccountInfoResponse account = accounts.get(request.sourceId());
            Caller.owner(account.customerId(), customerId);
            AccountStatementResponse statement = accounts.statement(request.sourceId(), request.from(), request.to());
            CustomerNameResponse customer = customers.getName(customerId);
            snapshot = DocumentSnapshots.statement(customer, account, statement);
        } else {
            if (request.from() != null || request.to() != null) {
                throw new IllegalArgumentException("Credit agreement has no period");
            }
            LoanDetailsResponse loan = credits.details(request.sourceId());
            Caller.owner(loan.customerId(), customerId);
            snapshot = DocumentSnapshots.agreement(customers.getName(customerId), loan);
        }
        BankDocument saved = documents.insert(new BankDocument(UUID.randomUUID(), customerId, request.type(),
                request.sourceId(), request.from(), request.to(), snapshot, clock.instant()));
        events.emit(userId, customerId, "DOCUMENT_READY", "Документ готов", "Документ " + saved.id() + " готов",
                "DOCUMENT_CREATED", saved.id(), Map.of("type", saved.type().name(), "status", "SAVED"));
        return DocumentSummary.from(saved);
    }

    public List<DocumentSummary> list(UUID customerId) {
        return documents.findByCustomerId(customerId).stream().map(DocumentSummary::from).toList();
    }

    public PdfFile download(UUID documentId, UUID customerId) {
        BankDocument document = documents.findForRead(documentId, customerId).orElseThrow(ApiException::notFound);
        String filename = document.type().name().toLowerCase(Locale.ROOT) + "-" + document.id() + ".pdf";
        return new PdfFile(filename, pdf.render(document));
    }
}

package md.mono_bank.document.controller;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.mono_bank.common.Events;
import md.mono_bank.document.client.AccountClient;
import md.mono_bank.document.client.CreditClient;
import md.mono_bank.document.client.CustomerClient;
import md.mono_bank.document.dto.AccountInfoResponse;
import md.mono_bank.document.dto.AccountStatementResponse;
import md.mono_bank.document.dto.CustomerNameResponse;
import md.mono_bank.document.entity.BankDocument;
import md.mono_bank.document.entity.DocumentType;
import md.mono_bank.document.repository.DocumentRepository;
import md.mono_bank.document.service.DocumentService;
import md.mono_bank.document.service.PdfService;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class DocumentAccessTest {
    private final MongoTemplate mongo = mock(MongoTemplate.class);
    private final AccountClient accounts = mock(AccountClient.class);
    private final CustomerClient customers = mock(CustomerClient.class);
    private final PdfService pdf = mock(PdfService.class);
    private final Events events = mock(Events.class);
    private final DocumentService service = new DocumentService(new DocumentRepository(mongo), accounts,
            customers, mock(CreditClient.class), pdf, events, Clock.systemUTC());
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new DocumentController(service))
            .setControllerAdvice(new ApiExceptionHandler()).build();
    private final UUID owner = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID id = UUID.randomUUID();

    @Test
    void employeeListRequiresTargetWhileCustomerCannotChangeTheOwnerFilter() throws Exception {
        when(mongo.find(any(Query.class), eq(BankDocument.class))).thenReturn(List.of());
        mvc.perform(get("/api/documents").header("X-Role", "EMPLOYEE"))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/documents").header("X-Role", "EMPLOYEE").param("customerId", owner.toString()))
                .andExpect(status().isOk());
        mvc.perform(get("/api/documents").header("X-Role", "CUSTOMER").header("X-Customer-Id", actor)
                .param("customerId", owner.toString())).andExpect(status().isOk());
        var queries = ArgumentCaptor.forClass(Query.class);
        verify(mongo, times(2)).find(queries.capture(), eq(BankDocument.class));
        assertThat(queries.getAllValues().get(0).getQueryObject().get("customerId")).isEqualTo(owner);
        assertThat(queries.getAllValues().get(1).getQueryObject().get("customerId")).isEqualTo(actor);
    }

    @Test
    void employeeDownloadsByIdWhileCustomerStillUsesOwnedQueryAndGets404ForForeignDocument() throws Exception {
        var document = new BankDocument(id, owner, DocumentType.STATEMENT, UUID.randomUUID(),
                null, null, null, Instant.now());
        when(mongo.findOne(any(Query.class), eq(BankDocument.class))).thenReturn(document).thenReturn(null);
        when(pdf.render(document)).thenReturn(new byte[] {1, 2});
        mvc.perform(get("/api/documents/{id}/pdf", id).header("X-Role", "EMPLOYEE"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/documents/{id}/pdf", id).header("X-Role", "CUSTOMER")
                .header("X-Customer-Id", actor).param("customerId", owner.toString()))
                .andExpect(status().isNotFound());
        var queries = ArgumentCaptor.forClass(Query.class);
        verify(mongo, times(2)).findOne(queries.capture(), eq(BankDocument.class));
        assertThat(queries.getAllValues().get(0).getQueryObject()).doesNotContainKey("customerId");
        assertThat(queries.getAllValues().get(1).getQueryObject().get("customerId")).isEqualTo(actor);
    }

    @Test
    void documentCreationPropagatesActorWithoutContentsAndRemainsCustomerOnly() throws Exception {
        UUID accountId = UUID.randomUUID();
        when(accounts.get(accountId)).thenReturn(new AccountInfoResponse(owner, "MD-TEST", "MDL"));
        when(accounts.statement(accountId, LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 1)))
                .thenReturn(new AccountStatementResponse(BigDecimal.TEN, BigDecimal.TEN, List.of()));
        when(customers.getName(owner)).thenReturn(new CustomerNameResponse("Ivan", "Petrov"));
        when(mongo.insert(any(BankDocument.class))).thenAnswer(call -> call.getArgument(0));
        String body = "{\"type\":\"STATEMENT\",\"sourceId\":\"" + accountId
                + "\",\"from\":\"2026-12-01\",\"to\":\"2026-12-01\"}";
        mvc.perform(post("/api/documents").header("X-Role", "CUSTOMER").header("X-User-Id", actor)
                .header("X-Customer-Id", owner).contentType("application/json").content(body))
                .andExpect(status().isCreated());
        verify(events).emit(eq(actor), eq(owner), eq("DOCUMENT_READY"), any(), any(),
                eq("DOCUMENT_CREATED"), any(), eq(Map.of("type", "STATEMENT", "status", "SAVED")));
        mvc.perform(post("/api/documents").header("X-Role", "EMPLOYEE").header("X-User-Id", actor)
                .header("X-Customer-Id", owner).contentType("application/json").content(body))
                .andExpect(status().isForbidden());
    }
}

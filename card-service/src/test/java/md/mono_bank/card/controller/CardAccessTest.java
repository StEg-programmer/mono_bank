package md.mono_bank.card.controller;

import java.time.Clock;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.card.client.AccountClient;
import md.mono_bank.card.client.CustomerClient;
import md.mono_bank.card.client.ValidationClient;
import md.mono_bank.card.entity.Card;
import md.mono_bank.card.entity.CardStatus;
import md.mono_bank.card.repository.CardPaymentRepository;
import md.mono_bank.card.repository.CardRepository;
import md.mono_bank.card.service.CardService;
import md.mono_bank.card.service.CardTransactions;
import md.mono_bank.common.Events;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CardAccessTest {
    private final CardRepository cards = mock(CardRepository.class);
    private final CardPaymentRepository payments = mock(CardPaymentRepository.class);
    private final Events events = mock(Events.class);
    private final CardService service = new CardService(new CardTransactions(cards, payments, Clock.systemUTC()),
            mock(AccountClient.class), mock(CustomerClient.class), mock(ValidationClient.class), events);
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CardController(service))
            .setControllerAdvice(new ApiExceptionHandler()).build();
    private final UUID owner = UUID.randomUUID();
    private final UUID actor = UUID.randomUUID();
    private final UUID cardId = UUID.randomUUID();

    @Test
    void employeeListRequiresExplicitTargetAndCustomerCannotSelectAnotherCustomer() throws Exception {
        when(cards.findByCustomerIdOrderByCreatedAtDesc(any())).thenReturn(List.of());
        mvc.perform(get("/api/cards").header("X-Role", "EMPLOYEE").header("X-Customer-Id", actor))
                .andExpect(status().isBadRequest());
        mvc.perform(get("/api/cards").header("X-Role", "EMPLOYEE")
                .header("X-Customer-Id", actor).param("customerId", owner.toString()))
                .andExpect(status().isOk());
        verify(cards).findByCustomerIdOrderByCreatedAtDesc(owner);
        mvc.perform(get("/api/cards").header("X-Role", "CUSTOMER")
                .header("X-Customer-Id", actor).param("customerId", owner.toString()))
                .andExpect(status().isOk());
        verify(cards).findByCustomerIdOrderByCreatedAtDesc(actor);
    }

    @Test
    void employeeReadsHistoryByIdButForeignCustomerStillGets404() throws Exception {
        Card card = card();
        when(cards.findById(cardId)).thenReturn(Optional.of(card));
        when(payments.findByCardIdAndCustomerIdOrderByCreatedAtDesc(cardId, owner)).thenReturn(List.of());
        mvc.perform(get("/api/cards/{id}/payments", cardId).header("X-Role", "EMPLOYEE"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/cards/{id}/payments", cardId).header("X-Role", "CUSTOMER")
                .header("X-Customer-Id", actor).param("customerId", owner.toString()))
                .andExpect(status().isNotFound());
    }

    @Test
    void employeeUnblockAuditsTheActorAndAffectedCustomerButCannotIssueOrPay() throws Exception {
        when(cards.findLockedById(cardId)).thenReturn(Optional.of(card()));
        when(cards.saveAndFlush(any(Card.class))).thenAnswer(call -> call.getArgument(0));
        mvc.perform(patch("/api/cards/{id}/unblock", cardId)
                .header("X-Role", "EMPLOYEE").header("X-User-Id", actor))
                .andExpect(status().isOk());
        verify(events).audit(actor, owner, "CARD_UNBLOCKED", cardId, Map.of("status", "ACTIVE"));
        mvc.perform(post("/api/cards").header("X-Role", "EMPLOYEE").header("X-User-Id", actor)
                .header("X-Customer-Id", owner).contentType("application/json")
                .content("{\"accountId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(post("/api/cards/{id}/payments", cardId).header("X-Role", "EMPLOYEE")
                .header("X-User-Id", actor).header("X-Customer-Id", owner)
                .header("Idempotency-Key", UUID.randomUUID()).contentType("application/json")
                .content("{\"amount\":10,\"merchant\":\"Shop\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/cards/{id}/unblock", cardId).header("X-Role", "EMPLOYEE"))
                .andExpect(status().isBadRequest());
    }

    private Card card() {
        Card card = new Card();
        card.setId(cardId);
        card.setCustomerId(owner);
        card.setStatus(CardStatus.BLOCKED);
        return card;
    }
}

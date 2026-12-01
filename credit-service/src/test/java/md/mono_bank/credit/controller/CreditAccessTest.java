package md.mono_bank.credit.controller;

import java.time.Clock;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.common.Events;
import md.mono_bank.credit.client.AccountClient;
import md.mono_bank.credit.client.LimitClient;
import md.mono_bank.credit.client.ValidationClient;
import md.mono_bank.credit.entity.Loan;
import md.mono_bank.credit.repository.CreditApplicationRepository;
import md.mono_bank.credit.repository.CreditProductRepository;
import md.mono_bank.credit.repository.LoanRepository;
import md.mono_bank.credit.repository.RepaymentRepository;
import md.mono_bank.credit.repository.RepaymentScheduleRepository;
import md.mono_bank.credit.service.CreditService;
import md.mono_bank.credit.service.CreditTransactions;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CreditAccessTest {
    private final LoanRepository loans = mock(LoanRepository.class);
    private final RepaymentScheduleRepository schedules = mock(RepaymentScheduleRepository.class);
    private final RepaymentRepository repayments = mock(RepaymentRepository.class);
    private final CreditTransactions transactions = new CreditTransactions(mock(CreditProductRepository.class),
            mock(CreditApplicationRepository.class), loans, schedules, repayments, Clock.systemUTC());
    private final CreditService service = new CreditService(transactions, mock(AccountClient.class),
            mock(LimitClient.class), mock(ValidationClient.class), mock(Events.class));
    private final MockMvc mvc = MockMvcBuilders.standaloneSetup(new CreditController(service))
            .setControllerAdvice(new ApiExceptionHandler()).build();
    private final UUID owner = UUID.randomUUID();
    private final UUID employeeCustomer = UUID.randomUUID();
    private final UUID loanId = UUID.randomUUID();

    @Test
    void employeeLoanListUsesTargetAndCustomerListUsesOnlyIdentityHeader() throws Exception {
        when(loans.findByCustomerIdOrderByStartedAtDesc(any())).thenReturn(List.of());
        mvc.perform(get("/api/credits/loans").header("X-Role", "EMPLOYEE")
                .header("X-Customer-Id", employeeCustomer)).andExpect(status().isBadRequest());
        mvc.perform(get("/api/credits/loans").header("X-Role", "EMPLOYEE")
                .param("customerId", owner.toString())).andExpect(status().isOk());
        verify(loans).findByCustomerIdOrderByStartedAtDesc(owner);
        mvc.perform(get("/api/credits/loans").header("X-Role", "CUSTOMER")
                .header("X-Customer-Id", employeeCustomer).param("customerId", owner.toString()))
                .andExpect(status().isOk());
        verify(loans).findByCustomerIdOrderByStartedAtDesc(employeeCustomer);
    }

    @Test
    void employeeReadsScheduleAndRepaymentsButCustomerCannotBypassOwnershipOrEmployeePay() throws Exception {
        Loan loan = new Loan();
        loan.setId(loanId);
        loan.setCustomerId(owner);
        when(loans.findById(loanId)).thenReturn(Optional.of(loan));
        when(schedules.findByLoanIdOrderByNumberAsc(loanId)).thenReturn(List.of());
        when(repayments.findByLoanIdOrderByCreatedAtDesc(loanId)).thenReturn(List.of());
        mvc.perform(get("/api/credits/loans/{id}/schedule", loanId).header("X-Role", "EMPLOYEE"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/credits/loans/{id}/repayments", loanId).header("X-Role", "EMPLOYEE"))
                .andExpect(status().isOk());
        mvc.perform(get("/api/credits/loans/{id}/schedule", loanId).header("X-Role", "CUSTOMER")
                .header("X-Customer-Id", employeeCustomer).param("customerId", owner.toString()))
                .andExpect(status().isNotFound());
        mvc.perform(get("/api/credits/loans/{id}/repayments", loanId).header("X-Role", "CUSTOMER")
                .header("X-Customer-Id", employeeCustomer)).andExpect(status().isNotFound());
        mvc.perform(post("/api/credits/loans/{id}/repayments", loanId)
                .header("X-Role", "EMPLOYEE").header("X-User-Id", UUID.randomUUID())
                .header("X-Customer-Id", owner).header("Idempotency-Key", UUID.randomUUID())
                .contentType("application/json").content("{\"sourceAccountId\":\"" + UUID.randomUUID() + "\"}"))
                .andExpect(status().isForbidden());
    }
}

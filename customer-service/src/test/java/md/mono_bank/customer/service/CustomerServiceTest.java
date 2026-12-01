package md.mono_bank.customer.service;

import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.exception.BusinessException;
import md.mono_bank.customer.dto.CreateCustomerRequest;
import md.mono_bank.customer.dto.FinancialProfileRequest;
import md.mono_bank.customer.entity.Customer;
import md.mono_bank.customer.entity.CustomerStatus;
import md.mono_bank.customer.entity.EmploymentStatus;
import md.mono_bank.customer.entity.VerificationStatus;
import md.mono_bank.customer.repository.CustomerRepository;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.mockito.junit.jupiter.MockitoSettings;
import org.mockito.quality.Strictness;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Unit-тесты логики Customer. База не нужна: репозиторий и аудит — заглушки (mock). */
@ExtendWith(MockitoExtension.class)
@MockitoSettings(strictness = Strictness.LENIENT)
class CustomerServiceTest {

    @Mock
    private CustomerRepository repository;
    @Mock
    private AuditClient audit;

    private CustomerService service;

    @BeforeEach
    void setUp() {
        service = new CustomerService(repository, audit);
        when(repository.save(any(Customer.class))).thenAnswer(inv -> inv.getArgument(0));
    }

    private static CreateCustomerRequest request(UUID userId, LocalDate birthDate) {
        return new CreateCustomerRequest(userId, " Иван ", "Иванов", "Ivan@Mail.MD", "+37360000000", birthDate);
    }

    @Test
    void newCustomerIsActiveUnverifiedWithZeroIncome() {
        UUID userId = UUID.randomUUID();
        when(repository.findByUserId(userId)).thenReturn(Optional.empty());

        CustomerService.CreateResult result = service.create(request(userId, LocalDate.of(2000, 5, 15)));

        assertThat(result.created()).isTrue();
        assertThat(result.customer().status()).isEqualTo(CustomerStatus.ACTIVE);
        assertThat(result.customer().verificationStatus()).isEqualTo(VerificationStatus.UNVERIFIED);
        assertThat(result.customer().employmentStatus()).isEqualTo(EmploymentStatus.UNEMPLOYED);
        assertThat(result.customer().monthlyIncome()).isEqualByComparingTo("0");
        assertThat(result.customer().email()).isEqualTo("ivan@mail.md");      // email в нижнем регистре
        assertThat(result.customer().firstName()).isEqualTo("Иван");           // пробелы обрезаны
        verify(repository).save(any(Customer.class));
    }

    @Test
    void repeatWithSameUserIdReturnsExistingAndDoesNotCreateSecond() {
        UUID userId = UUID.randomUUID();
        Customer existing = Customer.createNew(userId, "Иван", "Иванов", "ivan@mail.md", "+373", LocalDate.of(2000, 1, 1));
        when(repository.findByUserId(userId)).thenReturn(Optional.of(existing));

        CustomerService.CreateResult result = service.create(request(userId, LocalDate.of(2000, 5, 15)));

        assertThat(result.created()).isFalse();
        assertThat(result.customer().id()).isEqualTo(existing.getId());
        verify(repository, never()).save(any());
    }

    @Test
    void under18IsRejected() {
        UUID userId = UUID.randomUUID();
        when(repository.findByUserId(userId)).thenReturn(Optional.empty());

        assertBusiness(() -> service.create(request(userId, LocalDate.now().minusYears(17))), 422, "AGE_UNDER_18");
        verify(repository, never()).save(any());
    }

    @Test
    void employeeSetsIncomeAndAuditIsWritten() {
        UUID userId = UUID.randomUUID();
        Customer c = Customer.createNew(userId, "Иван", "Иванов", "ivan@mail.md", "+373", LocalDate.of(2000, 1, 1));
        when(repository.findById(c.getId())).thenReturn(Optional.of(c));
        UUID employee = UUID.randomUUID();

        var response = service.updateFinancial(c.getId(),
                new FinancialProfileRequest(new BigDecimal("12000.00"), EmploymentStatus.EMPLOYED), employee);

        assertThat(response.monthlyIncome()).isEqualByComparingTo("12000.00");
        assertThat(response.employmentStatus()).isEqualTo(EmploymentStatus.EMPLOYED);
        verify(audit).log(eq("CUSTOMER_FINANCIAL_UPDATED"), eq(employee), eq(c.getId()), eq(c.getId()), anyMap());
    }

    @Test
    void verifySetsVerifiedStatus() {
        Customer c = Customer.createNew(UUID.randomUUID(), "Иван", "Иванов", "ivan@mail.md", "+373", LocalDate.of(2000, 1, 1));
        when(repository.findById(c.getId())).thenReturn(Optional.of(c));

        assertThat(service.verify(c.getId(), UUID.randomUUID()).verificationStatus())
                .isEqualTo(VerificationStatus.VERIFIED);
    }

    @Test
    void unknownCustomerIs404() {
        UUID id = UUID.randomUUID();
        when(repository.findById(id)).thenReturn(Optional.empty());

        assertBusiness(() -> service.getById(id), 404, "CUSTOMER_NOT_FOUND");
    }

    private static void assertBusiness(ThrowingCallable call, int status, String code) {
        assertThatThrownBy(call).isInstanceOfSatisfying(BusinessException.class, e -> {
            assertThat(e.getStatus()).isEqualTo(status);
            assertThat(e.getCode()).isEqualTo(code);
        });
    }
}

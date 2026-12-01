package md.mono_bank.customer.service;

import md.mono_bank.common.client.AuditClient;
import md.mono_bank.common.exception.BusinessException;
import md.mono_bank.customer.dto.CreateCustomerRequest;
import md.mono_bank.customer.dto.CustomerResponse;
import md.mono_bank.customer.dto.FinancialProfileRequest;
import md.mono_bank.customer.dto.UpdateProfileRequest;
import md.mono_bank.customer.entity.Customer;
import md.mono_bank.customer.entity.CustomerStatus;
import md.mono_bank.customer.entity.VerificationStatus;
import md.mono_bank.customer.repository.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
public class CustomerService {

    private final CustomerRepository repository;
    private final AuditClient audit;

    public CustomerService(CustomerRepository repository, AuditClient audit) {
        this.repository = repository;
        this.audit = audit;
    }

    /** Результат создания: сам клиент и признак «создан сейчас» (201) или «уже был» (200). */
    public record CreateResult(CustomerResponse customer, boolean created) {
    }

    /**
     * Создать профиль при регистрации.
     * Повтор с тем же userId не создаёт второго клиента, а возвращает существующего.
     */
    @Transactional
    public CreateResult create(CreateCustomerRequest req) {
        var existing = repository.findByUserId(req.userId());
        if (existing.isPresent()) {
            return new CreateResult(CustomerResponse.from(existing.get()), false);
        }
        if (req.birthDate().plusYears(18).isAfter(LocalDate.now())) {
            throw BusinessException.unprocessable("AGE_UNDER_18", "Регистрация доступна с 18 лет");
        }
        Customer customer = Customer.createNew(req.userId(), req.firstName().trim(), req.lastName().trim(),
                req.email().trim().toLowerCase(), req.phone().trim(), req.birthDate());
        repository.save(customer);
        return new CreateResult(CustomerResponse.from(customer), true);
    }

    @Transactional(readOnly = true)
    public CustomerResponse getById(UUID id) {
        return CustomerResponse.from(find(id));
    }

    @Transactional(readOnly = true)
    public List<CustomerResponse> getAll() {
        return repository.findAll().stream().map(CustomerResponse::from).toList();
    }

    /** Клиент меняет свои имя, фамилию и телефон. Доход и статусы — только сотрудник. */
    @Transactional
    public CustomerResponse updateProfile(UUID customerId, UpdateProfileRequest req) {
        Customer c = find(customerId);
        c.setFirstName(req.firstName().trim());
        c.setLastName(req.lastName().trim());
        c.setPhone(req.phone().trim());
        audit.log("CUSTOMER_UPDATED", c.getUserId(), c.getId(), c.getId());
        return CustomerResponse.from(c);
    }

    @Transactional
    public CustomerResponse verify(UUID customerId, UUID employeeUserId) {
        Customer c = find(customerId);
        c.setVerificationStatus(VerificationStatus.VERIFIED);
        audit.log("CUSTOMER_VERIFIED", employeeUserId, c.getId(), c.getId());
        return CustomerResponse.from(c);
    }

    @Transactional
    public CustomerResponse updateFinancial(UUID customerId, FinancialProfileRequest req, UUID employeeUserId) {
        Customer c = find(customerId);
        c.setMonthlyIncome(req.monthlyIncome());
        c.setEmploymentStatus(req.employmentStatus());
        audit.log("CUSTOMER_FINANCIAL_UPDATED", employeeUserId, c.getId(), c.getId(),
                Map.of("employmentStatus", req.employmentStatus().name()));
        return CustomerResponse.from(c);
    }

    @Transactional
    public CustomerResponse changeStatus(UUID customerId, CustomerStatus status, UUID employeeUserId) {
        Customer c = find(customerId);
        CustomerStatus old = c.getStatus();
        c.setStatus(status);
        audit.log("CUSTOMER_STATUS_CHANGED", employeeUserId, c.getId(), c.getId(),
                Map.of("oldStatus", old.name(), "newStatus", status.name()));
        return CustomerResponse.from(c);
    }

    private Customer find(UUID id) {
        return repository.findById(id)
                .orElseThrow(() -> BusinessException.notFound("CUSTOMER_NOT_FOUND", "Клиент не найден"));
    }
}

package md.mono_bank.credit.service;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.common.Annuity;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.Caller;
import md.mono_bank.common.CommitResult;
import md.mono_bank.credit.dto.ApplicationResponse;
import md.mono_bank.credit.dto.ApplyRequest;
import md.mono_bank.credit.dto.LoanDetailsResponse;
import md.mono_bank.credit.dto.LoanResponse;
import md.mono_bank.credit.dto.ProductRequest;
import md.mono_bank.credit.dto.ProductResponse;
import md.mono_bank.credit.dto.RepaymentResponse;
import md.mono_bank.credit.dto.ScheduleResponse;
import md.mono_bank.credit.entity.ApplicationStatus;
import md.mono_bank.credit.entity.CreditApplication;
import md.mono_bank.credit.entity.CreditProduct;
import md.mono_bank.credit.entity.Loan;
import md.mono_bank.credit.entity.LoanStatus;
import md.mono_bank.credit.entity.Repayment;
import md.mono_bank.credit.entity.RepaymentSchedule;
import md.mono_bank.credit.entity.RepaymentStatus;
import md.mono_bank.credit.repository.CreditApplicationRepository;
import md.mono_bank.credit.repository.CreditProductRepository;
import md.mono_bank.credit.repository.LoanRepository;
import md.mono_bank.credit.repository.RepaymentRepository;
import md.mono_bank.credit.repository.RepaymentScheduleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Owns short Credit transactions; never calls neighboring services. */
@Service
public class CreditTransactions {
    private final CreditProductRepository products;
    private final CreditApplicationRepository applications;
    private final LoanRepository loans;
    private final RepaymentScheduleRepository schedules;
    private final RepaymentRepository repayments;
    private final Clock clock;

    public CreditTransactions(CreditProductRepository products, CreditApplicationRepository applications,
            LoanRepository loans, RepaymentScheduleRepository schedules, RepaymentRepository repayments,
            Clock clock) {
        this.products = products;
        this.applications = applications;
        this.loans = loans;
        this.schedules = schedules;
        this.repayments = repayments;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<ProductResponse> products() {
        return products.findAllByOrderByCodeAsc().stream().map(ProductResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public ProductResponse product(UUID productId) {
        return ProductResponse.from(products.findById(productId).orElseThrow(ApiException::notFound));
    }

    @Transactional
    public ProductResponse saveProduct(UUID productId, ProductRequest request) {
        if (request.maxAmount().compareTo(request.minAmount()) < 0 || request.maxTerm() < request.minTerm()) {
            throw new IllegalArgumentException("Invalid product bounds");
        }
        CreditProduct product = productId == null ? new CreditProduct()
                : products.findById(productId).orElseThrow(ApiException::notFound);
        product.setCode(request.code());
        product.setName(request.name());
        product.setAnnualRate(request.annualRate());
        product.setMinAmount(request.minAmount());
        product.setMaxAmount(request.maxAmount());
        product.setMinTerm(request.minTerm());
        product.setMaxTerm(request.maxTerm());
        product.setActive(request.active());
        return ProductResponse.from(products.saveAndFlush(product));
    }

    @Transactional
    public void ensureCanApply(UUID customerId) {
        lockCustomer(customerId);
        requireNoActiveLoan(customerId);
        requireNoOpenApplication(customerId);
    }

    @Transactional
    public ApplicationResponse createApplication(UUID customerId, ProductResponse product,
            ApplyRequest request, ApiException refusal) {
        lockCustomer(customerId);
        requireNoActiveLoan(customerId);
        requireNoOpenApplication(customerId);
        CreditApplication application = new CreditApplication();
        application.setCustomerId(customerId);
        application.setProduct(products.getReferenceById(product.id()));
        application.setAccountId(request.accountId());
        application.setAmount(request.amount());
        application.setTermMonths(request.termMonths());
        application.setAnnualRate(product.annualRate());
        application.setProductName(product.name());
        application.setCreatedAt(clock.instant());
        application.setStatus(refusal == null ? ApplicationStatus.UNDER_REVIEW : ApplicationStatus.REJECTED);
        if (refusal != null) {
            application.setRejectionReason(refusal.code());
            application.setErrorStatus(refusal.status());
            application.setErrorMessage(refusal.getMessage());
        }
        return ApplicationResponse.from(applications.saveAndFlush(application));
    }

    @Transactional(readOnly = true)
    public ApplicationResponse application(UUID applicationId) {
        return ApplicationResponse.from(requiredApplication(applicationId));
    }

    @Transactional(readOnly = true)
    public List<ApplicationResponse> applications(UUID customerId) {
        List<CreditApplication> records = customerId == null
                ? applications.findAllByOrderByCreatedAtDesc()
                : applications.findByCustomerIdOrderByCreatedAtDesc(customerId);
        return records.stream().map(ApplicationResponse::from).toList();
    }

    @Transactional
    public ApplicationResponse rejectApplication(ApplicationResponse snapshot, String reason) {
        lockCustomer(snapshot.customerId());
        CreditApplication application = lockedApplication(snapshot.id());
        if (application.getStatus() != ApplicationStatus.UNDER_REVIEW) {
            throw ApiException.conflict("APPLICATION_NOT_UNDER_REVIEW");
        }
        application.setStatus(ApplicationStatus.REJECTED);
        application.setRejectionReason("APPLICATION_REJECTED");
        application.setErrorStatus(422);
        application.setErrorMessage(reason);
        return ApplicationResponse.from(applications.saveAndFlush(application));
    }

    @Transactional
    public ApplicationResponse prepareApproval(ApplicationResponse snapshot, ApiException admissionFailure) {
        lockCustomer(snapshot.customerId());
        CreditApplication application = lockedApplication(snapshot.id());
        if (application.getStatus() != ApplicationStatus.UNDER_REVIEW) {
            return ApplicationResponse.from(application);
        }
        requireNoActiveLoan(application.getCustomerId());
        // Check the complete rounded schedule before any money can move.
        if (admissionFailure == null) {
            try {
                Annuity.schedule(application.getAmount(), application.getAnnualRate(),
                        application.getTermMonths(), LocalDate.now(clock));
            } catch (IllegalArgumentException exception) {
                admissionFailure = ApiException.rule("INVALID_LOAN_SCHEDULE");
            }
        }
        if (admissionFailure != null) {
            if (admissionFailure.status() != 422) {
                throw admissionFailure;
            }
            application.setStatus(ApplicationStatus.REJECTED);
            application.setRejectionReason(admissionFailure.code());
            application.setErrorStatus(admissionFailure.status());
            application.setErrorMessage(admissionFailure.getMessage());
        } else {
            application.setStatus(ApplicationStatus.DISBURSING);
            application.setDisbursementOperationId(UUID.randomUUID());
            application.setDisbursementStartedAt(clock.instant());
        }
        // Key, account, customer, amount, rate, term and schedule anchor commit together.
        return ApplicationResponse.from(applications.saveAndFlush(application));
    }

    @Transactional
    public ApplicationResponse rejectDisbursement(ApplicationResponse snapshot, ApiException refusal) {
        lockCustomer(snapshot.customerId());
        CreditApplication application = lockedApplication(snapshot.id());
        if (application.getStatus() == ApplicationStatus.DISBURSING) {
            application.setStatus(ApplicationStatus.DISBURSEMENT_FAILED);
            application.setRejectionReason(refusal.code());
            application.setErrorStatus(refusal.status());
            application.setErrorMessage(refusal.getMessage());
            applications.saveAndFlush(application);
        }
        return ApplicationResponse.from(application);
    }

    @Transactional
    public CommitResult<LoanResponse> completeApproval(ApplicationResponse snapshot, UUID transactionId) {
        lockCustomer(snapshot.customerId());
        CreditApplication application = lockedApplication(snapshot.id());
        if (application.getStatus() == ApplicationStatus.APPROVED) {
            return new CommitResult<>(LoanResponse.from(requiredLoanForApplication(application.getId())), false);
        }
        if (application.getStatus() != ApplicationStatus.DISBURSING) {
            throw ApiException.conflict("APPLICATION_NOT_DISBURSING");
        }
        requireNoActiveLoan(application.getCustomerId());
        LocalDate started = LocalDate.ofInstant(application.getDisbursementStartedAt(), clock.getZone());
        List<Annuity.Installment> plan = Annuity.schedule(application.getAmount(),
                application.getAnnualRate(), application.getTermMonths(), started);
        BigDecimal debt = plan.stream().map(Annuity.Installment::total)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        Loan loan = new Loan();
        loan.setApplication(application);
        loan.setCustomerId(application.getCustomerId());
        loan.setAccountId(application.getAccountId());
        loan.setPrincipal(application.getAmount());
        loan.setAnnualRate(application.getAnnualRate());
        loan.setTermMonths(application.getTermMonths());
        loan.setMonthlyPayment(Annuity.payment(application.getAmount(),
                application.getAnnualRate(), application.getTermMonths()));
        loan.setRemainingDebt(debt);
        loan.setStatus(LoanStatus.ACTIVE);
        loan.setDisbursementTransactionId(transactionId);
        loan.setStartedAt(application.getDisbursementStartedAt());
        loan = loans.saveAndFlush(loan);

        List<RepaymentSchedule> rows = new ArrayList<>();
        for (Annuity.Installment installment : plan) {
            RepaymentSchedule row = new RepaymentSchedule();
            row.setLoan(loan);
            row.setNumber(installment.number());
            row.setDueDate(installment.dueDate());
            row.setPrincipalPart(installment.principalPart());
            row.setInterestPart(installment.interestPart());
            row.setTotal(installment.total());
            row.setPaid(false);
            rows.add(row);
        }
        schedules.saveAll(rows);
        application.setStatus(ApplicationStatus.APPROVED);
        // Flush includes schedule rows. A failure rolls the entire local completion back.
        applications.saveAndFlush(application);
        return new CommitResult<>(LoanResponse.from(loan), true);
    }

    @Transactional(readOnly = true)
    public LoanResponse loanForApplication(UUID applicationId) {
        return LoanResponse.from(requiredLoanForApplication(applicationId));
    }

    @Transactional(readOnly = true)
    public List<LoanResponse> loans(UUID customerId) {
        return loans.findByCustomerIdOrderByStartedAtDesc(customerId).stream().map(LoanResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<ScheduleResponse> schedule(UUID loanId, UUID customerId) {
        requireOwnedLoan(loanId, customerId);
        return schedules.findByLoanIdOrderByNumberAsc(loanId).stream().map(ScheduleResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public List<RepaymentResponse> repayments(UUID loanId, UUID customerId) {
        requireOwnedLoan(loanId, customerId);
        return repayments.findByLoanIdOrderByCreatedAtDesc(loanId).stream().map(RepaymentResponse::from).toList();
    }

    @Transactional(readOnly = true)
    public Optional<RepaymentResponse> repayment(UUID operationId) {
        return repayments.findByOperationId(operationId).map(RepaymentResponse::from);
    }

    @Transactional
    public RepaymentResponse prepareRepayment(UUID customerId, UUID loanId, UUID operationId, UUID sourceAccountId) {
        lockCustomer(customerId);
        Optional<Repayment> existing = repayments.findByOperationId(operationId);
        if (existing.isPresent()) {
            return RepaymentResponse.from(existing.get());
        }
        Loan loan = loans.findLockedById(loanId).orElseThrow(ApiException::notFound);
        Caller.owner(loan.getCustomerId(), customerId);
        if (loan.getStatus() != LoanStatus.ACTIVE) {
            throw ApiException.rule("LOAN_NOT_ACTIVE");
        }
        if (repayments.existsByLoanIdAndStatus(loanId, RepaymentStatus.PROCESSING)) {
            throw ApiException.conflict("REPAYMENT_IN_PROGRESS");
        }
        RepaymentSchedule row = schedules.findFirstByLoanIdAndPaidFalseOrderByNumberAsc(loanId)
                .orElseThrow(ApiException::notFound);
        Repayment repayment = new Repayment();
        repayment.setLoan(loan);
        repayment.setSchedule(row);
        repayment.setCustomerId(customerId);
        repayment.setOperationId(operationId);
        repayment.setSourceAccountId(sourceAccountId);
        repayment.setAmount(row.getTotal());
        repayment.setStatus(RepaymentStatus.PROCESSING);
        repayment.setCreatedAt(clock.instant());
        // The partial unique indexes additionally reserve this installment and this loan.
        return RepaymentResponse.from(repayments.saveAndFlush(repayment));
    }

    @Transactional
    public RepaymentResponse rejectRepayment(RepaymentResponse snapshot, ApiException refusal) {
        lockCustomer(snapshot.customerId());
        Repayment repayment = repayments.findLockedByOperationId(snapshot.operationId())
                .orElseThrow(ApiException::notFound);
        if (repayment.getStatus() == RepaymentStatus.PROCESSING) {
            repayment.setStatus(RepaymentStatus.REJECTED);
            repayment.setErrorStatus(refusal.status());
            repayment.setRejectReason(refusal.code());
            repayment.setErrorMessage(refusal.getMessage());
            repayments.saveAndFlush(repayment);
        }
        return RepaymentResponse.from(repayment);
    }

    @Transactional
    public CommitResult<RepaymentResponse> completeRepayment(RepaymentResponse snapshot, UUID transactionId) {
        lockCustomer(snapshot.customerId());
        Repayment repayment = repayments.findLockedByOperationId(snapshot.operationId())
                .orElseThrow(ApiException::notFound);
        if (repayment.getStatus() != RepaymentStatus.PROCESSING) {
            return new CommitResult<>(RepaymentResponse.from(repayment), false);
        }
        RepaymentSchedule row = repayment.getSchedule();
        if (row.isPaid()) {
            throw ApiException.conflict("INSTALLMENT_ALREADY_PAID");
        }
        row.setPaid(true);
        // Explicit flush makes the following aggregate see this installment as paid.
        schedules.saveAndFlush(row);
        Loan loan = repayment.getLoan();
        BigDecimal debt = schedules.remainingDebt(loan.getId());
        loan.setRemainingDebt(debt);
        loan.setStatus(debt.signum() == 0 ? LoanStatus.REPAID : LoanStatus.ACTIVE);
        repayment.setStatus(RepaymentStatus.COMPLETED);
        repayment.setTransactionId(transactionId);
        loans.save(loan);
        repayments.saveAndFlush(repayment);
        return new CommitResult<>(RepaymentResponse.from(repayment), true);
    }

    @Transactional(readOnly = true)
    public LoanDetailsResponse details(UUID loanId) {
        Loan loan = loans.findById(loanId).orElseThrow(ApiException::notFound);
        return new LoanDetailsResponse(loan.getId(), loan.getCustomerId(), loan.getAccountId(),
                loan.getApplication().getProductName(), loan.getPrincipal(), loan.getAnnualRate(),
                loan.getTermMonths(), loan.getMonthlyPayment(), loan.getRemainingDebt(), loan.getStatus().name(),
                loan.getStartedAt(), schedules.findByLoanIdOrderByNumberAsc(loanId).stream()
                        .map(ScheduleResponse::from).toList());
    }

    private void lockCustomer(UUID customerId) {
        applications.lockCustomer(customerId);
    }

    private void requireNoActiveLoan(UUID customerId) {
        if (loans.existsByCustomerIdAndStatus(customerId, LoanStatus.ACTIVE)) {
            throw ApiException.conflict("ACTIVE_LOAN_EXISTS");
        }
    }

    private void requireNoOpenApplication(UUID customerId) {
        if (applications.existsByCustomerIdAndStatusIn(customerId,
                List.of(ApplicationStatus.UNDER_REVIEW, ApplicationStatus.DISBURSING))) {
            throw ApiException.conflict("APPLICATION_ALREADY_OPEN");
        }
    }

    private CreditApplication requiredApplication(UUID applicationId) {
        return applications.findById(applicationId).orElseThrow(ApiException::notFound);
    }

    private CreditApplication lockedApplication(UUID applicationId) {
        return applications.findLockedById(applicationId).orElseThrow(ApiException::notFound);
    }

    private Loan requiredLoanForApplication(UUID applicationId) {
        return loans.findByApplicationId(applicationId).orElseThrow(ApiException::notFound);
    }

    private void requireOwnedLoan(UUID loanId, UUID customerId) {
        Loan loan = loans.findById(loanId).orElseThrow(ApiException::notFound);
        if (customerId != null) {
            Caller.owner(loan.getCustomerId(), customerId);
        }
    }
}

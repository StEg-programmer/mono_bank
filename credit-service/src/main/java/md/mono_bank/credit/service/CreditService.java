package md.mono_bank.credit.service;

import java.util.List;
import java.util.Map;
import java.util.UUID;
import md.mono_bank.common.ApiException;
import md.mono_bank.common.Caller;
import md.mono_bank.common.CommitResult;
import md.mono_bank.common.Events;
import md.mono_bank.common.dto.AccountOperationRequest;
import md.mono_bank.credit.client.AccountClient;
import md.mono_bank.credit.client.LimitClient;
import md.mono_bank.credit.client.ValidationClient;
import md.mono_bank.credit.dto.AccountInfo;
import md.mono_bank.credit.dto.ApplicationResponse;
import md.mono_bank.credit.dto.ApplyRequest;
import md.mono_bank.credit.dto.CreditAdmissionRequest;
import md.mono_bank.credit.dto.LimitCheckRequest;
import md.mono_bank.credit.dto.LimitCheckResponse;
import md.mono_bank.credit.dto.LoanDetailsResponse;
import md.mono_bank.credit.dto.LoanResponse;
import md.mono_bank.credit.dto.ProductRequest;
import md.mono_bank.credit.dto.ProductResponse;
import md.mono_bank.credit.dto.RepaymentResponse;
import md.mono_bank.credit.dto.ScheduleResponse;
import md.mono_bank.credit.entity.ApplicationStatus;
import md.mono_bank.credit.entity.RepaymentStatus;
import org.springframework.dao.DataAccessException;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.stereotype.Service;

/** HTTP orchestration deliberately has no database transaction. */
@Service
public class CreditService {
    private final CreditTransactions transactions;
    private final AccountClient accounts;
    private final LimitClient limits;
    private final ValidationClient validation;
    private final Events events;

    public CreditService(CreditTransactions transactions, AccountClient accounts, LimitClient limits,
            ValidationClient validation, Events events) {
        this.transactions = transactions;
        this.accounts = accounts;
        this.limits = limits;
        this.validation = validation;
        this.events = events;
    }

    public List<ProductResponse> products() {
        return transactions.products();
    }

    public ProductResponse saveProduct(UUID productId, ProductRequest request, UUID userId) {
        ProductResponse product;
        try {
            product = transactions.saveProduct(productId, request);
        } catch (DataIntegrityViolationException exception) {
            throw ApiException.conflict("PRODUCT_CODE_EXISTS");
        }
        events.audit(userId, null, "CREDIT_PRODUCT_UPDATED", product.id(),
                Map.of("annualRate", product.annualRate(), "active", product.active()));
        return product;
    }

    public ApplicationResponse apply(UUID customerId, ApplyRequest request, UUID userId) {
        transactions.ensureCanApply(customerId);
        ProductResponse product = transactions.product(request.productId());
        if (!product.active()) {
            throw ApiException.rule("PRODUCT_INACTIVE");
        }
        if (request.amount().compareTo(product.minAmount()) < 0
                || request.amount().compareTo(product.maxAmount()) > 0
                || request.termMonths() < product.minTerm() || request.termMonths() > product.maxTerm()) {
            throw ApiException.rule("PRODUCT_BOUNDS");
        }
        ApiException refusal = null;
        try {
            checkEligibility(customerId, request.accountId(),
                    new LimitCheckRequest(customerId, request.amount(), request.termMonths(), product.annualRate()));
        } catch (ApiException exception) {
            if (exception.status() != 422) {
                throw exception;
            }
            refusal = exception;
        }
        ApplicationResponse application = transactions.createApplication(customerId, product, request, refusal);
        events.audit(userId, customerId, "CREDIT_APPLICATION_CREATED", application.id(),
                Map.of("amount", application.amount(), "currency", "MDL", "status", application.status().name()));
        return application;
    }

    public List<ApplicationResponse> applications(UUID customerId) {
        return transactions.applications(customerId);
    }

    public ApplicationResponse reject(UUID applicationId, String reason, UUID userId) {
        ApplicationResponse snapshot = transactions.application(applicationId);
        ApplicationResponse application = transactions.rejectApplication(snapshot, reason);
        events.audit(userId, snapshot.customerId(), "CREDIT_APPLICATION_REJECTED", applicationId,
                Map.of("status", application.status().name()));
        return application;
    }

    public LoanResponse approve(UUID applicationId, UUID userId) {
        ApplicationResponse snapshot = transactions.application(applicationId);
        ApiException admissionFailure = null;
        if (snapshot.status() == ApplicationStatus.UNDER_REVIEW) {
            try {
                checkEligibility(snapshot.customerId(), snapshot.accountId(),
                        new LimitCheckRequest(snapshot.customerId(), snapshot.amount(),
                                snapshot.termMonths(), snapshot.annualRate()));
            } catch (ApiException exception) {
                admissionFailure = exception;
            }
        }
        ApplicationResponse application = transactions.prepareApproval(snapshot, admissionFailure);
        if (application.status() == ApplicationStatus.APPROVED) {
            return transactions.loanForApplication(applicationId);
        }
        if (application.status() == ApplicationStatus.REJECTED) {
            throw ApiException.conflict("APPLICATION_REJECTED");
        }
        if (application.status() == ApplicationStatus.DISBURSEMENT_FAILED) {
            throw new ApiException(application.errorStatus(), application.rejectionReason(), application.errorMessage());
        }
        if (application.status() != ApplicationStatus.DISBURSING) {
            throw ApiException.conflict("APPLICATION_STATUS");
        }
        UUID transactionId;
        try {
            transactionId = accounts.execute(new AccountOperationRequest(application.disbursementOperationId(),
                    "LOAN_DISBURSEMENT", application.customerId(), application.accountId(), application.amount()));
        } catch (ApiException exception) {
            if (!exception.isDefinitiveMoneyRefusal()) {
                throw exception;
            }
            ApplicationResponse terminal = transactions.rejectDisbursement(application, exception);
            if (terminal.status() == ApplicationStatus.APPROVED) {
                return transactions.loanForApplication(applicationId);
            }
            throw new ApiException(terminal.errorStatus(), terminal.rejectionReason(), terminal.errorMessage());
        }
        CommitResult<LoanResponse> completed;
        try {
            completed = transactions.completeApproval(application, transactionId);
        } catch (DataAccessException exception) {
            throw ApiException.unknown();
        }
        if (completed.changed()) {
            events.emit(userId, application.customerId(), "LOAN_APPROVED", "Кредит одобрен",
                    "Кредит " + application.amount() + " MDL выдан", "LOAN_APPROVED", completed.value().id(),
                    Map.of("amount", application.amount(), "currency", "MDL", "status", completed.value().status().name()));
        }
        return completed.value();
    }

    public List<LoanResponse> loans(UUID customerId) {
        return transactions.loans(customerId);
    }

    public List<ScheduleResponse> schedule(UUID loanId, UUID customerId) {
        return transactions.schedule(loanId, customerId);
    }

    public List<RepaymentResponse> repayments(UUID loanId, UUID customerId) {
        return transactions.repayments(loanId, customerId);
    }

    public RepaymentResponse repay(UUID customerId, UUID loanId, UUID operationId, UUID sourceAccountId, UUID userId) {
        RepaymentResponse existing = transactions.repayment(operationId).orElse(null);
        if (existing != null) {
            return finish(original(existing, customerId, loanId, sourceAccountId), userId);
        }
        RepaymentResponse prepared;
        try {
            prepared = transactions.prepareRepayment(customerId, loanId, operationId, sourceAccountId);
        } catch (DataIntegrityViolationException exception) {
            // A key collision from another customer is examined only after the failed transaction rolled back.
            prepared = transactions.repayment(operationId).orElseThrow(() -> exception);
        }
        return finish(original(prepared, customerId, loanId, sourceAccountId), userId);
    }

    public LoanDetailsResponse details(UUID loanId) {
        return transactions.details(loanId);
    }

    private void checkEligibility(UUID customerId, UUID accountId, LimitCheckRequest request) {
        AccountInfo account = accounts.get(accountId);
        Caller.owner(account.customerId(), customerId);
        if (!"ACTIVE".equals(account.status())) {
            throw ApiException.rule("ACCOUNT_BLOCKED");
        }
        LimitCheckResponse limit = limits.check(request);
        validation.requireAllowed(new CreditAdmissionRequest(customerId, account.currency(),
                true, limit.allowed(), limit.reasons()));
    }

    private RepaymentResponse original(RepaymentResponse repayment, UUID customerId,
            UUID loanId, UUID sourceAccountId) {
        Caller.owner(repayment.customerId(), customerId);
        if (!repayment.loanId().equals(loanId) || !repayment.sourceAccountId().equals(sourceAccountId)) {
            throw ApiException.conflict("IDEMPOTENCY_CONFLICT");
        }
        return repayment;
    }

    private RepaymentResponse outcome(RepaymentResponse repayment) {
        if (repayment.status() == RepaymentStatus.REJECTED) {
            throw new ApiException(repayment.errorStatus(), repayment.rejectReason(), repayment.errorMessage());
        }
        return repayment;
    }

    private RepaymentResponse finish(RepaymentResponse repayment, UUID userId) {
        if (repayment.status() != RepaymentStatus.PROCESSING) {
            return outcome(repayment);
        }
        UUID transactionId;
        try {
            transactionId = accounts.execute(new AccountOperationRequest(repayment.operationId(),
                    "LOAN_REPAYMENT", repayment.customerId(), repayment.sourceAccountId(), repayment.amount()));
        } catch (ApiException exception) {
            if (!exception.isDefinitiveMoneyRefusal()) {
                throw exception;
            }
            return outcome(transactions.rejectRepayment(repayment, exception));
        }
        CommitResult<RepaymentResponse> completed;
        try {
            completed = transactions.completeRepayment(repayment, transactionId);
        } catch (DataAccessException exception) {
            throw ApiException.unknown();
        }
        if (completed.changed()) {
            events.emit(userId, repayment.customerId(), "LOAN_REPAID", "Платёж по кредиту",
                    "Оплачен платёж " + repayment.amount() + " MDL", "LOAN_REPAID", repayment.loanId(),
                    Map.of("amount", repayment.amount(), "currency", "MDL", "status", completed.value().status().name()));
        }
        return outcome(completed.value());
    }
}

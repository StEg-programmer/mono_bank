package md.mono_bank.document.service;

import md.mono_bank.document.dto.AccountInfoResponse;
import md.mono_bank.document.dto.AccountStatementResponse;
import md.mono_bank.document.dto.CustomerNameResponse;
import md.mono_bank.document.dto.LoanDetailsResponse;
import md.mono_bank.document.entity.AccountSnapshot;
import md.mono_bank.document.entity.CustomerSnapshot;
import md.mono_bank.document.entity.DocumentData;
import md.mono_bank.document.entity.LoanSnapshot;
import md.mono_bank.document.entity.ScheduleEntry;
import md.mono_bank.document.entity.StatementEntry;
import md.mono_bank.document.entity.StatementSnapshot;

/** Keeps persisted PDF snapshots independent of neighboring services' HTTP DTOs. */
public final class DocumentSnapshots {
    private DocumentSnapshots() {
    }

    public static DocumentData statement(CustomerNameResponse customer, AccountInfoResponse account,
            AccountStatementResponse statement) {
        var entries = statement.transactions().stream().map(entry -> new StatementEntry(
                entry.createdAt(), entry.type(), entry.amount(), entry.currency(), entry.description())).toList();
        return new DocumentData(new CustomerSnapshot(customer.firstName(), customer.lastName()),
                new AccountSnapshot(account.accountNumber(), account.currency()),
                new StatementSnapshot(statement.openingBalance(), statement.closingBalance(), entries), null);
    }

    public static DocumentData agreement(CustomerNameResponse customer, LoanDetailsResponse loan) {
        var schedule = loan.schedule().stream().map(row -> new ScheduleEntry(row.number(), row.dueDate(),
                row.principalPart(), row.interestPart(), row.total(), row.paid())).toList();
        var snapshot = new LoanSnapshot(loan.productName(), loan.principal(), loan.annualRate(),
                loan.termMonths(), loan.monthlyPayment(), loan.startedAt(), schedule);
        return new DocumentData(new CustomerSnapshot(customer.firstName(), customer.lastName()), null, null, snapshot);
    }
}

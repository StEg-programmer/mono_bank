package md.mono_bank.document.entity;



public record DocumentData(
        CustomerSnapshot customer,
        AccountSnapshot account,
        StatementSnapshot statement,
        LoanSnapshot loan) {
}

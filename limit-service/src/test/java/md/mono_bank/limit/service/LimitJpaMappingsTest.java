package md.mono_bank.limit.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfSystemProperty;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.NONE)
@EnabledIfSystemProperty(named = "minibank.db.tests", matches = "true")
class LimitJpaMappingsTest {
    @Autowired
    private LimitTransactions transactions;

    @Test
    void flywaySchemaValidatesAndRequiredCurrenciesAreReadableThroughJpa() {
        assertThat(transactions.operations()).extracting(limit -> limit.currency())
                .contains("MDL", "EUR", "USD");
        assertThat(transactions.policy().maxAge()).isGreaterThanOrEqualTo(transactions.policy().minAge());
    }
}

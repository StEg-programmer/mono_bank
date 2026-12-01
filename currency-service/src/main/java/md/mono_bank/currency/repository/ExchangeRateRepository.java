package md.mono_bank.currency.repository;

import md.mono_bank.currency.entity.ExchangeRate;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface ExchangeRateRepository extends JpaRepository<ExchangeRate, UUID> {

    /** Самый свежий курс пары. Spring сам строит SQL по имени метода. */
    Optional<ExchangeRate> findTopByBaseCurrencyAndQuoteCurrencyOrderByCreatedAtDesc(String base, String quote);
}

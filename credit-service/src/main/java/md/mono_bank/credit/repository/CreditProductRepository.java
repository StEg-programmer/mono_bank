package md.mono_bank.credit.repository;

import java.util.List;
import java.util.UUID;
import md.mono_bank.credit.entity.CreditProduct;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditProductRepository extends JpaRepository<CreditProduct, UUID> {
    List<CreditProduct> findAllByOrderByCodeAsc();
}

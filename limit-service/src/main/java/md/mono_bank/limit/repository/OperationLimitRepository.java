package md.mono_bank.limit.repository;

import java.util.List;
import md.mono_bank.limit.entity.OperationLimit;
import org.springframework.data.jpa.repository.JpaRepository;

public interface OperationLimitRepository extends JpaRepository<OperationLimit, String> {
    List<OperationLimit> findAllByOrderByCurrencyAsc();
}

package md.mono_bank.limit.repository;

import md.mono_bank.limit.entity.CreditPolicy;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CreditPolicyRepository extends JpaRepository<CreditPolicy, Integer> {
}

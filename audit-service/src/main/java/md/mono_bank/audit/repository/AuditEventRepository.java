package md.mono_bank.audit.repository;

import md.mono_bank.audit.entity.AuditEvent;
import org.springframework.data.mongodb.repository.MongoRepository;

public interface AuditEventRepository extends MongoRepository<AuditEvent, String> {
}

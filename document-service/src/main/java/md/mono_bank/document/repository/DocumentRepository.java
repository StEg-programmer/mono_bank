package md.mono_bank.document.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.document.entity.BankDocument;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Repository;

@Repository
public class DocumentRepository {
    private final MongoTemplate mongo;

    public DocumentRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public BankDocument insert(BankDocument document) {
        return mongo.insert(document);
    }

    public List<BankDocument> findByCustomerId(UUID customerId) {
        Query query = Query.query(Criteria.where("customerId").is(customerId))
                .with(Sort.by(Sort.Direction.DESC, "createdAt"));
        return mongo.find(query, BankDocument.class);
    }

    public Optional<BankDocument> findForRead(UUID documentId, UUID customerId) {
        Query query = Query.query(Criteria.where("_id").is(documentId));
        if (customerId != null) {
            query.addCriteria(Criteria.where("customerId").is(customerId));
        }
        return Optional.ofNullable(mongo.findOne(query, BankDocument.class));
    }
}

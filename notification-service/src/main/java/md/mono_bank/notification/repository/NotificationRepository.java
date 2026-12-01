package md.mono_bank.notification.repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;
import md.mono_bank.notification.entity.EmailStatus;
import md.mono_bank.notification.entity.Notification;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

@Repository
public class NotificationRepository {
    private final MongoTemplate mongo;

    public NotificationRepository(MongoTemplate mongo) {
        this.mongo = mongo;
    }

    public Notification insert(Notification notification) {
        return mongo.insert(notification);
    }

    public List<Notification> findByCustomerId(UUID customerId) {
        return mongo.find(Query.query(Criteria.where("customerId").is(customerId))
                .with(Sort.by(Sort.Direction.DESC, "createdAt", "_id")), Notification.class);
    }

    public Optional<Notification> markRead(UUID id, UUID customerId) {
        // Ownership and update are one operation; repeated marking is harmless.
        Query query = Query.query(Criteria.where("_id").is(id).and("customerId").is(customerId));
        return Optional.ofNullable(mongo.findAndModify(query, new Update().set("read", true),
                FindAndModifyOptions.options().returnNew(true), Notification.class));
    }

    public void updateEmailStatus(UUID id, EmailStatus status) {
        // Do not save an old document snapshot: that could overwrite a concurrent read=true.
        mongo.updateFirst(Query.query(Criteria.where("_id").is(id)),
                new Update().set("emailStatus", status), Notification.class);
    }
}

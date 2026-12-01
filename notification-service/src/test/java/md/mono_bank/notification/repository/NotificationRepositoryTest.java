package md.mono_bank.notification.repository;

import java.time.Instant;
import java.util.UUID;
import md.mono_bank.notification.entity.*;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;

import static org.assertj.core.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class NotificationRepositoryTest {
    @Mock MongoTemplate mongo;
    NotificationRepository repository;
    final UUID owner = UUID.randomUUID();
    final UUID id = UUID.randomUUID();

    @BeforeEach
    void setUp() {
        repository = new NotificationRepository(mongo);
    }

    @Test
    void listQueryFiltersOwnerAndOrdersNewestFirst() {
        repository.findByCustomerId(owner);
        var query = ArgumentCaptor.forClass(Query.class);
        verify(mongo).find(query.capture(), eq(Notification.class));
        assertThat(query.getValue().getQueryObject()).containsEntry("customerId", owner);
        assertThat(query.getValue().getSortObject()).containsEntry("createdAt", -1);
    }

    @Test
    void markReadAtomicallyMatchesOwnerAndDoesNotOverwriteEmailStatus() {
        var notification = new Notification(id, owner, NotificationType.WELCOME,
                "Title", "Text", true, EmailStatus.SENT, Instant.now());
        when(mongo.findAndModify(any(Query.class), any(Update.class),
                any(FindAndModifyOptions.class), eq(Notification.class))).thenReturn(notification);
        assertThat(repository.markRead(id, owner)).contains(notification);
        var query = ArgumentCaptor.forClass(Query.class);
        var update = ArgumentCaptor.forClass(Update.class);
        var options = ArgumentCaptor.forClass(FindAndModifyOptions.class);
        verify(mongo).findAndModify(query.capture(), update.capture(), options.capture(),
                eq(Notification.class));
        assertThat(query.getValue().getQueryObject()).containsEntry("_id", id)
                .containsEntry("customerId", owner);
        assertThat(update.getValue().getUpdateObject().toJson()).isEqualTo("{\"$set\": {\"read\": true}}");
        assertThat(options.getValue().isReturnNew()).isTrue();
    }

    @Test
    void missingOrForeignMatchIsEmpty() {
        assertThat(repository.markRead(id, owner)).isEmpty();
    }

    @Test
    void emailStatusUpdateCannotUndoReadFlag() {
        repository.updateEmailStatus(id, EmailStatus.FAILED);
        var query = ArgumentCaptor.forClass(Query.class);
        var update = ArgumentCaptor.forClass(Update.class);
        verify(mongo).updateFirst(query.capture(), update.capture(), eq(Notification.class));
        assertThat(query.getValue().getQueryObject()).containsEntry("_id", id);
        assertThat(update.getValue().getUpdateObject().get("$set"))
                .isEqualTo(new org.bson.Document("emailStatus", EmailStatus.FAILED));
    }
}

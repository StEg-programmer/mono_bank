package md.mono_bank.audit.service;

import md.mono_bank.audit.dto.AuditEventRequest;
import md.mono_bank.audit.dto.AuditEventResponse;
import md.mono_bank.audit.dto.PageResponse;
import md.mono_bank.audit.entity.AuditEvent;
import md.mono_bank.audit.repository.AuditEventRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

@Service
public class AuditService {

    private static final int MAX_DETAILS = 20;

    private final AuditEventRepository repository;
    private final MongoTemplate mongo;

    public AuditService(AuditEventRepository repository, MongoTemplate mongo) {
        this.repository = repository;
        this.mongo = mongo;
    }

    public String save(AuditEventRequest req) {
        AuditEvent event = new AuditEvent(req.serviceName(), req.action(), str(req.userId()),
                str(req.customerId()), str(req.resourceId()), safeDetails(req.details()));
        return repository.save(event).getId();
    }

    /** Поиск для сотрудника: фильтры необязательные, новые события сверху. */
    public PageResponse<AuditEventResponse> search(String action, UUID customerId, Instant from, Instant to,
                                                   int page, int size) {
        Query query = new Query();
        if (action != null && !action.isBlank()) {
            query.addCriteria(Criteria.where("action").is(action.trim()));
        }
        if (customerId != null) {
            query.addCriteria(Criteria.where("customerId").is(customerId.toString()));
        }
        if (from != null || to != null) {
            Criteria time = Criteria.where("timestamp");
            if (from != null) time = time.gte(from);   // from включительно
            if (to != null) time = time.lt(to);        // to не включительно
            query.addCriteria(time);
        }
        int safeSize = Math.min(Math.max(size, 1), 100);
        int safePage = Math.max(page, 0);
        long total = mongo.count(query, AuditEvent.class);
        query.with(PageRequest.of(safePage, safeSize, Sort.by(Sort.Direction.DESC, "timestamp")));
        var content = mongo.find(query, AuditEvent.class).stream().map(AuditEventResponse::from).toList();
        return new PageResponse<>(content, safePage, safeSize, total);
    }

    /** Подстраховка: пароли и токены в журнал не попадают, даже если их прислали по ошибке. */
    private static Map<String, Object> safeDetails(Map<String, Object> details) {
        Map<String, Object> result = new LinkedHashMap<>();
        if (details == null) {
            return result;
        }
        for (var entry : details.entrySet()) {
            String key = entry.getKey().toLowerCase();
            if (key.contains("password") || key.contains("token") || key.contains("secret")) {
                continue;
            }
            if (result.size() >= MAX_DETAILS) {
                break;
            }
            result.put(entry.getKey(), entry.getValue());
        }
        return result;
    }

    private static String str(UUID id) {
        return id == null ? null : id.toString();
    }
}

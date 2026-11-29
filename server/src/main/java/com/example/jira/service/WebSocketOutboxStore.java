package com.example.jira.service;

import com.example.jira.model.WebSocketOutboxEvent;
import org.bson.types.ObjectId;
import java.time.Duration;
import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import org.springframework.data.domain.Sort;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.FindAndModifyOptions;
import org.springframework.data.mongodb.core.index.Index;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Service;

@Service
public class WebSocketOutboxStore {

    public static final int MAX_ATTEMPTS = 12;
    private static final Duration CLAIM_DURATION = Duration.ofSeconds(30);
    private static final Duration PROCESSED_RETENTION = Duration.ofDays(7);
    private static final Duration DEAD_RETENTION = Duration.ofDays(30);
    private static final String PENDING = "PENDING";
    private static final String PROCESSING = "PROCESSING";
    private static final String PUBLISHED = "PUBLISHED";
    private static final String DEAD = "DEAD";

    private final MongoTemplate mongoTemplate;
    private volatile boolean indexesEnsured;

    public WebSocketOutboxStore(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public void enqueue(WebSocketOutboxEvent event) {
        mongoTemplate.insert(event);
    }

    public void initializeIndexes() {
        ensureIndexes();
    }

    public WebSocketOutboxEvent claimNext(Instant now, String workerId) {
        ensureIndexes();
        Query outstandingQuery = Query.query(Criteria.where("status").in(PENDING, PROCESSING))
                .with(Sort.by(Sort.Order.asc("createdAt"), Sort.Order.asc("_id")));
        List<WebSocketOutboxEvent> outstanding = mongoTemplate.find(
                outstandingQuery, WebSocketOutboxEvent.class);
        Set<String> consideredAggregates = new HashSet<>();
        for (WebSocketOutboxEvent candidate : outstanding) {
            if (candidate.getAggregateKey() == null
                    || !consideredAggregates.add(candidate.getAggregateKey())) {
                continue;
            }
            boolean readyPending = PENDING.equals(candidate.getStatus())
                    && candidate.getNextAttemptAt() != null
                    && !candidate.getNextAttemptAt().isAfter(now);
            boolean expiredClaim = PROCESSING.equals(candidate.getStatus())
                    && candidate.getLeaseUntil() != null
                    && !candidate.getLeaseUntil().isAfter(now);
            if (candidate.getAttempts() >= MAX_ATTEMPTS) {
                if (readyPending || expiredClaim) {
                    markExhausted(candidate, now);
                }
                continue;
            }
            if (!readyPending && !expiredClaim) {
                continue;
            }

            Criteria eligible = new Criteria().andOperator(
                    Criteria.where("_id").is(candidate.getObjectId()),
                    Criteria.where("attempts").lt(MAX_ATTEMPTS),
                    new Criteria().orOperator(
                            new Criteria().andOperator(
                                    Criteria.where("status").is(PENDING),
                                    Criteria.where("nextAttemptAt").lte(now)),
                            new Criteria().andOperator(
                                    Criteria.where("status").is(PROCESSING),
                                    Criteria.where("leaseUntil").lte(now))));
            Update update = new Update()
                    .set("status", PROCESSING)
                    .set("leaseOwner", workerId)
                    .set("leaseUntil", now.plus(CLAIM_DURATION))
                    .inc("attempts", 1);
            WebSocketOutboxEvent claimed = mongoTemplate.findAndModify(
                    Query.query(eligible),
                    update,
                    FindAndModifyOptions.options().returnNew(true),
                    WebSocketOutboxEvent.class);
            if (claimed != null) {
                return claimed;
            }
        }
        return null;
    }

    public boolean markPublished(ObjectId eventDocumentId, String workerId, Instant now) {
        var result = mongoTemplate.updateFirst(
                Query.query(new Criteria().andOperator(
                        Criteria.where("_id").is(eventDocumentId),
                        Criteria.where("status").is(PROCESSING),
                        Criteria.where("leaseOwner").is(workerId))),
                new Update().set("status", PUBLISHED)
                        .set("publishedAt", now)
                        .unset("leaseOwner")
                        .unset("leaseUntil")
                        .unset("lastFailureCode"),
                WebSocketOutboxEvent.class);
        return result.getModifiedCount() == 1;
    }

    public boolean recordFailure(
            WebSocketOutboxEvent event,
            String workerId,
            Instant now,
            String failureCode) {
        boolean exhausted = event.getAttempts() >= MAX_ATTEMPTS;
        Update update = new Update()
                .set("status", exhausted ? DEAD : PENDING)
                .set("lastFailureCode", failureCode)
                .unset("leaseOwner")
                .unset("leaseUntil");
        if (!exhausted) {
            long delaySeconds = Math.min(300, 1L << Math.min(event.getAttempts() - 1, 8));
            update.set("nextAttemptAt", now.plusSeconds(delaySeconds));
        }
        var result = mongoTemplate.updateFirst(
                Query.query(new Criteria().andOperator(
                        Criteria.where("_id").is(event.getObjectId()),
                        Criteria.where("status").is(PROCESSING),
                        Criteria.where("leaseOwner").is(workerId))),
                update,
                WebSocketOutboxEvent.class);
        return result.getModifiedCount() == 1;
    }

    public long cleanup(Instant now) {
        ensureIndexes();
        var publishedResult = mongoTemplate.remove(
                Query.query(new Criteria().andOperator(
                        Criteria.where("status").is(PUBLISHED),
                        Criteria.where("publishedAt").lte(now.minus(PROCESSED_RETENTION)))),
                WebSocketOutboxEvent.class);
        var deadResult = mongoTemplate.remove(
                Query.query(new Criteria().andOperator(
                        Criteria.where("status").is(DEAD),
                        Criteria.where("createdAt").lte(now.minus(DEAD_RETENTION)))),
                WebSocketOutboxEvent.class);
        return publishedResult.getDeletedCount() + deadResult.getDeletedCount();
    }

    private void ensureIndexes() {
        if (indexesEnsured) {
            return;
        }
        synchronized (this) {
            if (indexesEnsured) {
                return;
            }
            mongoTemplate.indexOps(WebSocketOutboxEvent.class)
                    .createIndex(new Index().on("eventId", Sort.Direction.ASC).unique());
            mongoTemplate.indexOps(WebSocketOutboxEvent.class)
                    .createIndex(new Index()
                            .on("aggregateKey", Sort.Direction.ASC)
                            .on("status", Sort.Direction.ASC)
                            .on("createdAt", Sort.Direction.ASC));
            mongoTemplate.indexOps(WebSocketOutboxEvent.class)
                    .createIndex(new Index()
                            .on("status", Sort.Direction.ASC)
                            .on("createdAt", Sort.Direction.ASC));
            mongoTemplate.indexOps(WebSocketOutboxEvent.class)
                    .createIndex(new Index()
                            .on("status", Sort.Direction.ASC)
                            .on("leaseUntil", Sort.Direction.ASC));
            indexesEnsured = true;
        }
    }

    private void markExhausted(WebSocketOutboxEvent event, Instant now) {
        mongoTemplate.updateFirst(
                Query.query(new Criteria().andOperator(
                        Criteria.where("_id").is(event.getObjectId()),
                        Criteria.where("attempts").gte(MAX_ATTEMPTS),
                        new Criteria().orOperator(
                                new Criteria().andOperator(
                                        Criteria.where("status").is(PENDING),
                                        Criteria.where("nextAttemptAt").lte(now)),
                                new Criteria().andOperator(
                                        Criteria.where("status").is(PROCESSING),
                                        Criteria.where("leaseUntil").lte(now))))),
                new Update().set("status", DEAD)
                        .set("lastFailureCode", "ATTEMPTS_EXHAUSTED")
                        .unset("leaseOwner")
                        .unset("leaseUntil"),
                WebSocketOutboxEvent.class);
    }
}

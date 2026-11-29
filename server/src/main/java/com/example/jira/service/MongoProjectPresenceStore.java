package com.example.jira.service;

import com.example.jira.model.ProjectPresenceLease;
import org.bson.Document;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.index.CompoundIndexDefinition;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.stereotype.Repository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;

@Repository
public class MongoProjectPresenceStore implements ProjectPresenceStore {

    private static final Instant INACTIVE_EXPIRY = Instant.EPOCH;
    private static final long CLOSED_RECORD_RETENTION_MILLIS = 86_400_000;

    private final MongoTemplate mongoTemplate;
    private volatile boolean indexesReady;

    public MongoProjectPresenceStore(MongoTemplate mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    public synchronized void ensureIndexes() {
        if (indexesReady) {
            return;
        }
        mongoTemplate.indexOps(ProjectPresenceLease.class).createIndex(
                new CompoundIndexDefinition(new Document("projectId", 1)
                        .append("active", 1).append("expiresAt", 1))
                        .named("presence_project_active_expiry"));
        mongoTemplate.indexOps(ProjectPresenceLease.class).createIndex(
                new CompoundIndexDefinition(new Document("sessionKey", 1)
                        .append("projectId", 1).append("active", 1))
                        .named("presence_session_project_active"));
        mongoTemplate.indexOps(ProjectPresenceLease.class).createIndex(
                new CompoundIndexDefinition(new Document("userId", 1)
                        .append("projectId", 1).append("active", 1))
                        .named("presence_user_project_active"));
        mongoTemplate.indexOps(ProjectPresenceLease.class).createIndex(
                new CompoundIndexDefinition(new Document("active", 1)
                        .append("updatedAt", 1))
                        .named("presence_active_updated"));
        indexesReady = true;
    }

    @Override
    public void register(
            String sessionId,
            String subscriptionId,
            String userId,
            String projectId,
            Instant tokenExpiresAt,
            Instant now) {
        ensureIndexes();
        String sessionKey = hash(sessionId);
        String subscriptionKey = hash(subscriptionId);
        String id = hash(sessionKey + ":" + subscriptionKey + ":" + projectId);

        Update update = new Update()
                .setOnInsert("sessionKey", sessionKey)
                .setOnInsert("subscriptionKey", subscriptionKey)
                .setOnInsert("userId", userId)
                .setOnInsert("projectId", projectId)
                .set("expiresAt", INACTIVE_EXPIRY)
                .set("tokenExpiresAt", tokenExpiresAt)
                .set("updatedAt", now)
                .set("active", true);
        mongoTemplate.upsert(Query.query(Criteria.where("_id").is(id)), update, ProjectPresenceLease.class);
    }

    @Override
    public boolean renew(
            String sessionId,
            String userId,
            String projectId,
            Instant now,
            Instant leaseExpiresAt) {
        ensureIndexes();
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("sessionKey").is(hash(sessionId)),
                Criteria.where("userId").is(userId),
                Criteria.where("projectId").is(projectId),
                Criteria.where("active").is(true),
                Criteria.where("tokenExpiresAt").gt(now)));
        Update update = new Update()
                .set("expiresAt", leaseExpiresAt)
                .set("updatedAt", now);
        return mongoTemplate.updateMulti(query, update, ProjectPresenceLease.class).getMatchedCount() > 0;
    }

    @Override
    public void deactivateSubscription(String sessionId, String subscriptionId, String projectId, Instant now) {
        ensureIndexes();
        String sessionKey = hash(sessionId);
        String subscriptionKey = hash(subscriptionId);
        String id = hash(sessionKey + ":" + subscriptionKey + ":" + projectId);
        deactivate(Query.query(new Criteria().andOperator(
                Criteria.where("_id").is(id),
                Criteria.where("active").is(true))), now, false);
    }

    @Override
    public void deactivateSession(String sessionId, Instant now) {
        ensureIndexes();
        deactivate(Query.query(new Criteria().andOperator(
                Criteria.where("sessionKey").is(hash(sessionId)),
                Criteria.where("active").is(true))), now, true);
    }

    @Override
    public void deactivateUserProject(String userId, String projectId, Instant now) {
        ensureIndexes();
        deactivate(Query.query(new Criteria().andOperator(
                Criteria.where("userId").is(userId),
                Criteria.where("projectId").is(projectId),
                Criteria.where("active").is(true))), now, true);
    }

    @Override
    public void deactivateProject(String projectId, Instant now) {
        ensureIndexes();
        deactivate(Query.query(new Criteria().andOperator(
                Criteria.where("projectId").is(projectId),
                Criteria.where("active").is(true))), now, true);
    }

    @Override
    public List<ProjectPresenceLease> findActive(String projectId, Instant now) {
        ensureIndexes();
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("projectId").is(projectId),
                Criteria.where("active").is(true),
                Criteria.where("expiresAt").gt(now),
                Criteria.where("tokenExpiresAt").gt(now)));
        return mongoTemplate.find(query, ProjectPresenceLease.class);
    }

    @Override
    public void expire(Instant now) {
        ensureIndexes();
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("active").is(true),
                Criteria.where("expiresAt").gt(INACTIVE_EXPIRY),
                new Criteria().orOperator(
                        Criteria.where("expiresAt").lte(now),
                        Criteria.where("tokenExpiresAt").lte(now))));
        deactivate(query, now, true);
    }

    @Override
    public void cleanup(Instant olderThan) {
        ensureIndexes();
        Query query = Query.query(new Criteria().andOperator(
                Criteria.where("updatedAt").lt(olderThan),
                new Criteria().orOperator(
                        Criteria.where("active").is(false),
                        new Criteria().andOperator(
                                Criteria.where("active").is(true),
                                Criteria.where("expiresAt").is(INACTIVE_EXPIRY)))));
        mongoTemplate.remove(query, ProjectPresenceLease.class);
    }

    private void deactivate(Query query, Instant now, boolean multi) {
        Update update = new Update()
                .set("active", false)
                .set("expiresAt", now)
                .set("updatedAt", now);
        if (multi) {
            mongoTemplate.updateMulti(query, update, ProjectPresenceLease.class);
        } else {
            mongoTemplate.updateFirst(query, update, ProjectPresenceLease.class);
        }
    }

    static Instant retentionCutoff(Instant now) {
        return now.minusMillis(CLOSED_RECORD_RETENTION_MILLIS);
    }

    static String hash(String value) {
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(value.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}

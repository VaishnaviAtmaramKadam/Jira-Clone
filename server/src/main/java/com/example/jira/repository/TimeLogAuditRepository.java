package com.example.jira.repository;

import com.example.jira.model.TimeLogAudit;
import org.bson.types.ObjectId;
import org.springframework.data.mongodb.repository.MongoRepository;
import java.util.List;

public interface TimeLogAuditRepository extends MongoRepository<TimeLogAudit, ObjectId> {
    List<TimeLogAudit> findByIssueIdOrderByTimestampDesc(String issueId);
    List<TimeLogAudit> findByTimeLogIdOrderByTimestampDesc(String timeLogId);
}

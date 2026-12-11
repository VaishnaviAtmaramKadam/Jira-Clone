package com.example.jira.service;

import java.util.Objects;
import java.util.List;

import org.bson.types.ObjectId;
import org.springframework.stereotype.Service;

import com.example.jira.model.Issue;
import com.example.jira.model.TimeLogAudit;
import com.example.jira.model.User;
import com.example.jira.repository.TimeLogAuditRepository;
import com.example.jira.repository.UserRepository;

@Service
public class IssueChangeAuditService {
    private final TimeLogAuditRepository auditRepository;
    private final UserRepository userRepository;

    public IssueChangeAuditService(TimeLogAuditRepository auditRepository, UserRepository userRepository) {
        this.auditRepository = auditRepository;
        this.userRepository = userRepository;
    }

    public List<TimeLogAudit> getAudits(String issueId) {
        return auditRepository.findByIssueIdOrderByTimestampDesc(issueId).stream()
                .filter(audit -> "ISSUE_UPDATE".equalsIgnoreCase(audit.getAction()))
                .toList();
    }

    public void recordChanges(Issue before, Issue after, String actorId) {
        if (before == null || after == null || after.getId() == null) return;
        String userName = actorId;
        if (actorId != null && ObjectId.isValid(actorId)) {
            User actor = userRepository.findById(new ObjectId(actorId)).orElse(null);
            if (actor != null) {
                userName = actor.getName() != null && !actor.getName().isBlank()
                        ? actor.getName() : actor.getEmail();
            }
        }
        record(after, actorId, userName, "Title", before.getTitle(), after.getTitle());
        record(after, actorId, userName, "Description", before.getDescription(), after.getDescription());
        record(after, actorId, userName, "Type", before.getType(), after.getType());
        record(after, actorId, userName, "Status", before.getStatus(), after.getStatus());
        record(after, actorId, userName, "Priority", before.getPriority(), after.getPriority());
        record(after, actorId, userName, "Assignee", before.getAssigneeId(), after.getAssigneeId());
        record(after, actorId, userName, "Reporter", before.getReporterId(), after.getReporterId());
        record(after, actorId, userName, "Due Date", text(before.getDueDate()), text(after.getDueDate()));
        record(after, actorId, userName, "Sprint", before.getSprintId(), after.getSprintId());
        record(after, actorId, userName, "Dependencies",
                before.getDependencyIssueIds() == null ? "" : String.join(", ", before.getDependencyIssueIds()),
                after.getDependencyIssueIds() == null ? "" : String.join(", ", after.getDependencyIssueIds()));
        record(after, actorId, userName, "Original Estimate",
                String.valueOf(before.getOriginalEstimateMinutes()), String.valueOf(after.getOriginalEstimateMinutes()));
        record(after, actorId, userName, "Remaining Estimate",
                String.valueOf(before.getRemainingEstimateMinutes()), String.valueOf(after.getRemainingEstimateMinutes()));
        record(after, actorId, userName, "Order", String.valueOf(before.getOrder()), String.valueOf(after.getOrder()));
    }

    private String text(Object value) { return value == null ? "" : value.toString(); }

    private void record(Issue issue, String actorId, String userName,
                        String field, String oldValue, String newValue) {
        if (Objects.equals(oldValue, newValue)) return;
        auditRepository.save(new TimeLogAudit(
                issue.getId(), actorId, userName, field,
                oldValue == null || oldValue.isBlank() ? "(empty)" : oldValue,
                newValue == null || newValue.isBlank() ? "(empty)" : newValue));
    }
}

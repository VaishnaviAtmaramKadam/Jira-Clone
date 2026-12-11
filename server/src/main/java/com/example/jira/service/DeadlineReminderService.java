package com.example.jira.service;

import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;

import org.bson.types.ObjectId;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import com.example.jira.model.Issue;
import com.example.jira.model.User;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.UserRepository;

@Service
public class DeadlineReminderService {

    private static final Logger logger = LoggerFactory.getLogger(DeadlineReminderService.class);
    private static final ZoneId APP_ZONE = ZoneId.of("Asia/Kolkata");

    private final IssueRepository issueRepository;
    private final UserRepository userRepository;
    private final NotificationService notificationService;

    public DeadlineReminderService(
            IssueRepository issueRepository,
            UserRepository userRepository,
            NotificationService notificationService) {
        this.issueRepository = issueRepository;
        this.userRepository = userRepository;
        this.notificationService = notificationService;
    }

    // Scan every 15 minutes so issues created or assigned during the day-before window are not missed.
    @Scheduled(cron = "0 * * * * *", zone = "Asia/Kolkata")
    public void sendUpcomingDeadlineReminders() {
        LocalDate tomorrow = LocalDate.now(APP_ZONE);
        List<Issue> dueIssues = issueRepository.findByDueDate(tomorrow);

        for (Issue issue : dueIssues) {
            try {
                if (issue == null || issue.getId() == null
                        || issue.getReminderSentForDueDate() != null
                        && issue.getReminderSentForDueDate().equals(tomorrow)) {
                    continue;
                }

                String status = issue.getStatus() == null
                        ? ""
                        : issue.getStatus().trim().toUpperCase();

                if ("DONE".equals(status) || "CLOSED".equals(status) || "RESOLVED".equals(status)) {
                    continue;
                }

                String assigneeId = issue.getAssigneeId();
                if (assigneeId == null || !ObjectId.isValid(assigneeId)) {
                    continue;
                }

                User assignee = userRepository.findById(new ObjectId(assigneeId)).orElse(null);
                if (assignee == null || !assignee.isActive() || assignee.getId() == null) {
                    continue;
                }

                String issueLabel = issue.getKey() != null ? issue.getKey() : issue.getId();
                String message = "Reminder: issue " + issueLabel + " is due today (temporary reminder test).";

                var notification = notificationService.notify(
                        assignee.getId(),
                        null,
                        "DEADLINE_REMINDER",
                        message,
                        issue.getId(),
                        issue.getProjectId()
                );

                if (notification != null) {
                    issue.setReminderSentForDueDate(tomorrow);
                    issueRepository.save(issue);
                    logger.info("Deadline reminder created for issue {}", issueLabel);
                }
            } catch (Exception e) {
                logger.warn("Could not create deadline reminder for issue {}: {}",
                        issue.getId(), e.getMessage());
            }
        }

        logger.info("Deadline reminder scan completed for due date {}", tomorrow);
    }
}
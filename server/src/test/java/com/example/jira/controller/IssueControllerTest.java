package com.example.jira.controller;

import com.example.jira.dto.EstimateRequest;
import com.example.jira.dto.TimeLogRequest;
import com.example.jira.model.Issue;
import com.example.jira.model.Project;
import com.example.jira.model.User;
import com.example.jira.repository.IssueRepository;
import com.example.jira.repository.Projectrepository;
import com.example.jira.repository.UserRepository;
import com.example.jira.service.IssueService;
import com.example.jira.service.JwtService;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.web.server.ResponseStatusException;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class IssueControllerTest {

    @Mock
    private IssueRepository issueRepository;

    @Mock
    private IssueService issueService;

    @Mock
    private JwtService jwtService;

    @Mock
    private Projectrepository projectRepository;

    @Mock
    private UserRepository userRepository;

    private IssueController createController() {
        return new IssueController(issueService, jwtService, projectRepository, userRepository);
    }

    private void allowActiveUser(String actorId) {
        User user = new User();
        user.setId(new ObjectId(actorId));
        when(userRepository.findById(new ObjectId(actorId))).thenReturn(Optional.of(user));
    }

    @Test
    void workLogEndpointsRejectMissingOrInvalidJwt() {
        IssueController controller = createController();
        String issueId = new ObjectId().toHexString();
        TimeLogRequest request = new TimeLogRequest("spoofed", "Spoofed", 30, "Work", null);

        assertThrows(ResponseStatusException.class,
                () -> controller.addTimeLog(issueId, request, null));
        when(jwtService.validateToken("invalid")).thenReturn(false);
        assertThrows(ResponseStatusException.class,
                () -> controller.addTimeLog(issueId, request, "Bearer invalid"));
        assertThrows(ResponseStatusException.class,
                () -> controller.deleteTimeLog(issueId, "log-1", null));
        assertThrows(ResponseStatusException.class,
                () -> controller.deleteTimeLog(issueId, "log-1", "Bearer invalid"));
        assertThrows(ResponseStatusException.class,
                () -> controller.updateTimeLog(issueId, "log-1", request, null));
        assertThrows(ResponseStatusException.class,
                () -> controller.updateTimeLog(issueId, "log-1", request, "Bearer invalid"));

        assertThrows(ResponseStatusException.class, () -> controller.getTimeLogs(issueId, null));
        assertThrows(ResponseStatusException.class, () -> controller.updateEstimate(
                issueId, new EstimateRequest(240, 180), null));
        verifyNoInteractions(issueService);
    }

    @Test
    void workLogEndpointsRejectJwtWithMalformedSubject() {
        IssueController controller = createController();
        String issueId = new ObjectId().toHexString();
        TimeLogRequest request = new TimeLogRequest("spoofed", "Spoofed", 30, "Work", null);

        when(jwtService.validateToken("signed")).thenReturn(true);
        when(jwtService.extractUserId("signed")).thenReturn("not-an-object-id");

        assertThrows(ResponseStatusException.class,
                () -> controller.addTimeLog(issueId, request, "Bearer signed"));
        verifyNoInteractions(issueService);
    }

    @Test
    void workLogEndpointsRejectDeletedOrInactiveUsers() {
        IssueController controller = createController();
        String issueId = new ObjectId().toHexString();
        String actorId = new ObjectId().toHexString();
        when(jwtService.validateToken("signed")).thenReturn(true);
        when(jwtService.extractUserId("signed")).thenReturn(actorId);
        lenient().when(userRepository.findById(new ObjectId(actorId))).thenReturn(Optional.empty());

        assertThrows(ResponseStatusException.class,
                () -> controller.getTimeLogs(issueId, "Bearer signed"));

        User inactiveUser = new User();
        inactiveUser.setId(new ObjectId(actorId));
        inactiveUser.setActive(false);
        when(userRepository.findById(new ObjectId(actorId))).thenReturn(Optional.of(inactiveUser));

        assertThrows(ResponseStatusException.class,
                () -> controller.getTimeLogs(issueId, "Bearer signed"));
        verifyNoInteractions(issueService);
    }

    @Test
    void issueMutationRejectsNonProjectMemberWithoutCallingMutationService() {
        IssueController controller = createController();
        String actorId = new ObjectId().toHexString();
        ObjectId projectId = new ObjectId();
        String issueId = new ObjectId().toHexString();
        User actor = new User();
        actor.setId(new ObjectId(actorId));
        actor.setRole("MEMBER");
        Project project = new Project();
        project.setId(projectId);
        project.setOwnerId(new ObjectId().toHexString());
        project.setMemberIds(List.of());
        Issue existingIssue = new Issue();
        existingIssue.setProjectId(projectId.toHexString());

        when(jwtService.validateToken("signed")).thenReturn(true);
        when(jwtService.extractUserId("signed")).thenReturn(actorId);
        when(userRepository.findById(new ObjectId(actorId))).thenReturn(Optional.of(actor));
        when(issueService.getIssueById(issueId)).thenReturn(existingIssue);
        when(projectRepository.findById(projectId)).thenReturn(Optional.of(project));

        assertThrows(ResponseStatusException.class,
                () -> controller.updateIssue(issueId, new Issue(), "Bearer signed"));
        verify(issueService, never()).updateIssue(anyString(), any(Issue.class), anyString());
    }

    @Test
    void addTimeLogPassesOnlyJwtSubjectAsActor() {
        IssueController controller = createController();
        String issueId = new ObjectId().toHexString();
        String actorId = new ObjectId().toHexString();
        TimeLogRequest request = new TimeLogRequest("spoofed", "Spoofed", 30, "Work", null);
        Issue expected = new Issue();

        when(jwtService.validateToken("valid")).thenReturn(true);
        when(jwtService.extractUserId("valid")).thenReturn(actorId);
        allowActiveUser(actorId);
        when(issueService.addTimeLog(issueId, request, actorId)).thenReturn(expected);

        assertEquals(expected, controller.addTimeLog(issueId, request, "Bearer valid"));
        verify(issueService).addTimeLog(issueId, request, actorId);
    }

    @Test
    void updateTimeLogPassesOnlyJwtSubjectAsActor() {
        IssueController controller = createController();
        String issueId = new ObjectId().toHexString();
        String timeLogId = "worklog-1";
        String actorId = new ObjectId().toHexString();
        TimeLogRequest request = new TimeLogRequest("spoofed", "Spoofed", 30, "Updated", null);
        Issue expected = new Issue();

        when(jwtService.validateToken("valid")).thenReturn(true);
        when(jwtService.extractUserId("valid")).thenReturn(actorId);
        allowActiveUser(actorId);
        when(issueService.updateTimeLog(issueId, timeLogId, request, actorId)).thenReturn(expected);

        assertEquals(expected, controller.updateTimeLog(
                issueId, timeLogId, request, "Bearer valid"));
        verify(issueService).updateTimeLog(issueId, timeLogId, request, actorId);
    }

    @Test
    void getTimeLogsPassesOnlyJwtSubjectAsActor() {
        IssueController controller = createController();
        String issueId = new ObjectId().toHexString();
        String actorId = new ObjectId().toHexString();
        List<com.example.jira.model.TimeLog> expected = List.of();

        when(jwtService.validateToken("valid")).thenReturn(true);
        when(jwtService.extractUserId("valid")).thenReturn(actorId);
        allowActiveUser(actorId);
        when(issueService.getTimeLogs(issueId, actorId)).thenReturn(expected);

        assertEquals(expected, controller.getTimeLogs(issueId, "Bearer valid"));
        verify(issueService).getTimeLogs(issueId, actorId);
    }

    @Test
    void updateEstimatePassesOnlyJwtSubjectAsActor() {
        IssueController controller = createController();
        String issueId = new ObjectId().toHexString();
        String actorId = new ObjectId().toHexString();
        EstimateRequest request = new EstimateRequest(240, 180);
        Issue expected = new Issue();

        when(jwtService.validateToken("valid")).thenReturn(true);
        when(jwtService.extractUserId("valid")).thenReturn(actorId);
        allowActiveUser(actorId);
        when(issueService.updateEstimate(issueId, 240, 180, actorId)).thenReturn(expected);

        assertEquals(expected, controller.updateEstimate(issueId, request, "Bearer valid"));
        verify(issueService).updateEstimate(issueId, 240, 180, actorId);
    }

    @Test
    void updateIssueEndpoint_RemovingParentSprintAlsoRemovesSubtaskSprints() {
        ObjectId parentId = new ObjectId();
        ObjectId subtaskId = new ObjectId();

        Issue parent = new Issue();
        parent.setId(parentId);
        parent.setType("TASK");
        parent.setProjectId("proj-1");
        parent.setSprintId("sprint-1");

        Issue subtask = new Issue();
        subtask.setId(subtaskId);
        subtask.setType("SUBTASK");
        subtask.setProjectId("proj-1");
        subtask.setParentIssueId(parentId.toHexString());
        subtask.setSprintId("sprint-1");

        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parent));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));
        when(issueRepository.findByParentIssueId(parentId.toHexString())).thenReturn(List.of(subtask));

        Issue update = new Issue();
        update.setSprintId("");

        Issue result = new IssueService(issueRepository).updateIssue(parentId.toHexString(), update, null);

        assertNull(result.getSprintId());
        assertNull(subtask.getSprintId());
        assertEquals("proj-1", subtask.getProjectId());
        assertEquals(parentId.toHexString(), subtask.getParentIssueId());
        verify(issueRepository).save(subtask);
    }

    @Test
    void updateIssueEndpoint_SubtaskCannotChangeSprintIndependently() {
        ObjectId parentId = new ObjectId();
        ObjectId subtaskId = new ObjectId();

        Issue parent = new Issue();
        parent.setId(parentId);
        parent.setType("TASK");
        parent.setSprintId("parent-sprint");

        Issue subtask = new Issue();
        subtask.setId(subtaskId);
        subtask.setType("SUBTASK");
        subtask.setProjectId("proj-1");
        subtask.setParentIssueId(parentId.toHexString());
        subtask.setSprintId("parent-sprint");

        when(issueRepository.findById(subtaskId)).thenReturn(Optional.of(subtask));
        when(issueRepository.findById(parentId)).thenReturn(Optional.of(parent));
        when(issueRepository.save(any(Issue.class))).thenAnswer(invocation -> invocation.getArgument(0));

        Issue update = new Issue();
        update.setSprintId("independent-sprint");

        Issue result = new IssueService(issueRepository).updateIssue(subtaskId.toHexString(), update, null);

        assertEquals("parent-sprint", result.getSprintId());
        assertEquals("proj-1", result.getProjectId());
        assertEquals(parentId.toHexString(), result.getParentIssueId());
        verify(issueRepository, never()).findByParentIssueId(subtaskId.toHexString());
    }
}

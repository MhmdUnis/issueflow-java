package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.request.CreateTicketRequest;
import com.att.tdp.issueflow.dto.request.UpdateTicketRequest;
import com.att.tdp.issueflow.dto.response.TicketResponse;
import com.att.tdp.issueflow.entity.Project;
import com.att.tdp.issueflow.entity.Ticket;
import com.att.tdp.issueflow.entity.TicketStatus;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.exception.BusinessRuleException;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final ProjectService projectService;
    private final UserService userService;
    private final AuditLogService auditLogService;
    private final TicketDependencyService ticketDependencyService;
    private final WorkloadService workloadService;

    public List<TicketResponse> getTickets(Long projectId) {
        List<Ticket> tickets = projectId != null
                ? ticketRepository.findAllByProjectIdAndDeletedFalse(projectId)
                : ticketRepository.findAllByDeletedFalse();
        return tickets.stream().map(TicketResponse::from).toList();
    }

    public TicketResponse getTicketById(Long id) {
        return TicketResponse.from(findActiveOrThrow(id));
    }

    public TicketResponse createTicket(CreateTicketRequest request) {
        Project project = projectService.findActiveOrThrow(request.getProjectId());

        User assignee = null;
        boolean autoAssigned = false;
        if (request.getAssigneeId() != null) {
            assignee = userService.findUserOrThrow(request.getAssigneeId());
        } else {
            assignee = workloadService.findLeastLoadedDeveloper(project.getId()).orElse(null);
            if (assignee != null) autoAssigned = true;
        }

        Ticket ticket = Ticket.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .priority(request.getPriority())
                .type(request.getType())
                .project(project)
                .assignee(assignee)
                .dueDate(request.getDueDate())
                .build();

        Ticket saved = ticketRepository.save(ticket);
        auditLogService.log("TICKET", saved.getId(), "CREATED", null);
        if (autoAssigned) {
            auditLogService.logAsSystem("TICKET", saved.getId(), "AUTO_ASSIGN",
                    "Auto-assigned to " + assignee.getUsername());
        }
        return TicketResponse.from(saved);
    }

    public TicketResponse updateTicket(Long id, UpdateTicketRequest request) {
        Ticket ticket = findActiveOrThrow(id);

        if (ticket.getStatus() == TicketStatus.DONE) {
            throw new BusinessRuleException("Cannot modify a ticket that is already DONE");
        }

        if (request.getStatus() != null && !ticket.getStatus().canTransitionTo(request.getStatus())) {
            throw new BusinessRuleException(
                    "Invalid status transition from " + ticket.getStatus() + " to " + request.getStatus());
        }

        if (request.getStatus() == TicketStatus.DONE && ticketDependencyService.hasUnresolvedDependencies(id)) {
            throw new BusinessRuleException("Cannot mark ticket as DONE: it has unresolved dependencies");
        }

        String statusDetails = null;
        if (request.getStatus() != null) {
            statusDetails = "Status changed from " + ticket.getStatus() + " to " + request.getStatus();
        }

        if (request.getTitle() != null) ticket.setTitle(request.getTitle());
        if (request.getDescription() != null) ticket.setDescription(request.getDescription());
        if (request.getPriority() != null) {
            ticket.setPriority(request.getPriority());
            ticket.setOverdue(false);
        }
        if (request.getType() != null) ticket.setType(request.getType());
        if (request.getStatus() != null) ticket.setStatus(request.getStatus());
        if (request.getDueDate() != null) ticket.setDueDate(request.getDueDate());

        if (request.getAssigneeId() != null) {
            ticket.setAssignee(userService.findUserOrThrow(request.getAssigneeId()));
        }

        TicketResponse response = TicketResponse.from(ticketRepository.save(ticket));
        auditLogService.log("TICKET", id, statusDetails != null ? "STATUS_CHANGED" : "UPDATED", statusDetails);
        return response;
    }

    public void deleteTicket(Long id) {
        Ticket ticket = findActiveOrThrow(id);
        ticket.setDeleted(true);
        ticketRepository.save(ticket);
        auditLogService.log("TICKET", id, "DELETED", null);
    }

    public List<TicketResponse> getDeletedTickets(Long projectId) {
        List<Ticket> tickets = projectId != null
                ? ticketRepository.findAllByProjectIdAndDeletedTrue(projectId)
                : ticketRepository.findAllByDeletedTrue();
        return tickets.stream().map(TicketResponse::from).toList();
    }

    public TicketResponse restoreTicket(Long id) {
        Ticket ticket = ticketRepository.findByIdAndDeletedTrue(id)
                .orElseThrow(() -> new ResourceNotFoundException("Deleted ticket not found with id: " + id));
        ticket.setDeleted(false);
        TicketResponse response = TicketResponse.from(ticketRepository.save(ticket));
        auditLogService.log("TICKET", id, "RESTORED", null);
        return response;
    }

    public Ticket findActiveOrThrow(Long id) {
        return ticketRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id: " + id));
    }
}

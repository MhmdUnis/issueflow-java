package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.request.AddDependencyRequest;
import com.att.tdp.issueflow.dto.response.TicketDependencyResponse;
import com.att.tdp.issueflow.entity.Ticket;
import com.att.tdp.issueflow.entity.TicketDependency;
import com.att.tdp.issueflow.entity.TicketStatus;
import com.att.tdp.issueflow.exception.BusinessRuleException;
import com.att.tdp.issueflow.exception.ConflictException;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.TicketDependencyRepository;
import com.att.tdp.issueflow.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketDependencyService {

    private final TicketDependencyRepository dependencyRepository;
    private final TicketRepository ticketRepository;
    private final AuditLogService auditLogService;

    public List<TicketDependencyResponse> getDependencies(Long ticketId) {
        findActiveTicketOrThrow(ticketId);
        return dependencyRepository.findAllByTicketId(ticketId).stream()
                .map(TicketDependencyResponse::from)
                .toList();
    }

    public TicketDependencyResponse addDependency(Long ticketId, AddDependencyRequest request) {
        Long dependsOnId = request.getBlockedBy();

        if (ticketId.equals(dependsOnId)) {
            throw new BusinessRuleException("A ticket cannot depend on itself");
        }

        Ticket ticket = findActiveTicketOrThrow(ticketId);
        Ticket dependsOn = findActiveTicketOrThrow(dependsOnId);

        if (!ticket.getProject().getId().equals(dependsOn.getProject().getId())) {
            throw new BusinessRuleException("Both tickets must belong to the same project");
        }

        if (dependencyRepository.existsByTicketIdAndDependsOnId(ticketId, dependsOnId)) {
            throw new ConflictException("Dependency already exists");
        }

        // Prevent direct cycle: dependsOn cannot already depend on ticket
        if (dependencyRepository.existsByTicketIdAndDependsOnId(dependsOnId, ticketId)) {
            throw new BusinessRuleException("Adding this dependency would create a cycle");
        }

        TicketDependency dep = TicketDependency.builder()
                .ticket(ticket)
                .dependsOn(dependsOn)
                .build();

        TicketDependency saved = dependencyRepository.save(dep);
        auditLogService.log("TICKET", ticketId, "DEPENDENCY_ADDED",
                "Depends on ticket " + dependsOnId);
        return TicketDependencyResponse.from(saved);
    }

    public void removeDependency(Long ticketId, Long dependsOnId) {
        TicketDependency dep = dependencyRepository
                .findByTicketIdAndDependsOnId(ticketId, dependsOnId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Dependency not found between ticket " + ticketId + " and ticket " + dependsOnId));
        dependencyRepository.delete(dep);
        auditLogService.log("TICKET", ticketId, "DEPENDENCY_REMOVED",
                "Removed dependency on ticket " + dependsOnId);
    }

    public boolean hasUnresolvedDependencies(Long ticketId) {
        return dependencyRepository.findAllByTicketId(ticketId).stream()
                .anyMatch(dep -> dep.getDependsOn().getStatus() != TicketStatus.DONE);
    }

    private Ticket findActiveTicketOrThrow(Long id) {
        return ticketRepository.findByIdAndDeletedFalse(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ticket not found with id: " + id));
    }
}

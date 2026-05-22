package com.att.tdp.issueflow.scheduler;

import com.att.tdp.issueflow.entity.Ticket;
import com.att.tdp.issueflow.entity.TicketPriority;
import com.att.tdp.issueflow.entity.TicketStatus;
import com.att.tdp.issueflow.repository.TicketRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class TicketEscalationScheduler {

    private final TicketRepository ticketRepository;
    private final AuditLogService auditLogService;

    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void escalateOverdueTickets() {
        List<Ticket> overdueTickets = ticketRepository
                .findAllByDeletedFalseAndStatusNotAndDueDateBefore(TicketStatus.DONE, LocalDate.now());

        int escalated = 0;
        for (Ticket ticket : overdueTickets) {
            TicketPriority current = ticket.getPriority();
            TicketPriority next = escalate(current);

            if (next != current) {
                ticket.setPriority(next);
                if (next == TicketPriority.CRITICAL) {
                    ticket.setOverdue(true);
                }
                ticketRepository.save(ticket);
                auditLogService.log("TICKET", ticket.getId(), "AUTO_ESCALATED",
                        "Priority escalated from " + current + " to " + next + " (overdue)");
                escalated++;
            } else if (current == TicketPriority.CRITICAL && !ticket.isOverdue()) {
                ticket.setOverdue(true);
                ticketRepository.save(ticket);
            }
        }

        log.info("Auto-escalation complete: {} ticket(s) escalated", escalated);
    }

    public TicketPriority escalate(TicketPriority priority) {
        return switch (priority) {
            case LOW -> TicketPriority.MEDIUM;
            case MEDIUM -> TicketPriority.HIGH;
            case HIGH -> TicketPriority.CRITICAL;
            case CRITICAL -> TicketPriority.CRITICAL;
        };
    }
}

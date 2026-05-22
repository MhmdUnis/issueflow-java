package com.att.tdp.issueflow;

import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.repository.TicketRepository;
import com.att.tdp.issueflow.scheduler.TicketEscalationScheduler;
import com.att.tdp.issueflow.service.AuditLogService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDate;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketEscalationSchedulerTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private TicketEscalationScheduler scheduler;

    private User owner;
    private Project project;

    @BeforeEach
    void setUp() {
        owner = User.builder()
                .id(1L).username("jdoe").email("jdoe@example.com")
                .fullName("John Doe").role(Role.ADMIN).passwordHash("hashed")
                .build();

        project = Project.builder()
                .id(1L).name("Alpha").owner(owner).deleted(false)
                .build();
    }

    private Ticket buildOverdueTicket(Long id, TicketPriority priority) {
        return Ticket.builder()
                .id(id).title("Ticket " + id).status(TicketStatus.IN_PROGRESS)
                .priority(priority).type(TicketType.BUG)
                .project(project).deleted(false).version(0L)
                .dueDate(LocalDate.now().minusDays(1))
                .build();
    }

    @Test
    void escalate_low_returnsMedium() {
        assertThat(scheduler.escalate(TicketPriority.LOW)).isEqualTo(TicketPriority.MEDIUM);
    }

    @Test
    void escalate_medium_returnsHigh() {
        assertThat(scheduler.escalate(TicketPriority.MEDIUM)).isEqualTo(TicketPriority.HIGH);
    }

    @Test
    void escalate_high_returnsCritical() {
        assertThat(scheduler.escalate(TicketPriority.HIGH)).isEqualTo(TicketPriority.CRITICAL);
    }

    @Test
    void escalate_critical_remainsCritical() {
        assertThat(scheduler.escalate(TicketPriority.CRITICAL)).isEqualTo(TicketPriority.CRITICAL);
    }

    @Test
    void escalateOverdueTickets_lowPriorityTicket_escalatesToMedium() {
        Ticket ticket = buildOverdueTicket(1L, TicketPriority.LOW);
        when(ticketRepository.findAllByDeletedFalseAndStatusNotAndDueDateBefore(
                TicketStatus.DONE, LocalDate.now())).thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.MEDIUM);
        verify(ticketRepository).save(ticket);
        verify(auditLogService).log(eq("TICKET"), eq(1L), eq("AUTO_ESCALATED"), any());
    }

    @Test
    void escalateOverdueTickets_criticalPriorityTicket_setsOverdueFlagAndDoesNotChangePriority() {
        Ticket ticket = buildOverdueTicket(2L, TicketPriority.CRITICAL);
        when(ticketRepository.findAllByDeletedFalseAndStatusNotAndDueDateBefore(
                TicketStatus.DONE, LocalDate.now())).thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.CRITICAL);
        assertThat(ticket.isOverdue()).isTrue();
        verify(ticketRepository).save(ticket);
        verify(auditLogService, never()).log(any(), any(), any(), any());
    }

    @Test
    void escalateOverdueTickets_noTickets_doesNothing() {
        when(ticketRepository.findAllByDeletedFalseAndStatusNotAndDueDateBefore(
                TicketStatus.DONE, LocalDate.now())).thenReturn(List.of());

        scheduler.escalateOverdueTickets();

        verify(ticketRepository, never()).save(any());
    }
}

package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.request.CreateTicketRequest;
import com.att.tdp.issueflow.dto.request.UpdateTicketRequest;
import com.att.tdp.issueflow.dto.response.TicketResponse;
import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.exception.BusinessRuleException;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.TicketRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import com.att.tdp.issueflow.service.ProjectService;
import com.att.tdp.issueflow.service.TicketDependencyService;
import com.att.tdp.issueflow.service.TicketService;
import com.att.tdp.issueflow.service.UserService;
import com.att.tdp.issueflow.service.WorkloadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import org.springframework.orm.ObjectOptimisticLockingFailureException;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private ProjectService projectService;
    @Mock private UserService userService;
    @Mock private AuditLogService auditLogService;
    @Mock private TicketDependencyService ticketDependencyService;
    @Mock private WorkloadService workloadService;

    @InjectMocks
    private TicketService ticketService;

    private User owner;
    private Project project;
    private Ticket activeTicket;
    private Ticket doneTicket;
    private Ticket deletedTicket;

    @BeforeEach
    void setUp() {
        owner = User.builder()
                .id(1L).username("jdoe").email("jdoe@example.com")
                .fullName("John Doe").role(Role.ADMIN).passwordHash("hashed")
                .build();

        project = Project.builder()
                .id(1L).name("Alpha").description("First project").owner(owner).deleted(false)
                .build();

        activeTicket = Ticket.builder()
                .id(1L).title("Fix bug").description("A bug").status(TicketStatus.TODO)
                .priority(TicketPriority.HIGH).type(TicketType.BUG)
                .project(project).deleted(false).version(0L)
                .build();

        doneTicket = Ticket.builder()
                .id(2L).title("Done ticket").status(TicketStatus.DONE)
                .priority(TicketPriority.LOW).type(TicketType.FEATURE)
                .project(project).deleted(false).version(0L)
                .build();

        deletedTicket = Ticket.builder()
                .id(3L).title("Deleted").status(TicketStatus.TODO)
                .priority(TicketPriority.MEDIUM).type(TicketType.TECHNICAL)
                .project(project).deleted(true).version(0L)
                .build();
    }

    @Test
    void getTickets_noProjectId_returnsAllActive() {
        when(ticketRepository.findAllByDeletedFalse()).thenReturn(List.of(activeTicket, doneTicket));

        List<TicketResponse> result = ticketService.getTickets(null);

        assertThat(result).hasSize(2);
    }

    @Test
    void getTickets_withProjectId_returnsProjectTickets() {
        when(ticketRepository.findAllByProjectIdAndDeletedFalse(1L)).thenReturn(List.of(activeTicket));

        List<TicketResponse> result = ticketService.getTickets(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTitle()).isEqualTo("Fix bug");
    }

    @Test
    void getTicketById_found_returnsTicket() {
        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeTicket));

        TicketResponse result = ticketService.getTicketById(1L);

        assertThat(result.getId()).isEqualTo(1L);
        assertThat(result.getStatus()).isEqualTo(TicketStatus.TODO);
    }

    @Test
    void getTicketById_notFound_throwsResourceNotFoundException() {
        when(ticketRepository.findByIdAndDeletedFalse(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ticketService.getTicketById(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void createTicket_valid_savesAndReturns() {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setTitle("Fix bug");
        request.setDescription("A bug");
        request.setPriority(TicketPriority.HIGH);
        request.setType(TicketType.BUG);
        request.setProjectId(1L);

        when(projectService.findActiveOrThrow(1L)).thenReturn(project);
        when(workloadService.findLeastLoadedDeveloper(1L)).thenReturn(Optional.empty());
        when(ticketRepository.save(any(Ticket.class))).thenReturn(activeTicket);

        TicketResponse result = ticketService.createTicket(request);

        assertThat(result.getTitle()).isEqualTo("Fix bug");
        verify(ticketRepository).save(any(Ticket.class));
    }

    @Test
    void createTicket_invalidProject_throwsResourceNotFoundException() {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setTitle("Fix");
        request.setPriority(TicketPriority.LOW);
        request.setType(TicketType.BUG);
        request.setProjectId(99L);

        when(projectService.findActiveOrThrow(99L))
                .thenThrow(new ResourceNotFoundException("Project not found with id: 99"));

        assertThatThrownBy(() -> ticketService.createTicket(request))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateTicket_validTransition_updatesStatus() {
        UpdateTicketRequest request = new UpdateTicketRequest();
        request.setStatus(TicketStatus.IN_PROGRESS);

        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeTicket));
        when(ticketRepository.save(any(Ticket.class))).thenReturn(activeTicket);

        ticketService.updateTicket(1L, request);

        assertThat(activeTicket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
    }

    @Test
    void updateTicket_invalidTransition_throwsBusinessRuleException() {
        UpdateTicketRequest request = new UpdateTicketRequest();
        request.setStatus(TicketStatus.DONE);

        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeTicket));

        assertThatThrownBy(() -> ticketService.updateTicket(1L, request))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void updateTicket_doneTicket_throwsBusinessRuleException() {
        UpdateTicketRequest request = new UpdateTicketRequest();
        request.setTitle("New title");

        when(ticketRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(doneTicket));

        assertThatThrownBy(() -> ticketService.updateTicket(2L, request))
                .isInstanceOf(BusinessRuleException.class);
    }

    @Test
    void deleteTicket_setsDeletedTrue() {
        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeTicket));

        ticketService.deleteTicket(1L);

        assertThat(activeTicket.isDeleted()).isTrue();
        verify(ticketRepository).save(activeTicket);
    }

    @Test
    void getDeletedTickets_returnsOnlyDeleted() {
        when(ticketRepository.findAllByDeletedTrue()).thenReturn(List.of(deletedTicket));

        List<TicketResponse> result = ticketService.getDeletedTickets(null);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getTitle()).isEqualTo("Deleted");
    }

    @Test
    void restoreTicket_setsDeletedFalse() {
        when(ticketRepository.findByIdAndDeletedTrue(3L)).thenReturn(Optional.of(deletedTicket));
        when(ticketRepository.save(any(Ticket.class))).thenReturn(deletedTicket);

        ticketService.restoreTicket(3L);

        assertThat(deletedTicket.isDeleted()).isFalse();
        verify(ticketRepository).save(deletedTicket);
    }

    @Test
    void restoreTicket_notFound_throwsResourceNotFoundException() {
        when(ticketRepository.findByIdAndDeletedTrue(99L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> ticketService.restoreTicket(99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void updateTicket_simultaneousUpdate_throwsOptimisticLockingException() {
        UpdateTicketRequest request = new UpdateTicketRequest();
        request.setTitle("Concurrent update");

        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(activeTicket));
        when(ticketRepository.save(any(Ticket.class)))
                .thenThrow(new ObjectOptimisticLockingFailureException(Ticket.class, 1L));

        assertThatThrownBy(() -> ticketService.updateTicket(1L, request))
                .isInstanceOf(ObjectOptimisticLockingFailureException.class);
    }
}

package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.request.AddDependencyRequest;
import com.att.tdp.issueflow.dto.response.TicketDependencyResponse;
import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.exception.BusinessRuleException;
import com.att.tdp.issueflow.exception.ConflictException;
import com.att.tdp.issueflow.exception.ResourceNotFoundException;
import com.att.tdp.issueflow.repository.TicketDependencyRepository;
import com.att.tdp.issueflow.repository.TicketRepository;
import com.att.tdp.issueflow.service.AuditLogService;
import com.att.tdp.issueflow.service.TicketDependencyService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketDependencyServiceTest {

    @Mock private TicketDependencyRepository dependencyRepository;
    @Mock private TicketRepository ticketRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks
    private TicketDependencyService ticketDependencyService;

    private User owner;
    private Project project;
    private Ticket ticketA;
    private Ticket ticketB;
    private Ticket ticketDone;
    private TicketDependency dependency;

    @BeforeEach
    void setUp() {
        owner = User.builder()
                .id(1L).username("jdoe").email("jdoe@example.com")
                .fullName("John Doe").role(Role.ADMIN).passwordHash("hashed")
                .build();

        project = Project.builder()
                .id(1L).name("Alpha").owner(owner).deleted(false)
                .build();

        ticketA = Ticket.builder()
                .id(1L).title("Ticket A").status(TicketStatus.TODO)
                .priority(TicketPriority.HIGH).type(TicketType.BUG)
                .project(project).deleted(false).version(0L)
                .build();

        ticketB = Ticket.builder()
                .id(2L).title("Ticket B").status(TicketStatus.IN_PROGRESS)
                .priority(TicketPriority.LOW).type(TicketType.FEATURE)
                .project(project).deleted(false).version(0L)
                .build();

        ticketDone = Ticket.builder()
                .id(3L).title("Done Ticket").status(TicketStatus.DONE)
                .priority(TicketPriority.MEDIUM).type(TicketType.TECHNICAL)
                .project(project).deleted(false).version(0L)
                .build();

        dependency = TicketDependency.builder()
                .id(1L).ticket(ticketA).dependsOn(ticketB)
                .build();
    }

    @Test
    void getDependencies_returnsList() {
        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(ticketA));
        when(dependencyRepository.findAllByTicketId(1L)).thenReturn(List.of(dependency));

        List<TicketDependencyResponse> result = ticketDependencyService.getDependencies(1L);

        assertThat(result).hasSize(1);
        assertThat(result.get(0).getDependsOnId()).isEqualTo(2L);
    }

    @Test
    void addDependency_valid_savesAndReturns() {
        AddDependencyRequest request = new AddDependencyRequest();
        request.setBlockedBy(2L);

        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(ticketA));
        when(ticketRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(ticketB));
        when(dependencyRepository.existsByTicketIdAndDependsOnId(1L, 2L)).thenReturn(false);
        when(dependencyRepository.existsByTicketIdAndDependsOnId(2L, 1L)).thenReturn(false);
        when(dependencyRepository.save(any(TicketDependency.class))).thenReturn(dependency);

        TicketDependencyResponse result = ticketDependencyService.addDependency(1L, request);

        assertThat(result.getTicketId()).isEqualTo(1L);
        assertThat(result.getDependsOnId()).isEqualTo(2L);
    }

    @Test
    void addDependency_selfDependency_throwsBusinessRuleException() {
        AddDependencyRequest request = new AddDependencyRequest();
        request.setBlockedBy(1L);

        assertThatThrownBy(() -> ticketDependencyService.addDependency(1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("itself");
    }

    @Test
    void addDependency_differentProject_throwsBusinessRuleException() {
        Project otherProject = Project.builder().id(2L).name("Beta").owner(owner).deleted(false).build();
        Ticket ticketOther = Ticket.builder()
                .id(4L).title("Other").status(TicketStatus.TODO)
                .priority(TicketPriority.LOW).type(TicketType.BUG)
                .project(otherProject).deleted(false).version(0L)
                .build();

        AddDependencyRequest request = new AddDependencyRequest();
        request.setBlockedBy(4L);

        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(ticketA));
        when(ticketRepository.findByIdAndDeletedFalse(4L)).thenReturn(Optional.of(ticketOther));

        assertThatThrownBy(() -> ticketDependencyService.addDependency(1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("same project");
    }

    @Test
    void addDependency_duplicate_throwsConflictException() {
        AddDependencyRequest request = new AddDependencyRequest();
        request.setBlockedBy(2L);

        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(ticketA));
        when(ticketRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(ticketB));
        when(dependencyRepository.existsByTicketIdAndDependsOnId(1L, 2L)).thenReturn(true);

        assertThatThrownBy(() -> ticketDependencyService.addDependency(1L, request))
                .isInstanceOf(ConflictException.class);
    }

    @Test
    void addDependency_cycle_throwsBusinessRuleException() {
        AddDependencyRequest request = new AddDependencyRequest();
        request.setBlockedBy(2L);

        when(ticketRepository.findByIdAndDeletedFalse(1L)).thenReturn(Optional.of(ticketA));
        when(ticketRepository.findByIdAndDeletedFalse(2L)).thenReturn(Optional.of(ticketB));
        when(dependencyRepository.existsByTicketIdAndDependsOnId(1L, 2L)).thenReturn(false);
        when(dependencyRepository.existsByTicketIdAndDependsOnId(2L, 1L)).thenReturn(true);

        assertThatThrownBy(() -> ticketDependencyService.addDependency(1L, request))
                .isInstanceOf(BusinessRuleException.class)
                .hasMessageContaining("cycle");
    }

    @Test
    void removeDependency_valid_deletes() {
        when(dependencyRepository.findByTicketIdAndDependsOnId(1L, 2L))
                .thenReturn(Optional.of(dependency));

        ticketDependencyService.removeDependency(1L, 2L);

        verify(dependencyRepository).delete(dependency);
    }

    @Test
    void removeDependency_notFound_throwsResourceNotFoundException() {
        when(dependencyRepository.findByTicketIdAndDependsOnId(1L, 99L))
                .thenReturn(Optional.empty());

        assertThatThrownBy(() -> ticketDependencyService.removeDependency(1L, 99L))
                .isInstanceOf(ResourceNotFoundException.class);
    }

    @Test
    void hasUnresolvedDependencies_allDone_returnsFalse() {
        TicketDependency doneDep = TicketDependency.builder()
                .id(2L).ticket(ticketA).dependsOn(ticketDone).build();
        when(dependencyRepository.findAllByTicketId(1L)).thenReturn(List.of(doneDep));

        assertThat(ticketDependencyService.hasUnresolvedDependencies(1L)).isFalse();
    }

    @Test
    void hasUnresolvedDependencies_someUnresolved_returnsTrue() {
        when(dependencyRepository.findAllByTicketId(1L)).thenReturn(List.of(dependency));

        assertThat(ticketDependencyService.hasUnresolvedDependencies(1L)).isTrue();
    }
}

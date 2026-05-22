package com.att.tdp.issueflow;

import com.att.tdp.issueflow.dto.response.WorkloadResponse;
import com.att.tdp.issueflow.entity.*;
import com.att.tdp.issueflow.repository.TicketRepository;
import com.att.tdp.issueflow.repository.UserRepository;
import com.att.tdp.issueflow.service.WorkloadService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkloadServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private TicketRepository ticketRepository;

    @InjectMocks
    private WorkloadService workloadService;

    private User admin;
    private User devAlice;
    private User devBob;

    @BeforeEach
    void setUp() {
        admin = User.builder()
                .id(1L).username("admin").email("admin@example.com")
                .fullName("Admin").role(Role.ADMIN).passwordHash("hashed")
                .build();

        devAlice = User.builder()
                .id(2L).username("alice").email("alice@example.com")
                .fullName("Alice").role(Role.DEVELOPER).passwordHash("hashed")
                .build();

        devBob = User.builder()
                .id(3L).username("bob").email("bob@example.com")
                .fullName("Bob").role(Role.DEVELOPER).passwordHash("hashed")
                .build();
    }

    @Test
    void getAllWorkloads_returnsAllUsers() {
        when(userRepository.findAll()).thenReturn(List.of(admin, devAlice, devBob));
        when(ticketRepository.countByAssigneeIdAndDeletedFalseAndStatusNot(anyLong(), eq(TicketStatus.DONE)))
                .thenReturn(0L);

        List<WorkloadResponse> result = workloadService.getAllWorkloads();

        assertThat(result).hasSize(3);
    }

    @Test
    void getAllWorkloads_includesOpenTicketCount() {
        when(userRepository.findAll()).thenReturn(List.of(devAlice));
        when(ticketRepository.countByAssigneeIdAndDeletedFalseAndStatusNot(2L, TicketStatus.DONE))
                .thenReturn(5L);

        List<WorkloadResponse> result = workloadService.getAllWorkloads();

        assertThat(result.get(0).getOpenTicketCount()).isEqualTo(5L);
        assertThat(result.get(0).getUsername()).isEqualTo("alice");
    }

    @Test
    void findLeastLoadedDeveloper_returnsDeveloperWithFewestTickets() {
        when(userRepository.findAllByRole(Role.DEVELOPER)).thenReturn(List.of(devAlice, devBob));
        when(ticketRepository.countByAssigneeIdAndProjectIdAndDeletedFalseAndStatusNot(2L, 1L, TicketStatus.DONE))
                .thenReturn(3L);
        when(ticketRepository.countByAssigneeIdAndProjectIdAndDeletedFalseAndStatusNot(3L, 1L, TicketStatus.DONE))
                .thenReturn(1L);

        Optional<User> result = workloadService.findLeastLoadedDeveloper(1L);

        assertThat(result).isPresent();
        assertThat(result.get().getUsername()).isEqualTo("bob");
    }

    @Test
    void findLeastLoadedDeveloper_noDevelopers_returnsEmpty() {
        when(userRepository.findAllByRole(Role.DEVELOPER)).thenReturn(List.of());

        Optional<User> result = workloadService.findLeastLoadedDeveloper(1L);

        assertThat(result).isEmpty();
    }

    @Test
    void getWorkload_validUser_returnsWorkload() {
        when(userRepository.findById(2L)).thenReturn(Optional.of(devAlice));
        when(ticketRepository.countByAssigneeIdAndDeletedFalseAndStatusNot(2L, TicketStatus.DONE))
                .thenReturn(2L);

        WorkloadResponse result = workloadService.getWorkload(2L);

        assertThat(result.getUserId()).isEqualTo(2L);
        assertThat(result.getOpenTicketCount()).isEqualTo(2L);
    }

    @Test
    void getWorkload_invalidUser_throwsResourceNotFoundException() {
        when(userRepository.findById(99L)).thenReturn(Optional.empty());

        assertThat(org.assertj.core.api.Assertions.catchThrowable(
                () -> workloadService.getWorkload(99L)))
                .isInstanceOf(com.att.tdp.issueflow.exception.ResourceNotFoundException.class);
    }
}

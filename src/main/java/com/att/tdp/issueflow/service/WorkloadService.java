package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.response.WorkloadResponse;
import com.att.tdp.issueflow.entity.Role;
import com.att.tdp.issueflow.entity.TicketStatus;
import com.att.tdp.issueflow.entity.User;
import com.att.tdp.issueflow.repository.TicketRepository;
import com.att.tdp.issueflow.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Comparator;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class WorkloadService {

    private final UserRepository userRepository;
    private final TicketRepository ticketRepository;

    public List<WorkloadResponse> getAllWorkloads() {
        return userRepository.findAll().stream()
                .map(user -> WorkloadResponse.builder()
                        .userId(user.getId())
                        .username(user.getUsername())
                        .openTicketCount(countOpenTickets(user.getId()))
                        .build())
                .toList();
    }

    public WorkloadResponse getWorkload(Long userId) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new com.att.tdp.issueflow.exception.ResourceNotFoundException(
                        "User not found with id: " + userId));
        return WorkloadResponse.builder()
                .userId(user.getId())
                .username(user.getUsername())
                .openTicketCount(countOpenTickets(userId))
                .build();
    }

    public List<WorkloadResponse> getProjectWorkloads(Long projectId) {
        return userRepository.findAllByRole(Role.DEVELOPER).stream()
                .map(user -> WorkloadResponse.builder()
                        .userId(user.getId())
                        .username(user.getUsername())
                        .openTicketCount(countOpenTicketsInProject(user.getId(), projectId))
                        .build())
                .sorted(Comparator.comparingLong(WorkloadResponse::getOpenTicketCount))
                .toList();
    }

    public Optional<User> findLeastLoadedDeveloper(Long projectId) {
        List<User> developers = userRepository.findAllByRole(Role.DEVELOPER);
        return developers.stream()
                .min(Comparator.comparingLong((User u) -> countOpenTicketsInProject(u.getId(), projectId))
                        .thenComparingLong(u -> u.getId()));
    }

    private long countOpenTickets(Long userId) {
        return ticketRepository.countByAssigneeIdAndDeletedFalseAndStatusNot(
                userId, TicketStatus.DONE);
    }

    private long countOpenTicketsInProject(Long userId, Long projectId) {
        return ticketRepository.countByAssigneeIdAndProjectIdAndDeletedFalseAndStatusNot(
                userId, projectId, TicketStatus.DONE);
    }
}

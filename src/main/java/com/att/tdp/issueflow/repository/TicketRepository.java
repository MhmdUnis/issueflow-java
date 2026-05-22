package com.att.tdp.issueflow.repository;

import com.att.tdp.issueflow.entity.Ticket;
import com.att.tdp.issueflow.entity.TicketStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.time.LocalDate;
import java.util.List;
import java.util.Optional;

@Repository
public interface TicketRepository extends JpaRepository<Ticket, Long> {

    List<Ticket> findAllByProjectIdAndDeletedFalse(Long projectId);

    List<Ticket> findAllByDeletedFalse();

    List<Ticket> findAllByDeletedTrue();

    List<Ticket> findAllByProjectIdAndDeletedTrue(Long projectId);

    Optional<Ticket> findByIdAndDeletedFalse(Long id);

    Optional<Ticket> findByIdAndDeletedTrue(Long id);

    List<Ticket> findAllByDeletedFalseAndStatusNotAndDueDateBefore(TicketStatus status, LocalDate date);

    long countByAssigneeIdAndDeletedFalseAndStatusNot(Long assigneeId, TicketStatus status);

    long countByAssigneeIdAndProjectIdAndDeletedFalseAndStatusNot(Long assigneeId, Long projectId, TicketStatus status);
}

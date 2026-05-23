package com.att.tdp.issueflow.ticket;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface TicketRepository extends JpaRepository<Ticket, Long> {
    List<Ticket> findAllByProjectIdAndDeletedAtIsNull(Long projectId);
    Optional<Ticket> findByIdAndDeletedAtIsNull(Long id);
    List<Ticket> findAllByProjectIdAndDeletedAtIsNotNull(Long projectId);
    List<Ticket> findAllByDeletedAtIsNullAndStatusNot(TicketStatus status);
    int countByProjectIdAndAssigneeIdAndDeletedAtIsNullAndStatusNot(Long projectId, Long assigneeId, TicketStatus status);
}

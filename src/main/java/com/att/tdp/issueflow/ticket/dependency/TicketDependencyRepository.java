package com.att.tdp.issueflow.ticket.dependency;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TicketDependencyRepository extends JpaRepository<TicketDependency, Long> {

    List<TicketDependency> findAllByTicketId(Long ticketId);

    boolean existsByTicketIdAndBlockerId(Long ticketId, Long blockerId);

    void deleteByTicketIdAndBlockerId(Long ticketId, Long blockerId);
}

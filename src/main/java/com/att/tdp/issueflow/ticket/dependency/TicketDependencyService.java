package com.att.tdp.issueflow.ticket.dependency;

import com.att.tdp.issueflow.ticket.Ticket;
import com.att.tdp.issueflow.ticket.TicketRepository;
import com.att.tdp.issueflow.ticket.TicketService;
import com.att.tdp.issueflow.ticket.dto.TicketResponse;
import com.att.tdp.issueflow.common.EntityNotFoundException;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketDependencyService {

    private final TicketDependencyRepository dependencyRepository;
    private final TicketRepository ticketRepository;
    private final TicketService ticketService;

    public TicketDependency addDependency(Long ticketId, Long blockerId) {
        Ticket ticket = ticketService.findActiveOrThrow(ticketId);
        Ticket blocker = ticketService.findActiveOrThrow(blockerId);

        if (!ticket.getProjectId().equals(blocker.getProjectId())) {
            throw new IllegalArgumentException("Blocker ticket must belong to the same project");
        }
        if (ticketId.equals(blockerId)) {
            throw new IllegalArgumentException("A ticket cannot block itself");
        }
        if (dependencyRepository.existsByTicketIdAndBlockerId(ticketId, blockerId)) {
            throw new IllegalArgumentException("Dependency already exists");
        }

        return dependencyRepository.save(
                TicketDependency.builder()
                        .ticketId(ticketId)
                        .blockerId(blockerId)
                        .build());
    }

    public List<TicketResponse> listDependencies(Long ticketId) {
        ticketService.findActiveOrThrow(ticketId);
        return dependencyRepository.findAllByTicketId(ticketId).stream()
                .map(dep -> ticketRepository.findByIdAndDeletedAtIsNull(dep.getBlockerId())
                        .map(ticketService::toResponse)
                        .orElse(null))
                .filter(r -> r != null)
                .toList();
    }

    @Transactional
    public void removeDependency(Long ticketId, Long blockerId) {
        ticketService.findActiveOrThrow(ticketId);
        if (!dependencyRepository.existsByTicketIdAndBlockerId(ticketId, blockerId)) {
            throw new EntityNotFoundException("Dependency", ticketId + "/" + blockerId);
        }
        dependencyRepository.deleteByTicketIdAndBlockerId(ticketId, blockerId);
    }
}

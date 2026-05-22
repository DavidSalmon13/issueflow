package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.common.EntityNotFoundException;
import com.att.tdp.issueflow.project.ProjectService;
import com.att.tdp.issueflow.ticket.dto.CreateTicketRequest;
import com.att.tdp.issueflow.ticket.dto.TicketResponse;
import com.att.tdp.issueflow.ticket.dto.UpdateTicketRequest;
import com.att.tdp.issueflow.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;

@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final ProjectService projectService;
    private final UserService userService;

    public TicketResponse createTicket(CreateTicketRequest request) {
        projectService.findActiveOrThrow(request.getProjectId());
        if (request.getAssigneeId() != null) {
            userService.findOrThrow(request.getAssigneeId());
        }
        Ticket ticket = Ticket.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .status(request.getStatus())
                .priority(request.getPriority())
                .type(request.getType())
                .projectId(request.getProjectId())
                .assigneeId(request.getAssigneeId())
                .dueDate(request.getDueDate())
                .build();
        // TODO: auto-assignment if assigneeId is null (Step 14)
        return toResponse(ticketRepository.save(ticket));
    }

    public List<TicketResponse> getTicketsByProject(Long projectId) {
        return ticketRepository.findAllByProjectIdAndDeletedAtIsNull(projectId)
                .stream().map(this::toResponse).toList();
    }

    public TicketResponse getTicketById(Long id) {
        return toResponse(findActiveOrThrow(id));
    }

    public TicketResponse updateTicket(Long id, UpdateTicketRequest request) {
        Ticket ticket = findActiveOrThrow(id);

        if (ticket.getStatus() == TicketStatus.DONE) {
            throw new IllegalStateException("Cannot update a DONE ticket");
        }

        if (request.getStatus() != null && request.getStatus() != ticket.getStatus()) {
            if (!ticket.getStatus().isValidTransition(request.getStatus())) {
                throw new IllegalStateException(
                        "Invalid status transition: " + ticket.getStatus() + " -> " + request.getStatus());
            }
            if (request.getStatus() == TicketStatus.DONE) {
                // TODO: check for unresolved blockers (Step 8)
            }
            ticket.setStatus(request.getStatus());
        }

        if (request.getTitle() != null) ticket.setTitle(request.getTitle());
        if (request.getDescription() != null) ticket.setDescription(request.getDescription());
        if (request.getPriority() != null) {
            ticket.setPriority(request.getPriority());
            ticket.setOverdue(false);
        }
        if (request.getAssigneeId() != null) {
            userService.findOrThrow(request.getAssigneeId());
            ticket.setAssigneeId(request.getAssigneeId());
        }

        return toResponse(ticketRepository.save(ticket));
    }

    public void deleteTicket(Long id) {
        Ticket ticket = findActiveOrThrow(id);
        ticket.setDeletedAt(LocalDateTime.now());
        ticketRepository.save(ticket);
    }

    public List<TicketResponse> getDeletedTickets(Long projectId) {
        return ticketRepository.findAllByProjectIdAndDeletedAtIsNotNull(projectId)
                .stream().map(this::toResponse).toList();
    }

    public TicketResponse restoreTicket(Long id) {
        Ticket ticket = ticketRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Ticket", id));
        ticket.setDeletedAt(null);
        return toResponse(ticketRepository.save(ticket));
    }

    public Ticket findActiveOrThrow(Long id) {
        return ticketRepository.findByIdAndDeletedAtIsNull(id)
                .orElseThrow(() -> new EntityNotFoundException("Ticket", id));
    }

    public TicketResponse toResponse(Ticket ticket) {
        return TicketResponse.builder()
                .id(ticket.getId())
                .title(ticket.getTitle())
                .description(ticket.getDescription())
                .status(ticket.getStatus())
                .priority(ticket.getPriority())
                .type(ticket.getType())
                .projectId(ticket.getProjectId())
                .assigneeId(ticket.getAssigneeId())
                .dueDate(ticket.getDueDate())
                .isOverdue(ticket.isOverdue())
                .version(ticket.getVersion())
                .deletedAt(ticket.getDeletedAt())
                .createdAt(ticket.getCreatedAt())
                .updatedAt(ticket.getUpdatedAt())
                .mentionedUsers(Collections.emptyList())
                .build();
    }
}

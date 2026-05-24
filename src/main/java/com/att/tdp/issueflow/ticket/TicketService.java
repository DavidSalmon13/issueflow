package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.EntityNotFoundException;
import com.att.tdp.issueflow.project.ProjectService;
import com.att.tdp.issueflow.security.SecurityUtils;
import com.att.tdp.issueflow.ticket.dependency.TicketDependencyRepository;
import com.att.tdp.issueflow.ticket.dto.CreateTicketRequest;
import com.att.tdp.issueflow.ticket.dto.TicketResponse;
import com.att.tdp.issueflow.ticket.dto.UpdateTicketRequest;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class TicketService {

    private final TicketRepository ticketRepository;
    private final ProjectService projectService;
    private final UserService userService;
    private final AuditLogService auditLogService;
    private final TicketDependencyRepository dependencyRepository;
    private final WorkloadService workloadService;

    public TicketResponse createTicket(CreateTicketRequest request) {
        projectService.findActiveOrThrow(request.getProjectId());
        Long assigneeId = request.getAssigneeId();
        if (assigneeId != null) {
            userService.findOrThrow(assigneeId);
        } else {
            Optional<User> leastLoaded = workloadService.findLeastLoadedDeveloper(request.getProjectId());
            if (leastLoaded.isPresent()) {
                assigneeId = leastLoaded.get().getId();
            }
        }
        Ticket ticket = Ticket.builder()
                .title(request.getTitle())
                .description(request.getDescription())
                .status(TicketStatus.TODO)
                .priority(request.getPriority())
                .type(request.getType())
                .projectId(request.getProjectId())
                .assigneeId(assigneeId)
                .dueDate(request.getDueDate())
                .build();
        TicketResponse response = toResponse(ticketRepository.save(ticket));
        auditLogService.log("TICKET", response.getId(), "CREATE", SecurityUtils.currentUsername(), null, Map.of("title", response.getTitle()));
        if (request.getAssigneeId() == null && assigneeId != null) {
            auditLogService.log("TICKET", response.getId(), "AUTO_ASSIGN", "SYSTEM", null,
                    Map.of("assigneeId", assigneeId.toString()));
        }
        return response;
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
                boolean hasOpenBlockers = dependencyRepository.findAllByTicketId(id).stream()
                        .anyMatch(dep -> {
                            Ticket blocker = ticketRepository.findByIdAndDeletedAtIsNull(dep.getBlockerId()).orElse(null);
                            return blocker != null && blocker.getStatus() != TicketStatus.DONE;
                        });
                if (hasOpenBlockers) {
                    throw new IllegalStateException("Ticket has unresolved blockers");
                }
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
        if (request.getDueDate() != null) ticket.setDueDate(request.getDueDate());

        TicketResponse response = toResponse(ticketRepository.save(ticket));
        auditLogService.log("TICKET", id, "UPDATE", SecurityUtils.currentUsername(), null, Map.of("status", response.getStatus().name()));
        return response;
    }

    public void deleteTicket(Long id) {
        Ticket ticket = findActiveOrThrow(id);
        ticket.setDeletedAt(LocalDateTime.now());
        ticketRepository.save(ticket);
        auditLogService.log("TICKET", id, "DELETE", SecurityUtils.currentUsername(), null, Map.of());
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

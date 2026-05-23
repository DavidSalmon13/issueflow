package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.project.ProjectService;
import com.att.tdp.issueflow.ticket.dependency.TicketDependency;
import com.att.tdp.issueflow.ticket.dependency.TicketDependencyRepository;
import com.att.tdp.issueflow.ticket.dto.UpdateTicketRequest;
import com.att.tdp.issueflow.user.UserService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private ProjectService projectService;
    @Mock private UserService userService;
    @Mock private AuditLogService auditLogService;
    @Mock private TicketDependencyRepository dependencyRepository;
    @Mock private WorkloadService workloadService;

    @InjectMocks private TicketService ticketService;

    private Ticket makeTicket(Long id, TicketStatus status) {
        return Ticket.builder()
                .id(id).title("T").status(status)
                .priority(TicketPriority.LOW).type(TicketType.BUG).projectId(1L)
                .build();
    }

    private void stubSave() {
        when(ticketRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
    }

    @Test
    void validTransition_todoToInProgress_succeeds() {
        Ticket ticket = makeTicket(1L, TicketStatus.TODO);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));
        stubSave();

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setStatus(TicketStatus.IN_PROGRESS);
        ticketService.updateTicket(1L, req);

        verify(ticketRepository).save(argThat(t -> ((Ticket) t).getStatus() == TicketStatus.IN_PROGRESS));
    }

    @Test
    void validTransition_inProgressToInReview_succeeds() {
        Ticket ticket = makeTicket(1L, TicketStatus.IN_PROGRESS);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));
        stubSave();

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setStatus(TicketStatus.IN_REVIEW);
        ticketService.updateTicket(1L, req);

        verify(ticketRepository).save(any());
    }

    @Test
    void validTransition_inReviewToDone_noBlockers_succeeds() {
        Ticket ticket = makeTicket(1L, TicketStatus.IN_REVIEW);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));
        when(dependencyRepository.findAllByTicketId(1L)).thenReturn(List.of());
        stubSave();

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setStatus(TicketStatus.DONE);
        ticketService.updateTicket(1L, req);

        verify(ticketRepository).save(any());
    }

    @Test
    void invalidTransition_backward_throwsIllegalState() {
        Ticket ticket = makeTicket(1L, TicketStatus.IN_PROGRESS);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setStatus(TicketStatus.TODO);

        assertThatThrownBy(() -> ticketService.updateTicket(1L, req))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void invalidTransition_skipStep_throwsIllegalState() {
        Ticket ticket = makeTicket(1L, TicketStatus.TODO);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setStatus(TicketStatus.DONE);

        assertThatThrownBy(() -> ticketService.updateTicket(1L, req))
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void updateDoneTicket_throwsIllegalState() {
        Ticket ticket = makeTicket(1L, TicketStatus.DONE);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setTitle("New Title");

        assertThatThrownBy(() -> ticketService.updateTicket(1L, req))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("DONE");
    }

    @Test
    void transitionToDone_withOpenBlocker_throwsIllegalState() {
        Ticket ticket = makeTicket(1L, TicketStatus.IN_REVIEW);
        Ticket blocker = makeTicket(2L, TicketStatus.TODO);

        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));
        when(dependencyRepository.findAllByTicketId(1L)).thenReturn(
                List.of(TicketDependency.builder().ticketId(1L).blockerId(2L).build())
        );
        when(ticketRepository.findByIdAndDeletedAtIsNull(2L)).thenReturn(Optional.of(blocker));

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setStatus(TicketStatus.DONE);

        assertThatThrownBy(() -> ticketService.updateTicket(1L, req))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("unresolved blockers");
    }

    @Test
    void manualPriorityChange_clearsIsOverdue() {
        Ticket ticket = makeTicket(1L, TicketStatus.IN_PROGRESS);
        ticket.setOverdue(true);
        when(ticketRepository.findByIdAndDeletedAtIsNull(1L)).thenReturn(Optional.of(ticket));
        stubSave();

        UpdateTicketRequest req = new UpdateTicketRequest();
        req.setPriority(TicketPriority.HIGH);
        ticketService.updateTicket(1L, req);

        verify(ticketRepository).save(argThat(t -> !((Ticket) t).isOverdue()));
    }
}

package com.att.tdp.issueflow.scheduler;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.ticket.Ticket;
import com.att.tdp.issueflow.ticket.TicketPriority;
import com.att.tdp.issueflow.ticket.TicketRepository;
import com.att.tdp.issueflow.ticket.TicketStatus;
import com.att.tdp.issueflow.ticket.TicketType;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class EscalationSchedulerTest {

    @Mock private TicketRepository ticketRepository;
    @Mock private AuditLogService auditLogService;

    @InjectMocks private EscalationScheduler scheduler;

    private Ticket overdueTicket(TicketPriority priority, boolean overdue) {
        Ticket t = Ticket.builder()
                .id(1L).title("T")
                .status(TicketStatus.IN_PROGRESS)
                .priority(priority).type(TicketType.BUG).projectId(1L)
                .dueDate(LocalDateTime.now().minusDays(1))
                .build();
        t.setOverdue(overdue);
        return t;
    }

    @Test
    void overdueLowTicket_bumpedToMedium() {
        Ticket ticket = overdueTicket(TicketPriority.LOW, false);
        when(ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.MEDIUM);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void overdueMediumTicket_bumpedToHigh() {
        Ticket ticket = overdueTicket(TicketPriority.MEDIUM, false);
        when(ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.HIGH);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void overdueHighTicket_bumpedToCritical() {
        Ticket ticket = overdueTicket(TicketPriority.HIGH, false);
        when(ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.getPriority()).isEqualTo(TicketPriority.CRITICAL);
        verify(ticketRepository).save(ticket);
    }

    @Test
    void overdueCriticalTicket_isOverdueFlagSetTrue() {
        Ticket ticket = overdueTicket(TicketPriority.CRITICAL, false);
        when(ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        assertThat(ticket.isOverdue()).isTrue();
        verify(ticketRepository).save(ticket);
    }

    @Test
    void overdueCriticalTicket_alreadyFlagged_notSavedAgain() {
        Ticket ticket = overdueTicket(TicketPriority.CRITICAL, true);
        when(ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        verify(ticketRepository, never()).save(any());
    }

    @Test
    void ticketWithNoDueDate_notEscalated() {
        Ticket ticket = Ticket.builder()
                .id(1L).title("T").status(TicketStatus.IN_PROGRESS)
                .priority(TicketPriority.LOW).type(TicketType.BUG).projectId(1L)
                .dueDate(null).build();
        when(ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        verify(ticketRepository, never()).save(any());
    }

    @Test
    void ticketWithFutureDueDate_notEscalated() {
        Ticket ticket = Ticket.builder()
                .id(1L).title("T").status(TicketStatus.IN_PROGRESS)
                .priority(TicketPriority.LOW).type(TicketType.BUG).projectId(1L)
                .dueDate(LocalDateTime.now().plusDays(1)).build();
        when(ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE))
                .thenReturn(List.of(ticket));

        scheduler.escalateOverdueTickets();

        verify(ticketRepository, never()).save(any());
    }
}

package com.att.tdp.issueflow.scheduler;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.ticket.Ticket;
import com.att.tdp.issueflow.ticket.TicketPriority;
import com.att.tdp.issueflow.ticket.TicketRepository;
import com.att.tdp.issueflow.ticket.TicketStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class EscalationScheduler {

    private final TicketRepository ticketRepository;
    private final AuditLogService auditLogService;

    @Scheduled(fixedRate = 60000)
    public void escalateOverdueTickets() {
        List<Ticket> candidates = ticketRepository.findAllByDeletedAtIsNullAndStatusNot(TicketStatus.DONE);
        LocalDateTime now = LocalDateTime.now();

        for (Ticket ticket : candidates) {
            if (ticket.getDueDate() == null || !ticket.getDueDate().isBefore(now)) {
                continue;
            }

            if (ticket.getPriority() == TicketPriority.CRITICAL) {
                if (!ticket.isOverdue()) {
                    ticket.setOverdue(true);
                    ticketRepository.save(ticket);
                    auditLogService.log("TICKET", ticket.getId(), "AUTO_ESCALATE", "SYSTEM", null,
                            Map.of("priority", "CRITICAL", "isOverdue", true));
                }
            } else {
                TicketPriority oldPriority = ticket.getPriority();
                TicketPriority bumped = oldPriority.next();
                ticket.setPriority(bumped);
                ticketRepository.save(ticket);
                auditLogService.log("TICKET", ticket.getId(), "AUTO_ESCALATE", "SYSTEM", null,
                        Map.of("oldPriority", oldPriority.name(), "newPriority", bumped.name()));
            }
        }
    }
}

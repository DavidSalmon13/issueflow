package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.ticket.dto.WorkloadEntry;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import com.att.tdp.issueflow.user.UserRole;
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

    public List<WorkloadEntry> getWorkload(Long projectId) {
        return userRepository.findAllByRoleOrderByIdAsc(UserRole.DEVELOPER).stream()
                .map(user -> WorkloadEntry.builder()
                        .userId(user.getId())
                        .username(user.getUsername())
                        .openTicketCount(ticketRepository
                                .countByProjectIdAndAssigneeIdAndDeletedAtIsNullAndStatusNot(
                                        projectId, user.getId(), TicketStatus.DONE))
                        .build())
                .sorted(Comparator.comparingInt(WorkloadEntry::getOpenTicketCount)
                        .thenComparingLong(WorkloadEntry::getUserId))
                .toList();
    }

    public Optional<User> findLeastLoadedDeveloper(Long projectId) {
        List<WorkloadEntry> workload = getWorkload(projectId);
        if (workload.isEmpty()) {
            return Optional.empty();
        }
        return userRepository.findById(workload.get(0).getUserId());
    }
}

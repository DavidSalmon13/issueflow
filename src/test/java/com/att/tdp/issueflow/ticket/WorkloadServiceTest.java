package com.att.tdp.issueflow.ticket;

import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import com.att.tdp.issueflow.user.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class WorkloadServiceTest {

    @Mock private UserRepository userRepository;
    @Mock private TicketRepository ticketRepository;

    @InjectMocks private WorkloadService workloadService;

    private User developer(Long id, String username) {
        return User.builder().id(id).username(username)
                .email(username + "@test.com").fullName(username)
                .role(UserRole.DEVELOPER).password("pass").build();
    }

    private void stubCount(Long projectId, Long userId, int count) {
        when(ticketRepository.countByProjectIdAndAssigneeIdAndDeletedAtIsNullAndStatusNot(
                projectId, userId, TicketStatus.DONE)).thenReturn(count);
    }

    @Test
    void leastLoadedDeveloper_selected() {
        User devA = developer(1L, "devA");
        User devB = developer(2L, "devB");

        when(userRepository.findAllByRoleOrderByIdAsc(UserRole.DEVELOPER)).thenReturn(List.of(devA, devB));
        stubCount(1L, 1L, 2);
        stubCount(1L, 2L, 1);
        when(userRepository.findById(2L)).thenReturn(Optional.of(devB));

        Optional<User> result = workloadService.findLeastLoadedDeveloper(1L);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(2L);
    }

    @Test
    void tieBreaking_oldestUserSelected() {
        User devA = developer(1L, "devA");
        User devB = developer(2L, "devB");

        when(userRepository.findAllByRoleOrderByIdAsc(UserRole.DEVELOPER)).thenReturn(List.of(devA, devB));
        stubCount(1L, 1L, 1);
        stubCount(1L, 2L, 1);
        when(userRepository.findById(1L)).thenReturn(Optional.of(devA));

        Optional<User> result = workloadService.findLeastLoadedDeveloper(1L);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(1L);
    }

    @Test
    void noDevelopers_returnsEmptyOptional() {
        when(userRepository.findAllByRoleOrderByIdAsc(UserRole.DEVELOPER)).thenReturn(List.of());

        Optional<User> result = workloadService.findLeastLoadedDeveloper(1L);

        assertThat(result).isEmpty();
    }

    @Test
    void adminUsersExcluded_fromCandidates() {
        when(userRepository.findAllByRoleOrderByIdAsc(UserRole.DEVELOPER)).thenReturn(List.of());

        workloadService.findLeastLoadedDeveloper(1L);

        verify(userRepository).findAllByRoleOrderByIdAsc(UserRole.DEVELOPER);
        verify(userRepository, never()).findAllByRoleOrderByIdAsc(UserRole.ADMIN);
    }

    @Test
    void doneTicketsNotCounted_inWorkload() {
        User devA = developer(1L, "devA");
        User devB = developer(2L, "devB");

        when(userRepository.findAllByRoleOrderByIdAsc(UserRole.DEVELOPER)).thenReturn(List.of(devA, devB));
        // devA has 1 non-DONE ticket (DONE tickets excluded from count)
        stubCount(1L, 1L, 1);
        // devB has 3 non-DONE tickets
        stubCount(1L, 2L, 3);
        when(userRepository.findById(1L)).thenReturn(Optional.of(devA));

        Optional<User> result = workloadService.findLeastLoadedDeveloper(1L);

        assertThat(result).isPresent();
        assertThat(result.get().getId()).isEqualTo(1L);
    }
}

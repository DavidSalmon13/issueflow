package com.att.tdp.issueflow.comment.mention;

import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import com.att.tdp.issueflow.user.UserRole;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class MentionServiceTest {

    @Mock private MentionRepository mentionRepository;
    @Mock private UserRepository userRepository;

    @InjectMocks private MentionService mentionService;

    @Test
    void extractUsernames_singleMention() {
        Set<String> usernames = mentionService.extractUsernames("hello @alice");
        assertThat(usernames).containsExactly("alice");
    }

    @Test
    void extractUsernames_multipleMentions() {
        Set<String> usernames = mentionService.extractUsernames("@alice and @bob");
        assertThat(usernames).containsExactlyInAnyOrder("alice", "bob");
    }

    @Test
    void extractUsernames_noMentions_returnsEmpty() {
        Set<String> usernames = mentionService.extractUsernames("no mentions here");
        assertThat(usernames).isEmpty();
    }

    @Test
    void syncMentions_caseInsensitive() {
        User user = User.builder().id(1L).username("alice").email("alice@test.com")
                .fullName("Alice").role(UserRole.DEVELOPER).password("pass").build();
        when(userRepository.findByUsernameIgnoreCase("Alice")).thenReturn(Optional.of(user));

        mentionService.syncMentions(10L, "Hello @Alice");

        verify(userRepository).findByUsernameIgnoreCase("Alice");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<Mention>> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(mentionRepository).saveAll(captor.capture());

        List<Mention> saved = new ArrayList<>();
        captor.getValue().forEach(saved::add);
        assertThat(saved).hasSize(1);
        assertThat(saved.get(0).getUserId()).isEqualTo(1L);
    }

    @Test
    void syncMentions_unknownUsername_silentlySkipped() {
        when(userRepository.findByUsernameIgnoreCase(any())).thenReturn(Optional.empty());

        mentionService.syncMentions(10L, "Hello @nobody");

        @SuppressWarnings("unchecked")
        ArgumentCaptor<Iterable<Mention>> captor = ArgumentCaptor.forClass(Iterable.class);
        verify(mentionRepository).saveAll(captor.capture());

        List<Mention> saved = new ArrayList<>();
        captor.getValue().forEach(saved::add);
        assertThat(saved).isEmpty();
    }

    @Test
    void syncMentions_deletesOldMentions_beforeInserting() {
        // content has no @mentions so userRepository is never called
        mentionService.syncMentions(10L, "some content");

        verify(mentionRepository).deleteAllByCommentId(10L);
    }
}

package com.att.tdp.issueflow.comment.mention;

import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MentionService {

    private static final Pattern MENTION_PATTERN = Pattern.compile("@(\\w+)", Pattern.CASE_INSENSITIVE);

    private final MentionRepository mentionRepository;
    private final UserRepository userRepository;

    public Set<String> extractUsernames(String content) {
        Matcher matcher = MENTION_PATTERN.matcher(content);
        Set<String> usernames = new java.util.HashSet<>();
        while (matcher.find()) {
            usernames.add(matcher.group(1));
        }
        return usernames;
    }

    @Transactional
    public void syncMentions(Long commentId, String content) {
        mentionRepository.deleteAllByCommentId(commentId);
        Set<String> usernames = extractUsernames(content);
        List<Mention> mentions = usernames.stream()
                .map(username -> userRepository.findByUsernameIgnoreCase(username))
                .filter(Optional::isPresent)
                .map(Optional::get)
                .map(user -> Mention.builder()
                        .commentId(commentId)
                        .userId(user.getId())
                        .build())
                .collect(Collectors.toList());
        mentionRepository.saveAll(mentions);
    }
}

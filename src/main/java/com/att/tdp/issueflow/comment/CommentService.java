package com.att.tdp.issueflow.comment;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.comment.dto.CommentResponse;
import com.att.tdp.issueflow.comment.dto.CreateCommentRequest;
import com.att.tdp.issueflow.comment.dto.MentionedUserDto;
import com.att.tdp.issueflow.comment.dto.UpdateCommentRequest;
import com.att.tdp.issueflow.comment.mention.Mention;
import com.att.tdp.issueflow.comment.mention.MentionRepository;
import com.att.tdp.issueflow.comment.mention.MentionService;
import com.att.tdp.issueflow.common.EntityNotFoundException;
import com.att.tdp.issueflow.security.SecurityUtils;
import com.att.tdp.issueflow.ticket.TicketService;
import com.att.tdp.issueflow.user.User;
import com.att.tdp.issueflow.user.UserRepository;
import com.att.tdp.issueflow.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final TicketService ticketService;
    private final UserService userService;
    private final AuditLogService auditLogService;
    private final MentionService mentionService;
    private final MentionRepository mentionRepository;
    private final UserRepository userRepository;

    public CommentResponse createComment(Long ticketId, CreateCommentRequest request) {
        ticketService.findActiveOrThrow(ticketId);
        String username = SecurityUtils.currentUsername();
        User author = userRepository.findByUsername(username)
                .orElseThrow(() -> new EntityNotFoundException("User", username));
        Comment comment = Comment.builder()
                .ticketId(ticketId)
                .authorId(author.getId())
                .content(request.getContent())
                .build();
        Comment saved = commentRepository.save(comment);
        mentionService.syncMentions(saved.getId(), saved.getContent());
        CommentResponse response = toResponse(saved);
        auditLogService.log("COMMENT", response.getId(), "CREATE", username, null, Map.of("ticketId", ticketId));
        return response;
    }

    public List<CommentResponse> getCommentsByTicket(Long ticketId) {
        return commentRepository.findAllByTicketId(ticketId)
                .stream().map(this::toResponse).toList();
    }

    public CommentResponse updateComment(Long id, UpdateCommentRequest request) {
        Comment comment = findOrThrow(id);
        comment.setContent(request.getContent());
        Comment saved = commentRepository.save(comment);
        mentionService.syncMentions(saved.getId(), saved.getContent());
        CommentResponse response = toResponse(saved);
        auditLogService.log("COMMENT", id, "UPDATE", SecurityUtils.currentUsername(), null, Map.of());
        return response;
    }

    public void deleteComment(Long id) {
        findOrThrow(id);
        mentionRepository.deleteAllByCommentId(id);
        commentRepository.deleteById(id);
        auditLogService.log("COMMENT", id, "DELETE", SecurityUtils.currentUsername(), null, Map.of());
    }

    private Comment findOrThrow(Long id) {
        return commentRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Comment", id));
    }

    public CommentResponse toResponse(Comment comment) {
        List<MentionedUserDto> mentionedUsers = mentionRepository
                .findAllByCommentId(comment.getId())
                .stream()
                .map(mention -> userRepository.findById(mention.getUserId()))
                .filter(java.util.Optional::isPresent)
                .map(java.util.Optional::get)
                .map(user -> new MentionedUserDto(user.getId(), user.getUsername(), user.getFullName()))
                .toList();

        return CommentResponse.builder()
                .id(comment.getId())
                .ticketId(comment.getTicketId())
                .authorId(comment.getAuthorId())
                .content(comment.getContent())
                .version(comment.getVersion())
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .mentionedUsers(mentionedUsers)
                .build();
    }

    public List<CommentResponse> getMentionsForUser(Long userId) {
        userService.findOrThrow(userId);
        return mentionRepository
                .findAllByUserId(userId, Sort.by(Sort.Direction.DESC, "createdAt"))
                .stream()
                .map(Mention::getCommentId)
                .distinct()
                .map(commentId -> commentRepository.findById(commentId))
                .filter(java.util.Optional::isPresent)
                .map(java.util.Optional::get)
                .map(this::toResponse)
                .toList();
    }
}

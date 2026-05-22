package com.att.tdp.issueflow.comment;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.comment.dto.CommentResponse;
import com.att.tdp.issueflow.comment.dto.CreateCommentRequest;
import com.att.tdp.issueflow.comment.dto.UpdateCommentRequest;
import com.att.tdp.issueflow.common.EntityNotFoundException;
import com.att.tdp.issueflow.ticket.TicketService;
import com.att.tdp.issueflow.user.UserService;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Collections;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class CommentService {

    private final CommentRepository commentRepository;
    private final TicketService ticketService;
    private final UserService userService;
    private final AuditLogService auditLogService;

    public CommentResponse createComment(Long ticketId, CreateCommentRequest request) {
        ticketService.findActiveOrThrow(ticketId);
        userService.findOrThrow(request.getAuthorId());
        Comment comment = Comment.builder()
                .ticketId(ticketId)
                .authorId(request.getAuthorId())
                .content(request.getContent())
                .build();
        CommentResponse response = toResponse(commentRepository.save(comment));
        // TODO: sync mentions after save (Step 12)
        auditLogService.log("COMMENT", response.getId(), "CREATE", "SYSTEM", null, Map.of("ticketId", ticketId));
        return response;
    }

    public List<CommentResponse> getCommentsByTicket(Long ticketId) {
        return commentRepository.findAllByTicketId(ticketId)
                .stream().map(this::toResponse).toList();
    }

    public CommentResponse updateComment(Long id, UpdateCommentRequest request) {
        Comment comment = findOrThrow(id);
        comment.setContent(request.getContent());
        CommentResponse response = toResponse(commentRepository.save(comment));
        // TODO: sync mentions after save (Step 12)
        auditLogService.log("COMMENT", id, "UPDATE", "SYSTEM", null, Map.of());
        return response;
    }

    public void deleteComment(Long id) {
        findOrThrow(id);
        // TODO: delete mentions (Step 12)
        commentRepository.deleteById(id);
        auditLogService.log("COMMENT", id, "DELETE", "SYSTEM", null, Map.of());
    }

    private Comment findOrThrow(Long id) {
        return commentRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Comment", id));
    }

    public CommentResponse toResponse(Comment comment) {
        return CommentResponse.builder()
                .id(comment.getId())
                .ticketId(comment.getTicketId())
                .authorId(comment.getAuthorId())
                .content(comment.getContent())
                .version(comment.getVersion())
                .createdAt(comment.getCreatedAt())
                .updatedAt(comment.getUpdatedAt())
                .mentionedUsers(Collections.emptyList())
                .build();
    }
}

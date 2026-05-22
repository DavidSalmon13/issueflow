package com.att.tdp.issueflow.comment.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CommentResponse {
    private Long id;
    private Long ticketId;
    private Long authorId;
    private String content;
    private Long version;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private List<MentionedUserDto> mentionedUsers;
}

package com.att.tdp.issueflow.attachment;

import lombok.*;

import java.time.LocalDateTime;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AttachmentResponse {
    private Long id;
    private Long ticketId;
    private String fileName;
    private String contentType;
    private Long fileSize;
    private Long uploadedById;
    private LocalDateTime createdAt;
}

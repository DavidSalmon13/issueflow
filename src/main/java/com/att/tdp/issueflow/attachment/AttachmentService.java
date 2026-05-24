package com.att.tdp.issueflow.attachment;

import com.att.tdp.issueflow.audit.AuditLogService;
import com.att.tdp.issueflow.common.EntityNotFoundException;
import com.att.tdp.issueflow.security.SecurityUtils;
import com.att.tdp.issueflow.ticket.TicketService;
import com.att.tdp.issueflow.user.UserService;
import com.att.tdp.issueflow.user.dto.UserResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;

@Service
@RequiredArgsConstructor
public class AttachmentService {

    private static final long MAX_SIZE = 10L * 1024 * 1024;
    private static final Set<String> ALLOWED_TYPES = Set.of(
            "image/png", "image/jpeg", "application/pdf", "text/plain");

    private final AttachmentRepository attachmentRepository;
    private final TicketService ticketService;
    private final UserService userService;
    private final AuditLogService auditLogService;

    public AttachmentResponse upload(Long ticketId, MultipartFile file) {
        ticketService.findActiveOrThrow(ticketId);
        UserResponse uploader = userService.getUserByUsername(SecurityUtils.currentUsername());
        Long uploadedById = uploader.getId();

        String contentType = file.getContentType();
        if (contentType == null || !ALLOWED_TYPES.contains(contentType)) {
            throw new IllegalArgumentException("Unsupported file type: " + contentType);
        }
        if (file.getSize() > MAX_SIZE) {
            throw new IllegalArgumentException("File exceeds maximum allowed size of 10MB");
        }

        byte[] data;
        try {
            data = file.getBytes();
        } catch (IOException e) {
            throw new IllegalStateException("Failed to read uploaded file", e);
        }

        Attachment attachment = Attachment.builder()
                .ticketId(ticketId)
                .fileName(file.getOriginalFilename())
                .contentType(contentType)
                .fileData(data)
                .fileSize(file.getSize())
                .uploadedById(uploadedById)
                .build();

        AttachmentResponse response = toResponse(attachmentRepository.save(attachment));
        auditLogService.log("ATTACHMENT", response.getId(), "CREATE", SecurityUtils.currentUsername(), null,
                Map.of("ticketId", ticketId, "fileName", file.getOriginalFilename() != null ? file.getOriginalFilename() : ""));
        return response;
    }

    public List<AttachmentResponse> listByTicket(Long ticketId) {
        ticketService.findActiveOrThrow(ticketId);
        return attachmentRepository.findAllByTicketId(ticketId).stream().map(this::toResponse).toList();
    }

    public ResponseEntity<byte[]> download(Long id) {
        Attachment attachment = findOrThrow(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + attachment.getFileName() + "\"")
                .contentType(MediaType.parseMediaType(attachment.getContentType()))
                .body(attachment.getFileData());
    }

    public void delete(Long id) {
        Attachment attachment = findOrThrow(id);
        attachmentRepository.deleteById(id);
        auditLogService.log("ATTACHMENT", id, "DELETE", SecurityUtils.currentUsername(), null,
                Map.of("ticketId", attachment.getTicketId(), "fileName", attachment.getFileName()));
    }

    private Attachment findOrThrow(Long id) {
        return attachmentRepository.findById(id)
                .orElseThrow(() -> new EntityNotFoundException("Attachment", id));
    }

    private AttachmentResponse toResponse(Attachment a) {
        return AttachmentResponse.builder()
                .id(a.getId())
                .ticketId(a.getTicketId())
                .fileName(a.getFileName())
                .contentType(a.getContentType())
                .fileSize(a.getFileSize())
                .uploadedById(a.getUploadedById())
                .createdAt(a.getCreatedAt())
                .build();
    }
}

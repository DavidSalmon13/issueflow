package com.att.tdp.issueflow.attachment;

import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;

@RestController
@RequiredArgsConstructor
public class AttachmentController {

    private final AttachmentService attachmentService;

    @PostMapping("/tickets/{ticketId}/attachments")
    public ResponseEntity<AttachmentResponse> upload(
            @PathVariable Long ticketId,
            @RequestParam Long uploadedById,
            @RequestParam MultipartFile file) {
        return ResponseEntity.ok(attachmentService.upload(ticketId, uploadedById, file));
    }

    @GetMapping("/tickets/{ticketId}/attachments")
    public ResponseEntity<List<AttachmentResponse>> listByTicket(@PathVariable Long ticketId) {
        return ResponseEntity.ok(attachmentService.listByTicket(ticketId));
    }

    @GetMapping("/attachments/{id}")
    public ResponseEntity<byte[]> download(@PathVariable Long id) {
        return attachmentService.download(id);
    }

    @DeleteMapping("/attachments/{id}")
    public ResponseEntity<Void> delete(@PathVariable Long id) {
        attachmentService.delete(id);
        return ResponseEntity.noContent().build();
    }
}

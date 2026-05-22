package com.att.tdp.issueflow.audit;

import lombok.RequiredArgsConstructor;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/audit-logs")
@RequiredArgsConstructor
public class AuditLogController {

    private final AuditLogRepository auditLogRepository;

    @GetMapping
    public ResponseEntity<List<AuditLog>> getAuditLogs(
            @RequestParam(required = false) String entityType,
            @RequestParam(required = false) Long entityId,
            @RequestParam(required = false) String action,
            @RequestParam(required = false) String actor) {

        Specification<AuditLog> spec = Specification.where(null);
        if (entityType != null) spec = spec.and((r, q, cb) -> cb.equal(r.get("entityType"), entityType));
        if (entityId != null) spec = spec.and((r, q, cb) -> cb.equal(r.get("entityId"), entityId));
        if (action != null) spec = spec.and((r, q, cb) -> cb.equal(r.get("action"), action));
        if (actor != null) spec = spec.and((r, q, cb) -> cb.equal(r.get("actor"), actor));

        return ResponseEntity.ok(auditLogRepository.findAll(spec));
    }
}

package com.att.tdp.issueflow.ticket.dependency;

import com.att.tdp.issueflow.ticket.dto.TicketResponse;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/tickets/{ticketId}/dependencies")
@RequiredArgsConstructor
public class DependencyController {

    private final TicketDependencyService dependencyService;

    @PostMapping
    public ResponseEntity<TicketDependency> addDependency(
            @PathVariable Long ticketId,
            @Valid @RequestBody AddDependencyRequest request) {
        return ResponseEntity.ok(dependencyService.addDependency(ticketId, request.getBlockedBy()));
    }

    @GetMapping
    public ResponseEntity<List<TicketResponse>> listDependencies(@PathVariable Long ticketId) {
        return ResponseEntity.ok(dependencyService.listDependencies(ticketId));
    }

    @DeleteMapping("/{blockerId}")
    public ResponseEntity<Void> removeDependency(
            @PathVariable Long ticketId,
            @PathVariable Long blockerId) {
        dependencyService.removeDependency(ticketId, blockerId);
        return ResponseEntity.noContent().build();
    }
}

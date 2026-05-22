package com.att.tdp.issueflow.controller;

import com.att.tdp.issueflow.dto.request.AddDependencyRequest;
import com.att.tdp.issueflow.dto.response.TicketDependencyResponse;
import com.att.tdp.issueflow.service.TicketDependencyService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/tickets/{ticketId}/dependencies")
@RequiredArgsConstructor
public class TicketDependencyController {

    private final TicketDependencyService ticketDependencyService;

    @GetMapping
    public ResponseEntity<List<TicketDependencyResponse>> getDependencies(@PathVariable Long ticketId) {
        return ResponseEntity.ok(ticketDependencyService.getDependencies(ticketId));
    }

    @PostMapping
    public ResponseEntity<TicketDependencyResponse> addDependency(@PathVariable Long ticketId,
                                                                   @Valid @RequestBody AddDependencyRequest request) {
        return ResponseEntity.ok(ticketDependencyService.addDependency(ticketId, request));
    }

    @DeleteMapping("/{dependsOnId}")
    public ResponseEntity<Void> removeDependency(@PathVariable Long ticketId,
                                                 @PathVariable Long dependsOnId) {
        ticketDependencyService.removeDependency(ticketId, dependsOnId);
        return ResponseEntity.ok().build();
    }
}

package com.att.tdp.issueflow.controller;

import com.att.tdp.issueflow.dto.response.MentionPageResponse;
import com.att.tdp.issueflow.service.MentionService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/users/{userId}/mentions")
@RequiredArgsConstructor
public class MentionController {

    private final MentionService mentionService;

    @GetMapping
    public ResponseEntity<MentionPageResponse> getMentions(
            @PathVariable Long userId,
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "20") int pageSize) {
        return ResponseEntity.ok(mentionService.getMentionsForUser(userId, page, pageSize));
    }
}

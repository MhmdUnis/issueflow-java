package com.att.tdp.issueflow.controller;

import com.att.tdp.issueflow.dto.response.CsvImportResponse;
import com.att.tdp.issueflow.service.CsvService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

@RestController
@RequestMapping("/tickets")
@RequiredArgsConstructor
public class CsvController {

    private final CsvService csvService;

    @GetMapping("/export")
    public ResponseEntity<byte[]> exportTickets(@RequestParam Long projectId) {
        byte[] csv = csvService.exportTickets(projectId);
        return ResponseEntity.ok()
                .contentType(MediaType.parseMediaType("text/csv"))
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"tickets-" + projectId + ".csv\"")
                .body(csv);
    }

    @PostMapping(value = "/import", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CsvImportResponse> importTickets(
            @RequestParam Long projectId,
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(csvService.importTickets(projectId, file));
    }
}

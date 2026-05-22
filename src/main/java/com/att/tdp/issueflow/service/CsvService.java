package com.att.tdp.issueflow.service;

import com.att.tdp.issueflow.dto.request.CreateTicketRequest;
import com.att.tdp.issueflow.dto.response.CsvImportResponse;
import com.att.tdp.issueflow.entity.Ticket;
import com.att.tdp.issueflow.entity.TicketPriority;
import com.att.tdp.issueflow.entity.TicketType;
import com.att.tdp.issueflow.repository.TicketRepository;
import lombok.RequiredArgsConstructor;
import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVParser;
import org.apache.commons.csv.CSVPrinter;
import org.apache.commons.csv.CSVRecord;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.OutputStreamWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;

@Service
@RequiredArgsConstructor
public class CsvService {

    private static final String[] EXPORT_HEADERS = {
            "id", "title", "description", "status", "priority", "type",
            "assigneeId", "dueDate", "createdAt"
    };

    private final TicketRepository ticketRepository;
    private final ProjectService projectService;
    private final TicketService ticketService;
    private final AuditLogService auditLogService;

    public byte[] exportTickets(Long projectId) {
        projectService.findActiveOrThrow(projectId);
        List<Ticket> tickets = ticketRepository.findAllByProjectIdAndDeletedFalse(projectId);

        try (ByteArrayOutputStream out = new ByteArrayOutputStream();
             OutputStreamWriter writer = new OutputStreamWriter(out, StandardCharsets.UTF_8);
             CSVPrinter printer = new CSVPrinter(writer,
                     CSVFormat.DEFAULT.builder().setHeader(EXPORT_HEADERS).build())) {

            for (Ticket t : tickets) {
                printer.printRecord(
                        t.getId(),
                        t.getTitle(),
                        t.getDescription(),
                        t.getStatus(),
                        t.getPriority(),
                        t.getType(),
                        t.getAssignee() != null ? t.getAssignee().getId() : "",
                        t.getDueDate() != null ? t.getDueDate().toString() : "",
                        t.getCreatedAt() != null ? t.getCreatedAt().toString() : ""
                );
            }

            printer.flush();
            auditLogService.log("PROJECT", projectId, "TICKETS_EXPORTED",
                    "Exported " + tickets.size() + " tickets");
            return out.toByteArray();

        } catch (IOException e) {
            throw new RuntimeException("Failed to generate CSV export: " + e.getMessage(), e);
        }
    }

    public CsvImportResponse importTickets(Long projectId, MultipartFile file) {
        projectService.findActiveOrThrow(projectId);

        int importedCount = 0;
        int failedCount = 0;
        List<String> errors = new ArrayList<>();

        try (BufferedReader reader = new BufferedReader(
                new InputStreamReader(file.getInputStream(), StandardCharsets.UTF_8));
             CSVParser parser = CSVFormat.DEFAULT.builder()
                     .setHeader()
                     .setSkipHeaderRecord(true)
                     .setIgnoreHeaderCase(true)
                     .setTrim(true)
                     .build()
                     .parse(reader)) {

            int rowNum = 1;
            for (CSVRecord record : parser) {
                rowNum++;
                try {
                    CreateTicketRequest request = parseRow(record, projectId);
                    ticketService.createTicket(request);
                    importedCount++;
                } catch (Exception e) {
                    failedCount++;
                    errors.add("Row " + rowNum + ": " + e.getMessage());
                }
            }

        } catch (IOException e) {
            throw new RuntimeException("Failed to parse CSV file: " + e.getMessage(), e);
        }

        auditLogService.log("PROJECT", projectId, "TICKETS_IMPORTED",
                "Imported " + importedCount + ", failed " + failedCount);

        return CsvImportResponse.builder()
                .importedCount(importedCount)
                .failedCount(failedCount)
                .errors(errors)
                .build();
    }

    private CreateTicketRequest parseRow(CSVRecord record, Long projectId) {
        CreateTicketRequest request = new CreateTicketRequest();
        request.setProjectId(projectId);
        request.setTitle(getField(record, "title"));
        request.setDescription(getField(record, "description"));
        request.setPriority(TicketPriority.valueOf(getField(record, "priority").toUpperCase()));
        request.setType(TicketType.valueOf(getField(record, "type").toUpperCase()));

        String assigneeIdStr = getField(record, "assigneeId");
        if (assigneeIdStr != null && !assigneeIdStr.isBlank()) {
            request.setAssigneeId(Long.parseLong(assigneeIdStr));
        }

        String dueDateStr = getField(record, "dueDate");
        if (dueDateStr != null && !dueDateStr.isBlank()) {
            request.setDueDate(LocalDate.parse(dueDateStr));
        }

        return request;
    }

    private String getField(CSVRecord record, String name) {
        try {
            return record.get(name);
        } catch (IllegalArgumentException e) {
            return null;
        }
    }
}

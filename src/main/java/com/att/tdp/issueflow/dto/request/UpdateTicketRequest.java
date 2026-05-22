package com.att.tdp.issueflow.dto.request;

import com.att.tdp.issueflow.entity.TicketPriority;
import com.att.tdp.issueflow.entity.TicketStatus;
import com.att.tdp.issueflow.entity.TicketType;
import lombok.Data;

import java.time.LocalDate;

@Data
public class UpdateTicketRequest {

    private String title;
    private String description;
    private TicketPriority priority;
    private TicketType type;
    private TicketStatus status;
    private Long assigneeId;
    private LocalDate dueDate;
}

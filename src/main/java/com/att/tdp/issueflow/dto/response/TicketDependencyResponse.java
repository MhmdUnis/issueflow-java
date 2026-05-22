package com.att.tdp.issueflow.dto.response;

import com.att.tdp.issueflow.entity.TicketDependency;
import com.att.tdp.issueflow.entity.TicketStatus;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TicketDependencyResponse {

    private Long id;
    private Long ticketId;
    private Long dependsOnId;
    private TicketStatus dependsOnStatus;

    public static TicketDependencyResponse from(TicketDependency dep) {
        return TicketDependencyResponse.builder()
                .id(dep.getId())
                .ticketId(dep.getTicket().getId())
                .dependsOnId(dep.getDependsOn().getId())
                .dependsOnStatus(dep.getDependsOn().getStatus())
                .build();
    }
}

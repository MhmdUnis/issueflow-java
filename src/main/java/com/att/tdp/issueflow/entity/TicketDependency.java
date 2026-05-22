package com.att.tdp.issueflow.entity;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "ticket_dependencies",
        uniqueConstraints = @UniqueConstraint(columnNames = {"ticket_id", "depends_on_id"}))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TicketDependency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne
    @JoinColumn(name = "ticket_id", nullable = false)
    private Ticket ticket;

    @ManyToOne
    @JoinColumn(name = "depends_on_id", nullable = false)
    private Ticket dependsOn;
}

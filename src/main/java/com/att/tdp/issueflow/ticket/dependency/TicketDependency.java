package com.att.tdp.issueflow.ticket.dependency;

import jakarta.persistence.*;
import lombok.*;

@Entity
@Table(name = "ticket_dependencies")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class TicketDependency {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false)
    private Long ticketId;

    @Column(nullable = false)
    private Long blockerId;
}

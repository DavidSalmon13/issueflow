package com.att.tdp.issueflow.ticket.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class WorkloadEntry {
    private Long userId;
    private String username;
    private int openTicketCount;
}

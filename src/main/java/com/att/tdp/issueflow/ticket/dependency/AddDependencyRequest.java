package com.att.tdp.issueflow.ticket.dependency;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AddDependencyRequest {

    @NotNull
    private Long blockerId;
}

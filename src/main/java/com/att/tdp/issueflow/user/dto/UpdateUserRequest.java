package com.att.tdp.issueflow.user.dto;

import com.att.tdp.issueflow.user.UserRole;
import lombok.Data;

@Data
public class UpdateUserRequest {
    private String fullName;
    private UserRole role;
}

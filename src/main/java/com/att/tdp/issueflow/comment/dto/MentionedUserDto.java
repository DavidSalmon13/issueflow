package com.att.tdp.issueflow.comment.dto;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class MentionedUserDto {
    private Long id;
    private String username;
    private String fullName;
}

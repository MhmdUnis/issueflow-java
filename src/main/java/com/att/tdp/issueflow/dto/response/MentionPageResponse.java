package com.att.tdp.issueflow.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class MentionPageResponse {
    private List<CommentResponse> data;
    private long total;
    private int page;
}

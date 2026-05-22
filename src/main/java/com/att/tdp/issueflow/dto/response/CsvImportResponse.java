package com.att.tdp.issueflow.dto.response;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class CsvImportResponse {

    private int importedCount;
    private int failedCount;
    private List<String> errors;
}

package com.tracelens.response.ingestion;

import com.fasterxml.jackson.annotation.JsonInclude;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record IngestionRecordError(
        int index,
        String identifier,
        String field,
        String message
) {
}

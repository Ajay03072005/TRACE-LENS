package com.tracelens.response.ingestion;

import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.List;

@JsonInclude(JsonInclude.Include.NON_EMPTY)
public record TelemetryIngestionResponse(
        int received,
        int accepted,
        int rejected,
        List<IngestionRecordError> errors
) {

    public static TelemetryIngestionResponse of(
            int received,
            int accepted,
            int rejected,
            List<IngestionRecordError> errors
    ) {
        return new TelemetryIngestionResponse(
                received,
                accepted,
                rejected,
                errors == null || errors.isEmpty() ? List.of() : errors
        );
    }
}

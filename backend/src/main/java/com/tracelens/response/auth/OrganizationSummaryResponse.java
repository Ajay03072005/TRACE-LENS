package com.tracelens.response.auth;

import java.util.UUID;

public record OrganizationSummaryResponse(
        UUID id,
        String name
) {
}

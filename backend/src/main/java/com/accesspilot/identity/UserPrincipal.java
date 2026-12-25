package com.accesspilot.identity;

import java.util.UUID;

public record UserPrincipal(
        UUID userId,
        UUID tenantId,
        String tenantSlug,
        String email,
        String displayName,
        String department,
        Role role
) {}

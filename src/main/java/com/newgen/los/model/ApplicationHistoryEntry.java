package com.newgen.los.model;

import java.time.LocalDateTime;

public record ApplicationHistoryEntry(
        String action,
        String oldStatus,
        String newStatus,
        String performedBy,
        LocalDateTime performedAt,
        String remarks) {
}

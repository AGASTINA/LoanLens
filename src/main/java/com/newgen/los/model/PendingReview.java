package com.newgen.los.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PendingReview(
        long applicationId,
        String applicationNumber,
        String customerName,
        BigDecimal requestedAmount,
        LocalDateTime submittedAt) {
}

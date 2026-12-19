package com.newgen.los.model;

import java.math.BigDecimal;
import java.time.LocalDateTime;

public record PendingApplication(
        long applicationId,
        String applicationNumber,
        String customerName,
        String mobile,
        String product,
        String branchCode,
        BigDecimal requestedAmount,
        LocalDateTime submittedAt,
        long daysWaiting,
        boolean overdue) {
}

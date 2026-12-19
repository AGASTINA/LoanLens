package com.newgen.los.model;

import java.nio.file.Path;

public record OverdueRunResult(
        long runId,
        int applicationsProcessed,
        int alertsCreated,
        Path csvPath) {
}

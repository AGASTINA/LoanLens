package com.newgen.los.model;

import java.util.List;

public record ReportData(List<String> headers, List<List<String>> rows) {
}

package com.newgen.los.model;

import java.math.BigDecimal;
import java.util.List;

public record Assessment(
        boolean eligible,
        BigDecimal emi,
        BigDecimal foirPercentage,
        List<String> reasons) {
}

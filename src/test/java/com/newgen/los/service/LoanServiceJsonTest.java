package com.newgen.los.service;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

class LoanServiceJsonTest {
    @Test
    void serializesEligibilityReasonsAsValidJsonStrings() {
        assertEquals("[\"quote: \\\"x\\\"\",\"slash: \\\\\",\"line\\nbreak\"]",
                LoanService.jsonReasons(List.of("quote: \"x\"", "slash: \\", "line\nbreak")));
    }
}

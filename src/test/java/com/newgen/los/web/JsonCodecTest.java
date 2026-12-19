package com.newgen.los.web;

import com.newgen.los.model.Assessment;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;

class JsonCodecTest {
    @Test
    void encodesRecordsCollectionsAndEscapedText() {
        Assessment assessment = new Assessment(false, new BigDecimal("123.45"),
                new BigDecimal("51.2000"), List.of("FOIR exceeds 50%", "bad \"value\""));

        assertEquals("{\"result\":{\"eligible\":false,\"emi\":123.45,\"foirPercentage\":51.2000,"
                        + "\"reasons\":[\"FOIR exceeds 50%\",\"bad \\\"value\\\"\"]}}",
                JsonCodec.encode(Map.of("result", assessment)));
    }
}

package com.investment.approval.service;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class ApprovalCalculatorTest {

    @ParameterizedTest
    @CsvSource({
        "0.01, 1",
        "999.99, 1",
        "1000, 1",
        "1000.01, 2",
        "2000, 2",
        "2000.01, 3",
        "3000, 3",
        "10000.01, 11",
        "9999999999.99, 10000000"
    })
    void shouldRoundEachStartedThousandUp(String amount, int expected) {
        assertEquals(
            expected,
            ApprovalCalculator.calculateRequiredApprovals(new BigDecimal(amount))
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-0.01", "-1000"})
    void shouldRejectNonPositiveAmount(String amount) {
        assertThrows(IllegalArgumentException.class,
            () -> ApprovalCalculator.calculateRequiredApprovals(new BigDecimal(amount)));
    }

    @Test
    void shouldRejectNullAmount() {
        assertThrows(IllegalArgumentException.class,
            () -> ApprovalCalculator.calculateRequiredApprovals(null));
    }
}

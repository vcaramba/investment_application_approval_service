package com.investment.approval.dto;

import jakarta.validation.Validation;
import jakarta.validation.Validator;
import jakarta.validation.ValidatorFactory;

import org.junit.jupiter.api.AfterAll;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

import java.math.BigDecimal;

import static org.assertj.core.api.Assertions.assertThat;

class CreateInvestmentApplicationRequestTest {

    private static ValidatorFactory factory;
    private static Validator validator;

    @BeforeAll
    static void setUpValidator() {
        factory = Validation.buildDefaultValidatorFactory();
        validator = factory.getValidator();
    }

    @AfterAll
    static void closeValidator() {
        factory.close();
    }

    private CreateInvestmentApplicationRequest request(BigDecimal amount) {
        return new CreateInvestmentApplicationRequest(
            "New laptops", "Equipment replacement", amount, "EUR", 1L, 2L
        );
    }

    @ParameterizedTest
    @ValueSource(strings = {"0.01", "1000.01", "9999999999.99"})
    void shouldAcceptValidAmounts(String amount) {
        assertThat(validator.validate(request(new BigDecimal(amount)))).isEmpty();
    }

    @ParameterizedTest
    @ValueSource(strings = {"0", "-1", "1.001", "10000000000.00"})
    void shouldRejectInvalidAmounts(String amount) {
        assertThat(validator.validate(request(new BigDecimal(amount))))
            .anyMatch(violation -> violation.getPropertyPath().toString().equals("amount"));
    }

    @Test
    void shouldRejectMissingOrInvalidRequiredFields() {
        var invalid = new CreateInvestmentApplicationRequest(
            " ", "", null, "eur", 0L, null
        );

        assertThat(validator.validate(invalid))
            .extracting(violation -> violation.getPropertyPath().toString())
            .contains("title", "description", "amount", "currency", "categoryId", "costCenterId");
    }

    @Test
    void shouldRejectTitleLongerThanDatabaseColumn() {
        var invalid = new CreateInvestmentApplicationRequest(
            "a".repeat(201), "Valid description", new BigDecimal("1000"), "EUR", 1L, 2L
        );

        assertThat(validator.validate(invalid))
            .anyMatch(violation -> violation.getPropertyPath().toString().equals("title"));
    }
}

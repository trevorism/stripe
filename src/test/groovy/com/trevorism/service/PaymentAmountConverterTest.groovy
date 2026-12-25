package com.trevorism.service

import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class PaymentAmountConverterTest {

    @ParameterizedTest
    @CsvSource([
            "1.15, 115",
            "2.30, 230",
            "8.45, 845",
            "20.15, 2015",
            "4.99, 499",
            "10.00, 1000",
            "0.99, 99",
            "0.01, 1",
            "123.45, 12345",
            "1234.56, 123456"
    ])
    void testDollarsToCents(double dollars, long expectedCents) {
        assert PaymentAmountConverter.dollarsToCents(dollars) == expectedCents
    }

    @ParameterizedTest
    @CsvSource([
            "1.004, 100",
            "1.005, 101",
            "1.006, 101"
    ])
    void testSubCentAmountsRoundHalfUp(double dollars, long expectedCents) {
        assert PaymentAmountConverter.dollarsToCents(dollars) == expectedCents
    }
}

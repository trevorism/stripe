package com.trevorism.service

import groovy.transform.TypeChecked

import java.math.RoundingMode

@TypeChecked
class PaymentAmountConverter {

    static long dollarsToCents(double dollars) {
        return BigDecimal.valueOf(dollars).setScale(2, RoundingMode.HALF_UP).movePointRight(2).longValueExact()
    }
}

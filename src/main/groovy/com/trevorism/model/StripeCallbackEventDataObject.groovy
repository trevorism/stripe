package com.trevorism.model

class StripeCallbackEventDataObject {

    static final String ORIGIN_SERVICE_METADATA_KEY = "originService"

    String id
    String object
    long created
    long amount
    long amount_total
    String customer
    String status
    String payment_status
    String mode
    String subscription
    Map metadata

    boolean isPaidPaymentCheckoutFrom(String originService) {
        return object == BillingEvent.CHECKOUT_SESSION_OBJECT &&
                mode == BillingEvent.PAYMENT_MODE &&
                payment_status == BillingEvent.PAID_PAYMENT_STATUS &&
                metadata?.get(ORIGIN_SERVICE_METADATA_KEY) == originService
    }
}

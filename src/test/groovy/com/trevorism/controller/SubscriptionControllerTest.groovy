package com.trevorism.controller

import com.stripe.model.Subscription
import com.stripe.param.checkout.SessionCreateParams
import com.trevorism.model.BillingSubscription
import com.trevorism.model.PaymentRequest
import com.trevorism.model.PortalRequest
import com.trevorism.service.BillingEventService
import io.micronaut.http.HttpStatus
import io.micronaut.http.exceptions.HttpStatusException
import io.micronaut.security.authentication.Authentication
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

class SubscriptionControllerTest {

    @ParameterizedTest
    @CsvSource([
            "10.00, 1000",
            "1.15, 115",
            "2.30, 230",
            "8.45, 845",
            "20.15, 2015",
            "4.99, 499"
    ])
    void testMonthlyLineItemChargesTheExactCentAmount(double dollars, long expectedCents) {
        SessionCreateParams.LineItem.PriceData priceData =
                SubscriptionController.createMonthlyPriceData(new PaymentRequest(name: "membership", dollars: dollars))

        assert priceData.unitAmount == expectedCents
        assert priceData.currency == "usd"
        assert priceData.recurring.interval == SessionCreateParams.LineItem.PriceData.Recurring.Interval.MONTH
    }

    @Test
    void testCreateSessionRejectsAnAmountOtherThanTheSubscriptionPrice() {
        SubscriptionController controller = new SubscriptionController()

        try {
            controller.createSession(new PaymentRequest(name: "membership", dollars: 9.99), { } as Authentication)
            assert false
        } catch (HttpStatusException e) {
            assert e.status == HttpStatus.BAD_REQUEST
        }
    }

    @Test
    void testGetSubscription() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [getSubscription: {auth -> new BillingSubscription([amount: 10])}] as BillingEventService
        def subscription = controller.getSubscription({ } as Authentication)
        assert subscription.amount == 10d
    }

    @Test
    void testGetSubscriptionForCustomer() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [getSubscriptionForCustomer: { String customerId ->
            new BillingSubscription([customerId: customerId, active: true])
        }] as BillingEventService

        def subscription = controller.getSubscriptionForCustomer("cus_abc")

        assert subscription.customerId == "cus_abc"
        assert subscription.active
    }

    @Test
    void testGetSubscriptionForCustomerReportsInactiveRatherThanFailing() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [getSubscriptionForCustomer: { String customerId ->
            new BillingSubscription([customerId: customerId, active: false])
        }] as BillingEventService

        def subscription = controller.getSubscriptionForCustomer("cus_lapsed")

        assert subscription.customerId == "cus_lapsed"
        assert !subscription.active
    }

    @Test
    void testGetSubscriptionForCustomerTranslatesFailureToNotFoundWithoutLeakingDetails() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [getSubscriptionForCustomer: { String customerId ->
            throw new RuntimeException("stripe: invalid api key sk_live_secret")
        }] as BillingEventService

        try {
            controller.getSubscriptionForCustomer("cus_missing")
            assert false
        } catch (HttpStatusException e) {
            assert e.status == HttpStatus.NOT_FOUND
            assert e.message == "Unable to look up subscription"
            assert !e.message.contains("sk_live_secret")
        }
    }

    @Test
    void testGetSubscriptionForCustomerRejectsABlankCustomerId() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [getSubscriptionForCustomer: { String customerId ->
            throw new IllegalStateException("should not be called")
        }] as BillingEventService

        try {
            controller.getSubscriptionForCustomer("   ")
            assert false
        } catch (HttpStatusException e) {
            assert e.status == HttpStatus.BAD_REQUEST
        }
    }

    @Test
    void testDeleteSubscription() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [cancelSubscription: {auth -> true}] as BillingEventService
        def result = controller.deleteSubscription({ } as Authentication)
        assert result
    }

    @Test
    void testDeleteSubscriptionTranslatesFailureToNotFoundWithoutLeakingDetails() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [cancelSubscription: { auth ->
            throw new RuntimeException("stripe: invalid api key sk_live_secret")
        }] as BillingEventService

        try {
            controller.deleteSubscription({ } as Authentication)
            assert false
        } catch (HttpStatusException e) {
            assert e.status == HttpStatus.NOT_FOUND
            assert !e.message.contains("sk_live_secret")
        }
    }

    @Test
    void testCreatePortalSessionPassesTheReturnUrlThrough() {
        String captured = null
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [createPortalSession: { auth, String returnUrl ->
            captured = returnUrl
            return [url: "https://billing.stripe.com/session/abc"]
        }] as BillingEventService

        def session = controller.createPortalSession(new PortalRequest(returnUrl: "https://trevorism.com/tenant"),
                { } as Authentication)

        assert captured == "https://trevorism.com/tenant"
        assert session.url == "https://billing.stripe.com/session/abc"
    }

    @Test
    void testCreatePortalSessionTranslatesFailureWithoutLeakingDetails() {
        SubscriptionController controller = new SubscriptionController()
        controller.billingEventService = [createPortalSession: { auth, String returnUrl ->
            throw new RuntimeException("stripe: invalid api key sk_live_secret")
        }] as BillingEventService

        try {
            controller.createPortalSession(new PortalRequest(), { } as Authentication)
            assert false
        } catch (HttpStatusException e) {
            assert e.status == HttpStatus.BAD_REQUEST
            assert !e.message.contains("sk_live_secret")
        }
    }
}

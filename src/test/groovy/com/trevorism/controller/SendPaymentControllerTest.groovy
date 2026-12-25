package com.trevorism.controller

import com.stripe.param.checkout.SessionCreateParams
import com.trevorism.PropertiesProvider
import com.trevorism.model.PaymentRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.exceptions.HttpStatusException
import io.micronaut.security.authentication.Authentication
import io.micronaut.security.authentication.ServerAuthentication
import org.junit.jupiter.api.Test
import org.junit.jupiter.params.ParameterizedTest
import org.junit.jupiter.params.provider.CsvSource

import static org.junit.jupiter.api.Assertions.assertThrows

class SendPaymentControllerTest {

    @Test
    void testCreatePaymentIntentMetadata() {
        Authentication authentication = createSampleAuthentication()
        def map = SendPaymentController.createIdentityMetadata(authentication)
        assert map["userId"] == "test_id"
        assert map["tenantId"] == "test_tenant"
    }

    @Test
    void testCreatePaymentIntentMetadataEmptyAuth() {
        def map = SendPaymentController.createIdentityMetadata({ } as Authentication)
        assert !map
    }

    @Test
    void testCreatePaymentIntentMetadataAnonymous() {
        def map = SendPaymentController.createIdentityMetadata(null)
        assert !map
    }

    @Test
    void testBillingOriginIsCarriedInSessionMetadata() {
        def map = SendPaymentController.createSessionMetadata(new PaymentRequest(originService: "billing"))
        assert map == [originService: "billing"]
    }

    @Test
    void testNoOriginLeavesSessionMetadataEmpty() {
        assert !SendPaymentController.createSessionMetadata(new PaymentRequest())
    }

    @Test
    void testUnknownOriginIsRejectedBeforeStripeIsCalled() {
        HttpStatusException e = assertThrows(HttpStatusException) {
            SendPaymentController.createSessionMetadata(new PaymentRequest(originService: "elsewhere"))
        }
        assert e.status == HttpStatus.BAD_REQUEST
    }

    @ParameterizedTest
    @CsvSource([
            "1.15, 115",
            "2.30, 230",
            "8.45, 845",
            "20.15, 2015",
            "4.99, 499",
            "10.00, 1000",
            "0.99, 99"
    ])
    void testLineItemChargesTheExactCentAmount(double dollars, long expectedCents) {
        SessionCreateParams.LineItem.PriceData priceData =
                SendPaymentController.createPriceData(new PaymentRequest(name: "widget", dollars: dollars))

        assert priceData.unitAmount == expectedCents
        assert priceData.currency == "usd"
    }

    @Test
    void testCreateSessionRejectsAmountsBelowTheMinimum() {
        SendPaymentController controller = createControllerWithStubbedApiKey()

        HttpStatusException e = assertThrows(HttpStatusException) {
            controller.createSession(new PaymentRequest(name: "widget", dollars: 0.98), createSampleAuthentication())
        }

        assert e.status == HttpStatus.BAD_REQUEST
        assert e.message.contains("insufficient funds")
    }

    @Test
    void testCreateSessionRejectsAnUnknownOriginServiceBeforeStripeIsCalled() {
        SendPaymentController controller = createControllerWithStubbedApiKey()

        HttpStatusException e = assertThrows(HttpStatusException) {
            controller.createSession(new PaymentRequest(name: "widget", dollars: 1.15, originService: "elsewhere"),
                    createSampleAuthentication())
        }

        assert e.status == HttpStatus.BAD_REQUEST
        assert e.message.contains("unknown origin service")
    }

    static SendPaymentController createControllerWithStubbedApiKey() {
        SendPaymentController controller = new SendPaymentController()
        controller.@propertiesProvider = [getProperty: { String key -> "sk_test_key" }] as PropertiesProvider
        return controller
    }

    static Authentication createSampleAuthentication() {
        new ServerAuthentication("trevor", ["ROLE_USER"], [id:"test_id","tenant":"test_tenant"])
    }
}

package com.trevorism.controller

import com.trevorism.model.PaymentRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.exceptions.HttpStatusException
import io.micronaut.security.authentication.Authentication
import io.micronaut.security.authentication.ServerAuthentication
import org.junit.jupiter.api.Test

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

    static Authentication createSampleAuthentication() {
        new ServerAuthentication("trevor", ["ROLE_USER"], [id:"test_id","tenant":"test_tenant"])
    }
}

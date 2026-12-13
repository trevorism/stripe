package com.trevorism.service

import com.google.gson.Gson
import com.trevorism.http.util.InvalidRequestException
import com.trevorism.https.SecureHttpClient
import org.junit.jupiter.api.Test

import static org.junit.jupiter.api.Assertions.assertThrows

class BillingReceiveConfirmationServiceTest {

    private static final String BILLING_URL = "https://billing.trade.trevorism.com"

    @Test
    void testConfirmPostsTheSessionIdToBilling() {
        String capturedUrl = null
        String capturedBody = null
        SecureHttpClient client = [post: { String url, String body ->
            capturedUrl = url
            capturedBody = body
            return '{"status":"CONFIRMED"}'
        }] as SecureHttpClient

        new BillingReceiveConfirmationService(BILLING_URL, client).confirm("cs_test_billing")

        assert capturedUrl == "https://billing.trade.trevorism.com/api/payment/stripe/confirm"
        assert new Gson().fromJson(capturedBody, Map) == [sessionId: "cs_test_billing"]
    }

    @Test
    void testUnknownReceiveIsNotRetried() {
        SecureHttpClient client = failingClient(new InvalidRequestException(new RuntimeException("no receive"), 422))

        new BillingReceiveConfirmationService(BILLING_URL, client).confirm("cs_test_unknown")
    }

    @Test
    void testMalformedRequestPropagatesSoTheContractBreakIsVisible() {
        SecureHttpClient client = failingClient(new InvalidRequestException(new RuntimeException("sessionId is required"), 400))

        InvalidRequestException e = assertThrows(InvalidRequestException) {
            new BillingReceiveConfirmationService(BILLING_URL, client).confirm("cs_test_billing")
        }
        assert e.statusCode == 400
    }

    @Test
    void testMissingRoutePropagatesSoTheContractBreakIsVisible() {
        SecureHttpClient client = failingClient(new InvalidRequestException(new RuntimeException("not found"), 404))

        InvalidRequestException e = assertThrows(InvalidRequestException) {
            new BillingReceiveConfirmationService(BILLING_URL, client).confirm("cs_test_billing")
        }
        assert e.statusCode == 404
    }

    @Test
    void testBillingServerErrorPropagatesSoStripeRetries() {
        SecureHttpClient client = failingClient(new InvalidRequestException(new RuntimeException("down"), 503))

        InvalidRequestException e = assertThrows(InvalidRequestException) {
            new BillingReceiveConfirmationService(BILLING_URL, client).confirm("cs_test_billing")
        }
        assert e.statusCode == 503
    }

    @Test
    void testAuthorizationFailurePropagatesSoStripeRetries() {
        SecureHttpClient client = failingClient(new InvalidRequestException(new RuntimeException("forbidden"), 403))

        assertThrows(InvalidRequestException) {
            new BillingReceiveConfirmationService(BILLING_URL, client).confirm("cs_test_billing")
        }
    }

    @Test
    void testNetworkFailurePropagatesSoStripeRetries() {
        SecureHttpClient client = failingClient(new InvalidRequestException(new IOException("connection reset")))

        assertThrows(InvalidRequestException) {
            new BillingReceiveConfirmationService(BILLING_URL, client).confirm("cs_test_billing")
        }
    }

    private static SecureHttpClient failingClient(InvalidRequestException failure) {
        return [post: { String url, String body -> throw failure }] as SecureHttpClient
    }
}

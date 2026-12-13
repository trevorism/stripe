package com.trevorism.service

import com.google.gson.Gson
import com.trevorism.http.util.InvalidRequestException
import com.trevorism.https.AppClientSecureHttpClient
import com.trevorism.https.SecureHttpClient
import io.micronaut.context.annotation.Value
import jakarta.inject.Inject
import jakarta.inject.Singleton
import org.slf4j.Logger
import org.slf4j.LoggerFactory

@Singleton
class BillingReceiveConfirmationService implements ReceiveConfirmationService {

    private static final Logger log = LoggerFactory.getLogger(BillingReceiveConfirmationService)

    static final String CONFIRM_PATH = "/api/payment/stripe/confirm"
    static final int UNKNOWN_RECEIVE_STATUS = 400

    private final String billingUrl
    private final SecureHttpClient appHttpClient
    private final Gson gson = new Gson()

    @Inject
    BillingReceiveConfirmationService(@Value('${billing.url}') String billingUrl) {
        this(billingUrl, new AppClientSecureHttpClient())
    }

    BillingReceiveConfirmationService(String billingUrl, SecureHttpClient appHttpClient) {
        this.billingUrl = billingUrl
        this.appHttpClient = appHttpClient
    }

    @Override
    void confirm(String sessionId) {
        try {
            appHttpClient.post("${billingUrl}${CONFIRM_PATH}", gson.toJson([sessionId: sessionId]))
            log.info("Confirmed billing receive for checkout session ${sessionId}")
        } catch (InvalidRequestException e) {
            if (e.statusCode != UNKNOWN_RECEIVE_STATUS) {
                throw e
            }
            log.warn("Billing has no receive for checkout session ${sessionId}; not retrying")
        }
    }
}

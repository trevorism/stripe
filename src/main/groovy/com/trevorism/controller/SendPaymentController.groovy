package com.trevorism.controller

import com.stripe.Stripe
import com.stripe.model.checkout.Session
import com.stripe.param.checkout.SessionCreateParams
import com.trevorism.PropertiesProvider
import com.trevorism.model.PaymentRequest
import com.trevorism.model.StripeCallbackEventDataObject
import com.trevorism.model.types.OriginServiceType
import com.trevorism.service.PaymentAmountConverter
import groovy.transform.TypeChecked
import io.micronaut.core.annotation.Nullable
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Post
import io.micronaut.http.exceptions.HttpStatusException
import io.micronaut.security.authentication.Authentication
import io.swagger.v3.oas.annotations.Operation
import io.swagger.v3.oas.annotations.tags.Tag
import jakarta.inject.Inject
import org.slf4j.Logger
import org.slf4j.LoggerFactory
import static com.stripe.param.checkout.SessionCreateParams.LineItem.PriceData.*

@TypeChecked
@Controller("/api/payment")
class SendPaymentController {

    private static final Logger log = LoggerFactory.getLogger(SendPaymentController)

    @Inject
    private PropertiesProvider propertiesProvider

    @Tag(name = "Payment Operations")
    @Operation(summary = "Create a new Stripe Payment Session")
    @Post(value = "/session", produces = MediaType.APPLICATION_JSON, consumes = MediaType.APPLICATION_JSON)
    Map createSession(@Body PaymentRequest paymentRequest, @Nullable Authentication authentication) {
        Stripe.apiKey = propertiesProvider.getProperty("apiKey")
        if (paymentRequest.dollars < 0.99) {
            log.warn("Failed payment attempt of ${paymentRequest.dollars}")
            throw new HttpStatusException(HttpStatus.BAD_REQUEST, "Unable to process; insufficient funds for payment")
        }
        Map<String, String> sessionMetadata = createSessionMetadata(paymentRequest)

        SessionCreateParams.LineItem.PriceData priceData = createPriceData(paymentRequest)
        SessionCreateParams.LineItem lineItem = SessionCreateParams.LineItem.builder()
                .setQuantity(1L)
                .setPriceData(priceData)
                .build()
        SessionCreateParams.PaymentIntentData paymentIntentData = SessionCreateParams.PaymentIntentData.builder()
                .putAllMetadata(createIdentityMetadata(authentication))
                .build()

        SessionCreateParams.Builder builder = SessionCreateParams.builder()
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
                .setMode(SessionCreateParams.Mode.PAYMENT)
                .setSuccessUrl(paymentRequest.successCallbackUrl)
                .setCancelUrl(paymentRequest.failureCallbackUrl)
                .addLineItem(lineItem)
                .setPaymentIntentData(paymentIntentData)
                .putAllMetadata(sessionMetadata)

        Session session = Session.create(builder.build())
        return [id: session.getId(), url: session.getUrl()]
    }

    static SessionCreateParams.LineItem.PriceData createPriceData(PaymentRequest paymentRequest) {
        ProductData productData = ProductData.builder().setName(paymentRequest.name).build()
        return builder()
                .setCurrency("usd")
                .setUnitAmount(PaymentAmountConverter.dollarsToCents(paymentRequest.dollars))
                .setProductData(productData)
                .build()
    }

    static Map<String, String> createSessionMetadata(PaymentRequest paymentRequest) {
        String originService = paymentRequest?.originService
        if (!originService) {
            return [:]
        }
        if (!(originService in OriginServiceType.ALL)) {
            throw new HttpStatusException(HttpStatus.BAD_REQUEST, "Unable to process; unknown origin service")
        }
        return [(StripeCallbackEventDataObject.ORIGIN_SERVICE_METADATA_KEY): originService]
    }

    static Map<String, String> createIdentityMetadata(Authentication authentication) {
        Map<String, String> metadata = new HashMap<>()
        if (authentication?.getAttributes()?.get("id")) {
            metadata.put("userId", authentication.getAttributes().get("id").toString())
        }
        if (authentication?.getAttributes()?.get("tenant")) {
            metadata.put("tenantId", authentication.getAttributes().get("tenant").toString())
        }
        return metadata
    }


}

package com.trevorism.controller

import com.google.gson.Gson
import com.stripe.Stripe
import com.stripe.model.checkout.Session
import com.stripe.net.Webhook
import com.stripe.param.checkout.SessionCreateParams
import com.trevorism.ClasspathBasedPropertiesProvider
import com.trevorism.PropertiesProvider
import com.trevorism.model.BillingSubscription
import com.trevorism.model.PaymentRequest
import com.trevorism.model.PortalRequest
import com.trevorism.model.StripeCallbackEvent
import com.trevorism.secure.Roles
import com.trevorism.secure.Secure
import com.trevorism.service.BillingEventService
import com.trevorism.service.PaymentAmountConverter
import groovy.transform.TypeChecked
import io.micronaut.http.HttpRequest
import io.micronaut.http.HttpStatus
import io.micronaut.http.MediaType
import io.micronaut.http.annotation.Body
import io.micronaut.http.annotation.Controller
import io.micronaut.http.annotation.Delete
import io.micronaut.http.annotation.Get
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
@Controller("/api/subscription")
class SubscriptionController {

    private static final Logger log = LoggerFactory.getLogger(SubscriptionController)

    @Inject
    private PropertiesProvider propertiesProvider

    @Inject
    BillingEventService billingEventService

    @Tag(name = "Subscription Operations")
    @Operation(summary = "Create a new Stripe Subscription")
    @Post(value = "/session", produces = MediaType.APPLICATION_JSON, consumes = MediaType.APPLICATION_JSON)
    @Secure(Roles.USER)
    Map createSession(@Body PaymentRequest paymentRequest, Authentication authentication) {
        Stripe.apiKey = propertiesProvider?.getProperty("apiKey")
        if (paymentRequest.dollars != 10.00d) {
            throw new HttpStatusException(HttpStatus.BAD_REQUEST, "Unable to process; insufficient funds for payment")
        }

        SessionCreateParams.LineItem.PriceData priceData = createMonthlyPriceData(paymentRequest)
        SessionCreateParams.LineItem lineItem = SessionCreateParams.LineItem.builder()
                .setQuantity(1L)
                .setPriceData(priceData)
                .build()
        Map<String, String> identityMetadata = SendPaymentController.createIdentityMetadata(authentication)
        SessionCreateParams.SubscriptionData subscriptionData = SessionCreateParams.SubscriptionData.builder()
                .putAllMetadata(identityMetadata)
                .build()

        SessionCreateParams.Builder builder = SessionCreateParams.builder()
                .addAllowedPaymentMethodType(SessionCreateParams.AllowedPaymentMethodType.CARD)
                .setMode(SessionCreateParams.Mode.SUBSCRIPTION)
                .setSuccessUrl(paymentRequest.successCallbackUrl)
                .setCancelUrl(paymentRequest.failureCallbackUrl)
                .addLineItem(lineItem)
                .setSubscriptionData(subscriptionData)
                .putAllMetadata(identityMetadata)

        Session session = Session.create(builder.build())
        return [id: session.getId(), url: session.getUrl()]
    }

    static SessionCreateParams.LineItem.PriceData createMonthlyPriceData(PaymentRequest paymentRequest) {
        ProductData productData = ProductData.builder().setName(paymentRequest.name).build()
        return builder()
                .setCurrency("usd")
                .setUnitAmount(PaymentAmountConverter.dollarsToCents(paymentRequest.dollars))
                .setRecurring(new Recurring.Builder().setInterval(Recurring.Interval.MONTH).setIntervalCount(1).build())
                .setProductData(productData)
                .build()
    }

    @Tag(name = "Subscription Operations")
    @Operation(summary = "Get a Stripe Subscription for this user **Secure")
    @Get(value = "/", produces = MediaType.APPLICATION_JSON, consumes = MediaType.APPLICATION_JSON)
    @Secure(Roles.USER)
    BillingSubscription getSubscription(Authentication authentication) {
        try{
            return billingEventService.getSubscription(authentication)
        }catch (Exception e){
            throw new HttpStatusException(HttpStatus.NOT_FOUND, e.message)
        }
    }

    @Tag(name = "Subscription Operations")
    @Operation(summary = "Get a Stripe Subscription for a billing customer **Secure")
    @Get(value = "/customer/{customerId}", produces = MediaType.APPLICATION_JSON)
    @Secure(Roles.SYSTEM)
    BillingSubscription getSubscriptionForCustomer(String customerId) {
        if (!customerId?.trim()) {
            throw new HttpStatusException(HttpStatus.BAD_REQUEST, "A stripe customer id is required")
        }
        try {
            return billingEventService.getSubscriptionForCustomer(customerId)
        } catch (Exception e) {
            log.error("Unable to look up subscription for customer ${customerId}", e)
            throw new HttpStatusException(HttpStatus.NOT_FOUND, "Unable to look up subscription")
        }
    }

    @Tag(name = "Subscription Operations")
    @Operation(summary = "Cancel a Stripe Subscription for this user **Secure")
    @Delete(value = "/", produces = MediaType.APPLICATION_JSON, consumes = MediaType.APPLICATION_JSON)
    @Secure(Roles.USER)
    boolean deleteSubscription(Authentication authentication) {
        try {
            return billingEventService.cancelSubscription(authentication)
        } catch (Exception e) {
            log.error("Unable to cancel subscription", e)
            throw new HttpStatusException(HttpStatus.NOT_FOUND, "Unable to cancel subscription")
        }
    }

    @Tag(name = "Subscription Operations")
    @Operation(summary = "Create a Stripe billing portal session for this user **Secure")
    @Post(value = "/portal", produces = MediaType.APPLICATION_JSON, consumes = MediaType.APPLICATION_JSON)
    @Secure(Roles.USER)
    Map createPortalSession(@Body PortalRequest portalRequest, Authentication authentication) {
        try {
            return billingEventService.createPortalSession(authentication, portalRequest?.returnUrl)
        } catch (Exception e) {
            log.error("Unable to create a billing portal session", e)
            throw new HttpStatusException(HttpStatus.BAD_REQUEST, "Unable to create a billing portal session")
        }
    }

}

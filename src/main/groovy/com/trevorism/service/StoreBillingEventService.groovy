package com.trevorism.service

import com.google.gson.Gson
import com.google.gson.GsonBuilder
import com.stripe.Stripe
import com.stripe.model.Subscription
import com.stripe.param.SubscriptionListParams
import com.trevorism.PropertiesProvider
import com.trevorism.data.FastDatastoreRepository
import com.trevorism.data.Repository
import com.trevorism.data.model.filtering.ComplexFilter
import com.trevorism.data.model.filtering.FilterBuilder
import com.trevorism.data.model.filtering.FilterConstants
import com.trevorism.data.model.filtering.SimpleFilter
import com.trevorism.http.HttpClient
import com.trevorism.http.JsonHttpClient
import com.trevorism.https.SecureHttpClient
import com.trevorism.https.SecureHttpClientBase
import com.trevorism.https.token.ObtainTokenFromAuthServiceFromParameter
import com.trevorism.https.token.ObtainTokenFromParameter
import com.trevorism.model.BillingEvent
import com.trevorism.model.BillingSubscription
import com.trevorism.model.InternalTokenRequest
import groovy.transform.TypeChecked
import io.micronaut.security.authentication.Authentication
import jakarta.inject.Inject
import org.slf4j.Logger
import org.slf4j.LoggerFactory

@TypeChecked
@jakarta.inject.Singleton
class StoreBillingEventService implements BillingEventService {

    private static final Logger log = LoggerFactory.getLogger(StoreBillingEventService)

    @Inject
    private PropertiesProvider propertiesProvider

    private HttpClient singletonClient = new JsonHttpClient()
    private Gson gson = new GsonBuilder().disableHtmlEscaping().setDateFormat("yyyy-MM-dd'T'HH:mm:ss'Z'").create()

    @Override
    BillingEvent processBillingEvent(BillingEvent event) {
        try {
            log.info("Processing billing event ${event?.billingId}")
            Repository<BillingEvent> repository = createBillingEventRepository(event.tenantId)
            BillingEvent alreadyRecorded = findByBillingId(repository, event.billingId)
            if (alreadyRecorded) {
                log.info("Billing event ${event.billingId} was already recorded; ignoring the redelivery")
                return alreadyRecorded
            }
            return repository.create(event)
        } catch (Exception e) {
            log.error("Unable to process billing event ${event?.billingId}", e)
            throw e
        }
    }

    @Override
    BillingSubscription getSubscription(Authentication authentication) {
        try {
            Stripe.apiKey = propertiesProvider.getProperty("apiKey")
            String customerId = getCustomerIdFromAuthentication(authentication)
            Subscription subscription = getSubscriptionFromCustomerId(customerId)
            return BillingSubscription.from(subscription)
        } catch (Exception e) {
            log.error("Unable to get subscription", e)
            throw e
        }
    }

    @Override
    BillingSubscription getSubscriptionForCustomer(String customerId) {
        if (!customerId?.trim()) {
            throw new IllegalArgumentException("A stripe customer id is required")
        }
        Stripe.apiKey = propertiesProvider.getProperty("apiKey")

        Subscription activeSubscription = findActiveSubscription(customerId)
        if (!activeSubscription) {
            return new BillingSubscription(customerId: customerId, active: false)
        }
        return BillingSubscription.from(activeSubscription)
    }

    @Override
    Map createPortalSession(Authentication authentication, String returnUrl) {
        if (!returnUrl?.trim()) {
            throw new IllegalArgumentException("A return url is required")
        }
        Stripe.apiKey = propertiesProvider.getProperty("apiKey")
        String customerId = getCustomerIdFromAuthentication(authentication)
        com.stripe.param.billingportal.SessionCreateParams params =
                com.stripe.param.billingportal.SessionCreateParams.builder()
                        .setCustomer(customerId)
                        .setReturnUrl(returnUrl)
                        .build()
        com.stripe.model.billingportal.Session session = com.stripe.model.billingportal.Session.create(params)
        return [url: session.url]
    }

    @Override
    boolean cancelSubscription(Authentication authentication) {
        Stripe.apiKey = propertiesProvider.getProperty("apiKey")
        String customerId = getCustomerIdFromAuthentication(authentication)
        Subscription subscription = getSubscriptionFromCustomerId(customerId)
        subscription.cancel()
        return true
    }

    private static BillingEvent findByBillingId(Repository<BillingEvent> repository, String billingId) {
        if (!billingId) {
            return null
        }
        ComplexFilter complexFilter = new FilterBuilder().addFilter(new SimpleFilter("billingId", FilterConstants.OPERATOR_EQUAL, billingId)).build()
        List<BillingEvent> matches = repository.filter(complexFilter)
        return matches ? matches[0] : null
    }

    private String getCustomerIdFromAuthentication(Authentication authentication) {
        String tenantId = authentication?.attributes?.get("tenant")
        String userId = authentication?.attributes?.get("id")
        Repository<BillingEvent> repository = createBillingEventRepository(tenantId)
        ComplexFilter complexFilter = new FilterBuilder().addFilter(new SimpleFilter("userId", FilterConstants.OPERATOR_EQUAL, userId)).build()
        List<BillingEvent> billingEventList = repository.filter(complexFilter)
        if (billingEventList) {
            return billingEventList[0].billingCustomer
        }
        throw new RuntimeException("Unable to get stripe customer id from user id: ${userId}")
    }

    private static Subscription getSubscriptionFromCustomerId(String customerId) {
        if(!customerId) {
            throw new RuntimeException("Unable to get subscription, stripe customer id not found")
        }

        Subscription activeSubscription = findActiveSubscription(customerId)
        if(activeSubscription) {
            return activeSubscription
        }
        throw new RuntimeException("Unable to get subscription from stripe customer id: ${customerId}")
    }

    private static Subscription findActiveSubscription(String customerId) {
        SubscriptionListParams request = SubscriptionListParams.builder()
                .setCustomer(customerId)
                .setStatus(SubscriptionListParams.Status.ACTIVE)
                .setLimit(1L)
                .build()
        return Subscription.list(request).getData()[0]
    }

    private Repository<BillingEvent> createBillingEventRepository(String tenantId) {
        String token = getInternalToken(tenantId)
        SecureHttpClient internalHttpClient = new SecureHttpClientBase(singletonClient, new ObtainTokenFromParameter(token)) {}
        Repository<BillingEvent> repository = new FastDatastoreRepository<>(BillingEvent.class, internalHttpClient)
        return repository
    }

    private String getInternalToken(String tenantId) {
        SecureHttpClient secureHttpClient = new SecureHttpClientBase(singletonClient, createAuthServiceTokenStrategy()) {}
        String subject = propertiesProvider.getProperty("clientId")
        InternalTokenRequest tokenRequest = new InternalTokenRequest(subject: subject, tenantId: tenantId)
        String token = secureHttpClient.post("https://auth.trevorism.com/token/internal", gson.toJson(tokenRequest))
        if (!token) {
            throw new IllegalStateException("Unable to get an internal token for tenant ${tenantId}")
        }
        return token
    }

    private ObtainTokenFromAuthServiceFromParameter createAuthServiceTokenStrategy() {
        new ObtainTokenFromAuthServiceFromParameter(propertiesProvider.getProperty("clientId"), propertiesProvider.getProperty("clientSecret"))
    }
}

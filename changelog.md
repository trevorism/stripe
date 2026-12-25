## 1.8.1

Type-check the classes that call the Stripe SDK at compile time, so an SDK upgrade that removes or renames a method
fails the build instead of failing at runtime. No runtime change.

## 1.8.0

Upgrade stripe-java from 33.0.0 to 35.0.0, which pins Stripe API version `2026-12-16.endive`. Checkout sessions now
name card payments through `allowedPaymentMethodTypes`, because 34.0.0 removed `paymentMethodTypes`.

## 1.7.0

Use micronaut-utility-beans 3.0.3 (micronaut-security-utils 4.1.0): a request whose token arrives while a cold instance
is still loading the published key set waits for it instead of being rejected with 401. Start from a JDK AOT cache
trained at deploy time and compile with C1 only, so a cold instance is ready in about half the time without a burst of
compilation memory.

## 1.6.0

Fetch one app token per instance with micronaut-utility-beans 3.0.2 (secure-http-utils 3.4.0): concurrent callers share
it and it is refreshed a minute before it expires, instead of one token per concurrent request. Each instance accepts up
to 20 concurrent requests, up from App Engine's default of 10, so a normal page load stays on one instance instead of
starting new ones.

## 1.5.0

Upgrade to Micronaut platform 5.2.11 and Gradle 9.9.4, and run controllers on virtual threads
(`thread-selection: AUTO`), so a slow downstream call no longer holds up other requests on the instance. Libraries
aligned with the platform: micronaut-utility-beans 3.0.1.

## 1.4.0

Trust only auth's published key set for access tokens (micronaut-utility-beans 3.0.0): tokens signed with the former
shared HS512 key are refused, and the key set loads at startup and refreshes in the background, so requests never fetch
keys themselves.

## 1.3.0

Verify access tokens with the shared `TokenVerifier` (micronaut-utility-beans 2.3.0): RS256 tokens signed by a key in
auth's published key set are accepted alongside legacy HS512 tokens, which still need `signingKey`.

## 1.2.0

Streamline the subscription process for billing tenants.

## 1.1.0

Add capability to tie tenant creation to billing. Add a /me endpoint.

## 1.0.0

Fix bug with anonymous payments not being allowed.

## 0.9.0

Updgrade to latest stripe and versioning plugin

## 0.8.0

Upgrade to Micronaut 5.0.0, Java 25 runtime, Gradle 9.x wrapper, and latest platform dependencies.

## 0.7.1

Add more testing

## 0.7.0

Add a way to get the current subscription for a given user.

## 0.6.0

Fix subscription payment intent creation.

## 0.5.0

Enable addition of user id and tenant id to stripe events via stripe metadata.

## 0.4.0

Actually handle the stripe event by storing a billing event object.

## 0.3.0

Update dependencies. Move from test to production stripe keys.

## 0.2.1

Enable CORS for POST requests.

## 0.2.0

Add a payment and subscription endpoint. Add callbacks.

## 0.1.0

Initial implementation.

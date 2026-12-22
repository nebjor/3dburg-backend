package com.slicercore.payment;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Payment settings, bound from {@code payments.*}.
 *
 * @param provider      {@code mock} until the Stripe account is live, then {@code stripe}; must be
 *                      set explicitly, an empty or unknown value stops the application at startup
 * @param publicBaseUrl origin of the shop as the customer sees it; redirect targets are built on it
 */
@ConfigurationProperties(prefix = "payments")
public record PaymentProperties(String provider, String publicBaseUrl) {

    public static final String MOCK = "mock";
    public static final String STRIPE = "stripe";

    public PaymentProperties {
        if (!MOCK.equals(provider) && !STRIPE.equals(provider)) {
            throw new IllegalStateException("payments.provider (PAYMENT_PROVIDER) must be set to \""
                    + MOCK + "\" or \"" + STRIPE + "\", but is "
                    + (provider == null || provider.isBlank() ? "not set" : "\"" + provider + "\"") + ".");
        }
    }
}

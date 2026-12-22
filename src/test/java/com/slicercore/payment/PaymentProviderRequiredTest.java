package com.slicercore.payment;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.boot.test.context.ConfigDataApplicationContextInitializer;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * The payment provider has no default: with the mock provider anyone can mark an order paid,
 * so a deployment that forgot PAYMENT_PROVIDER must not start, and the mock beans must not
 * appear unless the provider is named.
 */
class PaymentProviderRequiredTest {

    @Configuration
    @EnableConfigurationProperties(PaymentProperties.class)
    @Import(MockPaymentGateway.class)
    static class Config {
    }

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withInitializer(new ConfigDataApplicationContextInitializer())
            .withUserConfiguration(Config.class);

    @ParameterizedTest
    @ValueSource(strings = {"", "  ", "paypal", "MOCK"})
    void theApplicationRefusesToStartWithoutAKnownProvider(String provider) {
        runner.withPropertyValues("payments.provider=" + provider).run(context -> {
            assertThat(context).hasFailed();
            assertThat(context.getStartupFailure()).rootCause()
                    .isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("PAYMENT_PROVIDER");
        });
    }

    @Test
    void theMockGatewayExistsOnlyWhenTheProviderIsNamedMock() {
        runner.withPropertyValues("payments.provider=mock")
                .run(context -> assertThat(context).hasSingleBean(MockPaymentGateway.class));
        runner.withPropertyValues("payments.provider=stripe")
                .run(context -> assertThat(context).doesNotHaveBean(MockPaymentGateway.class));
    }

    /** Read as text, so a PAYMENT_PROVIDER exported on the machine running the tests cannot hide a default. */
    @Test
    void theShippedConfigurationNamesNoProvider() throws IOException {
        List<PropertySource<?>> shipped = new YamlPropertySourceLoader()
                .load("application", new ClassPathResource("application.yml"));

        assertThat(shipped).hasSize(1);
        assertThat(shipped.getFirst().getProperty("payments.provider")).hasToString("${PAYMENT_PROVIDER:}");
    }
}

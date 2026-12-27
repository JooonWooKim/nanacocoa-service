package com.nanacocoa.server.order.config;

import java.util.Map;
import org.junit.jupiter.api.Test;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.core.env.SystemEnvironmentPropertySource;

import static org.assertj.core.api.Assertions.assertThat;

class CheckoutShippingPropertiesTest {
    @EnableConfigurationProperties(CheckoutShippingProperties.class)
    static class Config {}

    private final ApplicationContextRunner runner = new ApplicationContextRunner()
            .withUserConfiguration(Config.class).withPropertyValues("shipping.flat-fee-won=3000");

    @Test
    void missingOrEmptyEnvironmentKeepsFlatFee() {
        for (var context : new ApplicationContextRunner[]{runner, withThreshold("")}) {
            context.run(ctx -> {
                var rules = ctx.getBean(CheckoutShippingProperties.class);
                assertThat(rules.getFreeShippingThresholdWon()).isNull();
                assertThat(rules.shippingFeeFor(100_000)).isEqualTo(3000);
            });
        }
    }

    @Test
    void bindsContainerNameAndRejectsInvalidThresholdsAtStartup() {
        withThreshold("100000").run(ctx -> {
            var rules = ctx.getBean(CheckoutShippingProperties.class);
            assertThat(rules.shippingFeeFor(99_999)).isEqualTo(3000);
            assertThat(rules.shippingFeeFor(100_000)).isZero();
        });
        for (String invalid : new String[]{"0", "-1", "9007199254740992", "1.5"}) {
            withThreshold(invalid).run(ctx -> assertThat(ctx).hasFailed());
        }
    }

    private ApplicationContextRunner withThreshold(String value) {
        return runner.withInitializer(ctx -> ctx.getEnvironment().getPropertySources().addFirst(
                new SystemEnvironmentPropertySource("test-systemEnvironment",
                        Map.of("SHIPPING_FREESHIPPINGTHRESHOLDWON", value))));
    }
}

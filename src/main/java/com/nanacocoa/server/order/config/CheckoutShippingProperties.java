package com.nanacocoa.server.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "shipping")
public class CheckoutShippingProperties {
    private long flatFeeWon;

    public long getFlatFeeWon() {
        return flatFeeWon;
    }

    public void setFlatFeeWon(long flatFeeWon) {
        if (flatFeeWon < 0 || flatFeeWon > 9_007_199_254_740_991L) {
            throw new IllegalArgumentException("Shipping fee must be a non-negative amount in won representable in the browser");
        }
        this.flatFeeWon = flatFeeWon;
    }
}

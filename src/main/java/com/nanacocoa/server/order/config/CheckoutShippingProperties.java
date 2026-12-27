package com.nanacocoa.server.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "shipping")
public class CheckoutShippingProperties {
    private long flatFeeWon;
    private Long freeShippingThresholdWon;

    public Long getFreeShippingThresholdWon() {
        return freeShippingThresholdWon;
    }

    public void setFreeShippingThresholdWon(Long threshold) {
        if (threshold != null && (threshold < 1 || !isValidFlatFee(threshold))) {
            throw new IllegalArgumentException("Free shipping threshold must be a positive browser-safe amount in won");
        }
        freeShippingThresholdWon = threshold;
    }

    // 배송비 제외 상품 실결제액 기준. 할인·쿠폰 도입 시 차감 후 상품 합계를 전달한다.
    public long shippingFeeFor(long itemsTotalWon) {
        return freeShippingThresholdWon != null && itemsTotalWon >= freeShippingThresholdWon ? 0L : flatFeeWon;
    }

    public long getFlatFeeWon() {
        return flatFeeWon;
    }

    public void setFlatFeeWon(long flatFeeWon) {
        if (!isValidFlatFee(flatFeeWon)) {
            throw new IllegalArgumentException("Shipping fee must be a non-negative amount in won representable in the browser");
        }
        this.flatFeeWon = flatFeeWon;
    }

    public static boolean isValidFlatFee(long amount) {
        return amount >= 0 && amount <= 9_007_199_254_740_991L;
    }
}

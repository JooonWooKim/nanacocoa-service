package com.nanacocoa.server.order.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "commerce.checkout")
public class CheckoutIntakeProperties {
    private boolean acceptingNewOrders = true;

    public boolean isAcceptingNewOrders() {
        return acceptingNewOrders;
    }

    public void setAcceptingNewOrders(boolean acceptingNewOrders) {
        this.acceptingNewOrders = acceptingNewOrders;
    }
}

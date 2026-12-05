package com.nanacocoa.server.order.dto.reqeust;

import jakarta.validation.Valid;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ShippingCsvCheckRequest(
        @NotNull @Size(min = 1, max = 100) List<@NotNull @Valid Row> rows) {

    public record Row(@Min(2) int rowNumber, String orderId, String carrierCode, String trackingNumber) {}
}

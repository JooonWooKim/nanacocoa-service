package com.nanacocoa.server.products.dto.reqeust;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;

public record ActivateInventorySaleRequest(@NotNull @Min(0) Long expectedVersion) {}

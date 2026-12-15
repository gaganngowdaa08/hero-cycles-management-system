package com.herocycles.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.*;
import java.util.List;

public record QuotationRequest(
    @NotBlank @Size(max=150) String customerName,
    @NotNull Long productId,
    @NotEmpty List<@Valid Item> items,
    @Min(1) @Max(100) Integer cycleQuantity,
    @Size(max=60) String color,
    @Size(max=60) String couponCode
) {
    public record Item(@NotNull Long componentId, @Min(1) @Max(100) int quantity) {}
}

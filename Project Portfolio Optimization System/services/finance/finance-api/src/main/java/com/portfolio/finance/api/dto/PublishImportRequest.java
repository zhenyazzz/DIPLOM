package com.portfolio.finance.api.dto;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;

public record PublishImportRequest(
        @NotNull @Digits(integer = 6, fraction = 6) BigDecimal discountRate, @Size(max = 200) String label) {}

package com.code.DayTracker.dto;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.math.BigDecimal;
import java.time.Instant;

public record ChapterReleaseRequest(
        @NotNull @DecimalMin("0") @Digits(integer = 7, fraction = 3) BigDecimal chapter,
        @NotNull Instant releaseAt,
        @NotBlank @Size(max = 1000) String sourceUrl
) {}

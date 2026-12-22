package com.code.DayTracker.dto;

import jakarta.validation.constraints.NotNull;

public record AdultClassificationRequest(@NotNull Boolean adultContent) {}

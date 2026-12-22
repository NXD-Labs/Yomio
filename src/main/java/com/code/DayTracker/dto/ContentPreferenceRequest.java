package com.code.DayTracker.dto;

import jakarta.validation.constraints.NotNull;

public record ContentPreferenceRequest(@NotNull Boolean showAdultContent, Boolean adultConfirmed) {}

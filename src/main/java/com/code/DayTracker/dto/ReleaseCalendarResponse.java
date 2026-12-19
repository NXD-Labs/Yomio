package com.code.DayTracker.dto;

import java.util.List;

public record ReleaseCalendarResponse(List<ReleaseEventResponse> events, boolean animeAvailable) {}

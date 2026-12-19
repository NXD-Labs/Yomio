package com.code.DayTracker.dto;

import java.time.Instant;

public record ReleaseEventResponse(Long catalogMediaId, String unit, Instant releaseAt, String sourceUrl,
                                   String sourceName, boolean dateOnly) {
    public ReleaseEventResponse(Long catalogMediaId, String unit, Instant releaseAt, String sourceUrl) {
        this(catalogMediaId, unit, releaseAt, sourceUrl, null, false);
    }
}

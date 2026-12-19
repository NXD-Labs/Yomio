package com.code.DayTracker.integrations.publishers;

import java.time.Instant;

public record PublisherChapter(String unit, Instant releaseAt, String sourceUrl, String sourceName, boolean dateOnly) {}

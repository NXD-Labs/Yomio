package com.code.DayTracker.dto;

import com.code.DayTracker.models.MediaType;
import java.time.Instant;

public record ReleaseSnapshot(Long id, Integer anilistId, MediaType type, String title,
                              String status, Integer latestUnit, Instant nextReleaseAt,
                              Integer episodes, Integer chapters, Instant lastSyncedAt) {
}

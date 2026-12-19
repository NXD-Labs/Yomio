package com.code.DayTracker.services;

import java.util.List;

/** Only public catalog identifiers cross the worker/API boundary. */
public record ReleaseCatalogChanged(List<Long> mediaIds) {
    public ReleaseCatalogChanged {
        mediaIds = List.copyOf(mediaIds);
    }
}

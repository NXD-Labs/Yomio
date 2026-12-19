package com.code.DayTracker.services;

import com.code.DayTracker.dto.ReleaseSnapshot;
import com.code.DayTracker.repositories.CatalogMediaRepository;
import java.util.ArrayList;
import java.util.List;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class ReleaseSyncStore {
    private final CatalogMediaRepository catalog;

    public ReleaseSyncStore(CatalogMediaRepository catalog) {
        this.catalog = catalog;
    }

    @Transactional(readOnly = true)
    public List<ReleaseSnapshot> discover() {
        return catalog.releaseSnapshots();
    }

    @Transactional
    public List<Long> apply(List<Change> changes) {
        List<Long> committed = new ArrayList<>();
        for (Change change : changes) {
            ReleaseSnapshot old = change.previous();
            ReleaseSnapshot updated = change.current();
            if (catalog.updateRelease(old.id(), old.lastSyncedAt(), old.status(), old.latestUnit(),
                    old.nextReleaseAt(), old.episodes(), old.chapters(), updated.status(), updated.latestUnit(), updated.nextReleaseAt(),
                    updated.episodes(), updated.chapters()) == 1) {
                committed.add(old.id());
            }
        }
        return committed;
    }

    public record Change(ReleaseSnapshot previous, ReleaseSnapshot current) {}
}

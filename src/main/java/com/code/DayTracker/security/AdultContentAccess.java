package com.code.DayTracker.security;

import com.code.DayTracker.exceptions.ResourceNotFoundException;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.CatalogMedia;
import org.springframework.security.core.context.SecurityContextHolder;

public final class AdultContentAccess {
    private AdultContentAccess() {}

    public static boolean allowed() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && auth.isAuthenticated() && auth.getPrincipal() instanceof AppUser user
                && user.isShowAdultContent();
    }

    public static boolean visible(CatalogMedia media) {
        return media == null || !media.isAdultContent() || allowed();
    }

    public static CatalogMedia requireVisible(CatalogMedia media) {
        if (!visible(media)) throw new ResourceNotFoundException("Catalog title not found");
        return media;
    }
}

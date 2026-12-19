package com.code.DayTracker.controllers;

import com.code.DayTracker.services.CatalogLocalizationService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class CatalogLocalizationController {
    private final CatalogLocalizationService localization;

    public CatalogLocalizationController(CatalogLocalizationService localization) {
        this.localization = localization;
    }

    @GetMapping("/api/catalog-localization/{id}")
    public LocalizedDescription description(@PathVariable Long id) {
        return new LocalizedDescription(localization.description(id));
    }

    public record LocalizedDescription(String description) {}
}

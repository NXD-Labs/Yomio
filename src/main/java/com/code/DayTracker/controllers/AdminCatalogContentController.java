package com.code.DayTracker.controllers;

import com.code.DayTracker.dto.AdultClassificationRequest;
import com.code.DayTracker.services.CatalogService;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/admin/catalog")
public class AdminCatalogContentController {
    private final CatalogService catalog;

    public AdminCatalogContentController(CatalogService catalog) {
        this.catalog = catalog;
    }

    @PutMapping("/{id}/adult-content")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void classifyManualTitle(@PathVariable Long id, @Valid @RequestBody AdultClassificationRequest request) {
        catalog.classifyManualTitle(id, request.adultContent());
    }
}

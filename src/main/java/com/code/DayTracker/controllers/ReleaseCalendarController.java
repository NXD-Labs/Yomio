package com.code.DayTracker.controllers;

import com.code.DayTracker.dto.ChapterReleaseRequest;
import com.code.DayTracker.dto.ReleaseCalendarResponse;
import com.code.DayTracker.dto.ReleaseEventResponse;
import java.util.List;
import com.code.DayTracker.services.ReleaseCalendarService;
import jakarta.validation.Valid;
import java.math.BigDecimal;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class ReleaseCalendarController {
    private final ReleaseCalendarService calendar;

    public ReleaseCalendarController(ReleaseCalendarService calendar) { this.calendar = calendar; }

    @GetMapping("/api/tracks/releases")
    public ReleaseCalendarResponse releases(@RequestParam long start, @RequestParam long end,
                                                Authentication authentication) {
        return calendar.releases(authentication.getName(), start, end);
    }

    @GetMapping("/api/admin/catalog/{mediaId}/chapter-releases")
    public List<ReleaseEventResponse> confirmedChapters(@PathVariable Long mediaId) {
        return calendar.confirmedChapters(mediaId);
    }

    @PutMapping("/api/admin/catalog/{mediaId}/chapter-releases")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void confirmChapter(@PathVariable Long mediaId, @Valid @RequestBody ChapterReleaseRequest request) {
        calendar.confirmChapter(mediaId, request);
    }

    @DeleteMapping("/api/admin/catalog/{mediaId}/chapter-releases")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void cancelChapter(@PathVariable Long mediaId, @RequestParam BigDecimal chapter) {
        calendar.cancelChapter(mediaId, chapter);
    }
}

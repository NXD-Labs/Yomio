package com.code.DayTracker.controllers;

import com.code.DayTracker.security.JwtService;
import com.code.DayTracker.services.ReleaseEventStream;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

@RestController
public class ReleaseStreamController {
    private final ReleaseEventStream streams;
    private final JwtService jwtService;

    public ReleaseStreamController(ReleaseEventStream streams, JwtService jwtService) {
        this.streams = streams;
        this.jwtService = jwtService;
    }

    @GetMapping(value = "/api/releases/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    public SseEmitter events(Authentication authentication,
                             @RequestHeader(HttpHeaders.AUTHORIZATION) String authorization,
                             HttpServletResponse response) {
        boolean administrator = authentication.getAuthorities().stream()
                .anyMatch(authority -> "ROLE_ADMIN".equals(authority.getAuthority()));
        SseEmitter emitter = streams.subscribe(authentication.getName(), jwtService.expiration(authorization.substring(7)), administrator);
        response.setHeader(HttpHeaders.CACHE_CONTROL, "no-store, no-transform");
        response.setHeader("X-Accel-Buffering", "no");
        return emitter;
    }
}

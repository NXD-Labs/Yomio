package com.code.DayTracker.controllers;

import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.code.DayTracker.config.SecurityConfig;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.Role;
import com.code.DayTracker.security.JwtService;
import com.code.DayTracker.services.RecommendationService;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.util.ReflectionTestUtils;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(RecommendationController.class)
@Import(SecurityConfig.class)
class RecommendationSecurityTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private RecommendationService service;
    @MockitoBean private JwtService jwt;
    @MockitoBean private UserDetailsService users;

    @Test
    void anonymousRequestsCannotReadRecommendations() throws Exception {
        mvc.perform(get("/api/recommendations")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void asyncResponseUsesAuthenticatedOwnerIgnoringClientTenant() throws Exception {
        var result = new CompletableFuture<List<com.code.DayTracker.dto.RecommendationResponse>>();
        when(service.recommend(17L, null, null, null, null, false)).thenReturn(result);
        var request = mvc.perform(get("/api/recommendations?userId=22").with(user(owner())))
                .andExpect(request().asyncStarted()).andReturn();
        result.complete(List.of());
        mvc.perform(asyncDispatch(request)).andExpect(status().isOk()).andExpect(content().json("[]"));
        verify(service).recommend(17L, null, null, null, null, false);
    }

    @Test
    void pendingCalculationReturnsAcceptedAndRetryAfter() throws Exception {
        when(service.recommend(17L, null, null, null, null, false))
                .thenReturn(CompletableFuture.failedFuture(new RecommendationService.PendingException()));
        var request = mvc.perform(get("/api/recommendations").with(user(owner())))
                .andExpect(request().asyncStarted()).andReturn();
        mvc.perform(asyncDispatch(request)).andExpect(status().isAccepted())
                .andExpect(header().string("Retry-After", "4")).andExpect(content().json("[]"));
    }

    @Test
    void dismissUsesAuthenticatedOwner() throws Exception {
        mvc.perform(post("/api/recommendations/99/dismiss?userId=22").with(user(owner())))
                .andExpect(status().isNoContent());
        verify(service).dismiss(17L, 99L);
    }

    @Test
    void invalidLengthIsRejectedBeforeCalculation() throws Exception {
        mvc.perform(get("/api/recommendations?maxLength=0").with(user(owner())))
                .andExpect(status().isBadRequest());
        verifyNoInteractions(service);
    }

    private AppUser owner() {
        var owner = new AppUser("reader", "reader@example.invalid", "unused", Role.USER);
        ReflectionTestUtils.setField(owner, "id", 17L);
        return owner;
    }
}

package com.code.DayTracker.controllers;

import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.*;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.code.DayTracker.config.SecurityConfig;
import com.code.DayTracker.security.JwtService;
import com.code.DayTracker.services.CatalogSubmissionService;
import com.code.DayTracker.models.CatalogSubmission.ReviewStatus;
import com.code.DayTracker.models.MediaType;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(CatalogSubmissionController.class)
@Import(SecurityConfig.class)
class CatalogSubmissionSecurityTests {
    @Autowired private MockMvc mvc;
    @MockitoBean private CatalogSubmissionService service;
    @MockitoBean private JwtService jwt;
    @MockitoBean private UserDetailsService users;

    private static final String VALID = """
            {"title":"A new work","type":"ANIME","description":"Synopsis","status":"FINISHED",
             "username":"another-user","reviewStatus":"APPROVED"}
            """;

    @Test
    void anonymousUsersCannotSubmitOrReadHistory() throws Exception {
        mvc.perform(post("/api/catalog-submissions").contentType("application/json").content(VALID))
                .andExpect(status().isUnauthorized());
        mvc.perform(get("/api/catalog-submissions")).andExpect(status().isUnauthorized());
        verifyNoInteractions(service);
    }

    @Test
    void regularUsersCanSubmitButCannotImpersonateOrModerate() throws Exception {
        mvc.perform(post("/api/catalog-submissions").with(user("reader").roles("USER"))
                        .contentType("application/json").content(VALID))
                .andExpect(status().isCreated());
        verify(service).submit(eq("reader"), argThat(request -> request.title().equals("A new work")));
        mvc.perform(get("/api/catalog-submissions").with(user("reader").roles("USER")))
                .andExpect(status().isOk());
        verify(service).mine("reader", 0, 10, null, null, null);
        mvc.perform(get("/api/admin/catalog-submissions").with(user("reader").roles("USER")))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/catalog-submissions/count").with(user("reader").roles("USER")))
                .andExpect(status().isForbidden());
        mvc.perform(patch("/api/admin/catalog-submissions/1/review").with(user("reader").roles("USER"))
                        .contentType("application/json").content("{\"decision\":\"APPROVED\"}"))
                .andExpect(status().isForbidden());
        mvc.perform(put("/api/admin/catalog-submissions/1?version=0").with(user("reader").roles("USER"))
                        .contentType("application/json").content(VALID))
                .andExpect(status().isForbidden());
        verify(service, never()).review(anyLong(), any(), any(), any());
        verify(service, never()).edit(anyLong(), anyLong(), any());
    }

    @Test
    void administratorsHaveAccessAndInvalidProposalsAreRejected() throws Exception {
        mvc.perform(patch("/api/admin/catalog-submissions/1/review").with(user("admin").roles("ADMIN"))
                        .contentType("application/json").content("{\"decision\":\"APPROVED\"}"))
                .andExpect(status().isOk());
        verify(service).review(1L, ReviewStatus.APPROVED, null, null);
        mvc.perform(get("/api/admin/catalog-submissions/count").with(user("admin").roles("ADMIN")))
                .andExpect(status().isOk());
        mvc.perform(post("/api/catalog-submissions").with(user("reader").roles("USER"))
                        .contentType("application/json").content("{\"title\":\"\"}"))
                .andExpect(status().isBadRequest());
        verify(service, never()).submit(anyString(), any());
    }

    @Test
    void administratorCanEditAndSendRejectionReason() throws Exception {
        mvc.perform(put("/api/admin/catalog-submissions/1?version=3").with(user("admin").roles("ADMIN"))
                        .contentType("application/json").content(VALID))
                .andExpect(status().isOk());
        verify(service).edit(eq(1L), eq(3L), argThat(request -> request.title().equals("A new work")));
        mvc.perform(patch("/api/admin/catalog-submissions/1/review").with(user("admin").roles("ADMIN"))
                        .contentType("application/json").content("{\"decision\":\"REJECTED\",\"rejectionReason\":\"Duplicate\",\"version\":4}"))
                .andExpect(status().isOk());
        verify(service).review(1L, ReviewStatus.REJECTED, "Duplicate", 4L);
        mvc.perform(patch("/api/admin/catalog-submissions/1/review").with(user("admin").roles("ADMIN"))
                        .contentType("application/json").content("{\"decision\":\"REJECTED\",\"rejectionReason\":\"" + "a".repeat(1001) + "\"}"))
                .andExpect(status().isBadRequest());
        verifyNoMoreInteractions(service);
    }

    @Test
    void filterParametersDoNotOverrideAuthenticatedOwner() throws Exception {
        mvc.perform(get("/api/catalog-submissions").with(user("reader").roles("USER"))
                        .param("query", "test").param("type", "MANGA").param("status", "REJECTED")
                        .param("page", "1").param("size", "5").param("username", "other"))
                .andExpect(status().isOk());
        verify(service).mine("reader", 1, 5, "test", MediaType.MANGA, ReviewStatus.REJECTED);
        mvc.perform(get("/api/admin/catalog-submissions").with(user("reader").roles("USER"))
                        .param("query", "test").param("type", "MANGA"))
                .andExpect(status().isForbidden());
        mvc.perform(get("/api/admin/catalog-submissions").with(user("admin").roles("ADMIN"))
                        .param("query", "test").param("type", "MANGA"))
                .andExpect(status().isOk());
        verify(service).pending(0, 10, "test", MediaType.MANGA);
    }
}

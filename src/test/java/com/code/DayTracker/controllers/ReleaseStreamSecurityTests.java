package com.code.DayTracker.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.code.DayTracker.config.SecurityConfig;
import com.code.DayTracker.security.JwtService;
import com.code.DayTracker.services.ReleaseCatalogChanged;
import com.code.DayTracker.services.CatalogSubmissionsChanged;
import com.code.DayTracker.services.ReleaseEventStream;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(ReleaseStreamController.class)
@Import({SecurityConfig.class, ReleaseEventStream.class})
class ReleaseStreamSecurityTests {
    @Autowired private MockMvc mvc;
    @Autowired private ReleaseEventStream stream;
    @MockitoBean private JwtService jwt;
    @MockitoBean private UserDetailsService users;

    @Test
    void anonymousClientsCannotSubscribe() throws Exception {
        mvc.perform(get("/api/releases/events").accept("text/event-stream"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void authenticatedStreamSendsPublicIdsAndDisablesBuffering() throws Exception {
        var reader = org.springframework.security.core.userdetails.User.withUsername("reader")
                .password("unused").roles("USER").build();
        when(jwt.extractUsername("test-token")).thenReturn("reader");
        when(users.loadUserByUsername("reader")).thenReturn(reader);
        when(jwt.isTokenValid("test-token", reader)).thenReturn(true);
        when(jwt.expiration("test-token")).thenReturn(Instant.now().plusSeconds(120));
        var result = mvc.perform(get("/api/releases/events")
                        .header("Authorization", "Bearer test-token").accept("text/event-stream"))
                .andExpect(status().isOk()).andExpect(request().asyncStarted())
                .andExpect(header().string("X-Accel-Buffering", "no")).andReturn();
        stream.releaseChanged(new ReleaseCatalogChanged(List.of(17L)));
        stream.dispatch();
        assertThat(result.getResponse().getContentAsString())
                .contains("event:ready", "event:release-updated", "data:[17]").doesNotContain("reader");
    }

    @Test
    void moderationInvalidationIsSentOnlyToAdministratorStreams() throws Exception {
        var reader = org.springframework.security.core.userdetails.User.withUsername("reader-two")
                .password("unused").roles("USER").build();
        var admin = org.springframework.security.core.userdetails.User.withUsername("admin")
                .password("unused").roles("ADMIN").build();
        for (var account : List.of(reader, admin)) {
            String token = account.getUsername() + "-token";
            when(jwt.extractUsername(token)).thenReturn(account.getUsername());
            when(users.loadUserByUsername(account.getUsername())).thenReturn(account);
            when(jwt.isTokenValid(token, account)).thenReturn(true);
            when(jwt.expiration(token)).thenReturn(Instant.now().plusSeconds(120));
        }
        var readerStream = mvc.perform(get("/api/releases/events")
                .header("Authorization", "Bearer reader-two-token").accept("text/event-stream"))
                .andExpect(status().isOk()).andReturn();
        var adminStream = mvc.perform(get("/api/releases/events")
                .header("Authorization", "Bearer admin-token").accept("text/event-stream"))
                .andExpect(status().isOk()).andReturn();
        stream.submissionsChanged(new CatalogSubmissionsChanged());
        stream.dispatch();
        assertThat(readerStream.getResponse().getContentAsString()).doesNotContain("catalog-submissions-updated");
        assertThat(adminStream.getResponse().getContentAsString()).contains("event:catalog-submissions-updated", "data:changed");
    }
}

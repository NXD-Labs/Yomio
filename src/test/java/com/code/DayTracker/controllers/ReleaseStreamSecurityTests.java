package com.code.DayTracker.controllers;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.*;

import com.code.DayTracker.config.SecurityConfig;
import com.code.DayTracker.security.JwtService;
import com.code.DayTracker.services.ReleaseCatalogChanged;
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
}

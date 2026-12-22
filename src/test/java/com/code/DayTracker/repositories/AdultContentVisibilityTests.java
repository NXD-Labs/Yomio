package com.code.DayTracker.repositories;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.code.DayTracker.dto.ContentPreferenceRequest;
import com.code.DayTracker.dto.WishlistItemRequest;
import com.code.DayTracker.exceptions.ResourceNotFoundException;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.CatalogMedia;
import com.code.DayTracker.models.MediaType;
import com.code.DayTracker.models.Role;
import com.code.DayTracker.services.AccountService;
import com.code.DayTracker.services.CatalogService;
import com.code.DayTracker.services.TrackedItemService;
import com.code.DayTracker.security.JwtService;
import java.util.UUID;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdultContentVisibilityTests {
    @Autowired CatalogMediaRepository media;
    @Autowired CatalogService catalog;
    @Autowired UserRepository users;
    @Autowired AccountService accounts;
    @Autowired TrackedItemService tracks;
    @Autowired MockMvc mockMvc;
    @Autowired JwtService jwtService;

    @AfterEach
    void clearAuthentication() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void defaultAndUnclassifiedTitlesAreExcludedBeforePaginationAndDirectAccess() {
        String prefix = "Age test " + UUID.randomUUID();
        CatalogMedia general = title(prefix + " general", false);
        CatalogMedia restricted = title(prefix + " adult", true);
        CatalogMedia unknown = title(prefix + " unclassified", null);
        var page = catalog.searchPage(prefix, MediaType.MANGA, 0, 1);
        assertThat(page.totalItems()).isEqualTo(1);
        assertThat(page.items()).singleElement().extracting(item -> item.id()).isEqualTo(general.getId());
        assertThatThrownBy(() -> catalog.findById(restricted.getId())).isInstanceOf(ResourceNotFoundException.class);
        assertThatThrownBy(() -> catalog.findById(unknown.getId())).isInstanceOf(ResourceNotFoundException.class);

        AppUser reader = user();
        authenticate(reader);
        assertThat(reader.isShowAdultContent()).isFalse();
        assertThatThrownBy(() -> accounts.updateContentPreference(reader.getUsername(), new ContentPreferenceRequest(true, false)))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> tracks.addToWishlist(new WishlistItemRequest(restricted.getId(), false), reader.getUsername()))
                .isInstanceOf(ResourceNotFoundException.class);

        assertThat(accounts.updateContentPreference(reader.getUsername(), new ContentPreferenceRequest(true, true)).user().showAdultContent()).isTrue();
        assertThat(catalog.searchPage(prefix, MediaType.MANGA, 0, 10).totalItems()).isEqualTo(3);
        var pending = tracks.addToWishlist(new WishlistItemRequest(restricted.getId(), false), reader.getUsername());
        assertThat(tracks.findWishlist(reader.getUsername())).hasSize(1);

        AppUser other = user();
        authenticate(other);
        assertThat(catalog.searchPage(prefix, MediaType.MANGA, 0, 10).totalItems()).isEqualTo(1);
        assertThat(tracks.findWishlist(other.getUsername())).isEmpty();

        authenticate(reader);
        assertThat(accounts.updateContentPreference(reader.getUsername(), new ContentPreferenceRequest(false, null)).user().showAdultContent()).isFalse();
        assertThat(tracks.findWishlist(reader.getUsername())).isEmpty();
        assertThatThrownBy(() -> tracks.findById(pending.id(), reader.getUsername())).isInstanceOf(ResourceNotFoundException.class);
        accounts.updateContentPreference(reader.getUsername(), new ContentPreferenceRequest(true, true));
        assertThat(tracks.findWishlist(reader.getUsername())).singleElement().extracting(item -> item.id()).isEqualTo(pending.id());
    }

    @Test
    void originalBearerTokenCannotBypassTheCurrentAccountPreference() throws Exception {
        CatalogMedia restricted = title("Restrict " + UUID.randomUUID(), true);
        AppUser reader = user();
        String bearer = "Bearer " + jwtService.generateToken(reader);
        String detail = "/api/catalog/" + restricted.getId();

        mockMvc.perform(get(detail)).andExpect(status().isNotFound());
        mockMvc.perform(get(detail).header("Authorization", bearer)).andExpect(status().isNotFound());
        mockMvc.perform(put("/api/account/content-preferences").header("Authorization", bearer)
                        .contentType("application/json").content("{\"showAdultContent\":true}"))
                .andExpect(status().isBadRequest());
        mockMvc.perform(put("/api/account/content-preferences").header("Authorization", bearer)
                        .contentType("application/json").content("{\"showAdultContent\":true,\"adultConfirmed\":true}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.showAdultContent").value(true));
        mockMvc.perform(get(detail).header("Authorization", bearer))
                .andExpect(status().isOk()).andExpect(jsonPath("$.adultContent").value(true));
        mockMvc.perform(put("/api/account/content-preferences").header("Authorization", bearer)
                        .contentType("application/json").content("{\"showAdultContent\":false}"))
                .andExpect(status().isOk()).andExpect(jsonPath("$.user.showAdultContent").value(false));
        mockMvc.perform(get(detail).header("Authorization", bearer)).andExpect(status().isNotFound());
    }

    private AppUser user() {
        String name = "age-" + UUID.randomUUID();
        return users.saveAndFlush(new AppUser(name, name + "@example.test", "unused", Role.USER));
    }

    private void authenticate(AppUser user) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities()));
    }

    private CatalogMedia title(String name, Boolean adult) {
        CatalogMedia item = new CatalogMedia(null, MediaType.MANGA);
        item.updateDetails(name, null, null, null, null, "Synopsis", null, null, "FINISHED",
                null, 10, null, null, 0, null, null, null, null, null, "COMMUNITY", null);
        item.classifyAdultContent(adult);
        return media.saveAndFlush(item);
    }
}

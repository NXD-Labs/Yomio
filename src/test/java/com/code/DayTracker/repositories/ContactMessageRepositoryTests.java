package com.code.DayTracker.repositories;

import static org.assertj.core.api.Assertions.assertThat;

import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.models.ContactCategory;
import com.code.DayTracker.models.ContactMessage;
import com.code.DayTracker.models.Role;
import com.code.DayTracker.services.ContactMessageService;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.annotation.Transactional;

@SpringBootTest
@Transactional
class ContactMessageRepositoryTests {
    @Autowired ContactMessageRepository messages;
    @Autowired UserRepository users;
    @Autowired ContactMessageService service;

    @Test
    void searchesMessageTextCategoryResolutionAndSender() {
        String suffix = UUID.randomUUID().toString();
        var user = users.save(new AppUser("reader-" + suffix, suffix + "@example.test", "unused", Role.USER));
        var pending = messages.save(new ContactMessage(user, ContactCategory.COMPLAINT, "Issue", "Details " + suffix));
        var resolved = messages.save(new ContactMessage(user, ContactCategory.COMPLAINT, "Resolved " + suffix, "Other"));
        resolved.resolve();
        messages.save(new ContactMessage(user, ContactCategory.IMPROVEMENT, "Idea " + suffix, "Other"));

        assertThat(service.list(suffix.toUpperCase(java.util.Locale.ROOT), ContactCategory.COMPLAINT, false))
                .singleElement().extracting(item -> item.id()).isEqualTo(pending.getId());
        assertThat(service.list(user.getUsername(), ContactCategory.COMPLAINT, true))
                .singleElement().extracting(item -> item.id()).isEqualTo(resolved.getId());
        assertThat(service.list(suffix, ContactCategory.COMPLAINT, null))
                .extracting(item -> item.id()).containsExactly(pending.getId(), resolved.getId());
        assertThat(service.list("_%" + suffix, null, null)).isEmpty();
    }
}

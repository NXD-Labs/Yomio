package com.code.DayTracker.services;

import com.code.DayTracker.dto.AuthResponse;
import com.code.DayTracker.dto.ContentPreferenceRequest;
import com.code.DayTracker.dto.ProfileUpdateRequest;
import com.code.DayTracker.dto.UserResponse;
import com.code.DayTracker.models.AppUser;
import com.code.DayTracker.repositories.UserRepository;
import com.code.DayTracker.security.JwtService;
import java.util.Locale;
import org.springframework.stereotype.Service;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountService {

    private final UserRepository userRepository;
    private final JwtService jwtService;
    private final ApplicationEventPublisher events;

    public AccountService(UserRepository userRepository, JwtService jwtService, ApplicationEventPublisher events) {
        this.userRepository = userRepository;
        this.jwtService = jwtService;
        this.events = events;
    }

    @Transactional
    public AuthResponse updateProfile(String currentUsername, ProfileUpdateRequest request) {
        AppUser user = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));

        String username = request.username().trim();
        String email = request.email().trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByUsernameAndIdNot(username, user.getId())) {
            throw new IllegalArgumentException("Username already exists");
        }
        if (userRepository.existsByEmailAndIdNot(email, user.getId())) {
            throw new IllegalArgumentException("Email already exists");
        }

        user.updateProfile(username, email);
        AppUser saved = userRepository.save(user);
        return new AuthResponse(jwtService.generateToken(saved), UserResponse.from(saved));
    }

    @Transactional
    public AuthResponse updateContentPreference(String currentUsername, ContentPreferenceRequest request) {
        AppUser user = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        boolean enabled = Boolean.TRUE.equals(request.showAdultContent());
        if (enabled && !Boolean.TRUE.equals(request.adultConfirmed())) {
            throw new IllegalArgumentException("Confirm that you are at least 18 years old");
        }
        if (user.isShowAdultContent() != enabled) {
            user.setShowAdultContent(enabled);
            userRepository.save(user);
            events.publishEvent(new RecommendationProfileChanged(user.getId()));
        }
        return new AuthResponse(jwtService.generateToken(user), UserResponse.from(user));
    }

    @Transactional
    public void deleteAccount(String currentUsername) {
        AppUser user = userRepository.findByUsername(currentUsername)
                .orElseThrow(() -> new IllegalArgumentException("User not found"));
        userRepository.delete(user);
        userRepository.flush();
        events.publishEvent(new RecommendationProfileChanged(user.getId()));
        events.publishEvent(new CatalogSubmissionsChanged());
    }
}

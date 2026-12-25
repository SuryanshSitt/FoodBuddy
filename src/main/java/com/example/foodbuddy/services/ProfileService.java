package com.example.foodbuddy.services;

import com.example.foodbuddy.dto.AuthDtos;
import com.example.foodbuddy.dto.HouseholdDtos;
import com.example.foodbuddy.models.Household;
import com.example.foodbuddy.models.HouseholdMember;
import com.example.foodbuddy.models.Profile;
import com.example.foodbuddy.repositories.HouseholdMemberRepository;
import com.example.foodbuddy.repositories.ProfileRepository;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.userdetails.User;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.util.Locale;

@Service
public class ProfileService implements UserDetailsService {
    private final ProfileRepository profiles;
    private final HouseholdMemberRepository members;
    private final PasswordEncoder passwordEncoder;

    public ProfileService(ProfileRepository profiles, HouseholdMemberRepository members,
                          PasswordEncoder passwordEncoder) {
        this.profiles = profiles;
        this.members = members;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public AuthDtos.Account register(AuthDtos.Registration request) {
        String email = normalizeEmail(request.email());
        if (profiles.findByEmail(email).isPresent()) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with that email already exists.");
        }
        try {
            Profile profile = profiles.saveAndFlush(new Profile(email, passwordEncoder.encode(request.password())));
            return new AuthDtos.Account(profile.getId(), profile.getEmail(), null);
        } catch (DataIntegrityViolationException exception) {
            throw new ResponseStatusException(HttpStatus.CONFLICT, "An account with that email already exists.");
        }
    }

    @Override
    @Transactional(readOnly = true)
    public UserDetails loadUserByUsername(String email) {
        Profile profile = profiles.findByEmail(normalizeEmail(email))
                .orElseThrow(() -> new UsernameNotFoundException("Invalid email or password"));
        return User.withUsername(profile.getEmail())
                .password(profile.getPasswordHash())
                .roles("USER")
                .build();
    }

    @Transactional(readOnly = true)
    public AuthDtos.Account me(String email) {
        Profile profile = profiles.findByEmail(email)
                .orElseThrow(() -> new ResponseStatusException(HttpStatus.UNAUTHORIZED, "Sign in again."));
        HouseholdDtos.Summary household = members.findByProfile_Id(profile.getId())
                .map(this::summary).orElse(null);
        return new AuthDtos.Account(profile.getId(), profile.getEmail(), household);
    }

    private HouseholdDtos.Summary summary(HouseholdMember member) {
        Household household = member.getHousehold();
        return new HouseholdDtos.Summary(household.getId(), household.getName(), household.getTimezone(), member.getRole());
    }

    private String normalizeEmail(String email) {
        return email.strip().toLowerCase(Locale.ROOT);
    }
}

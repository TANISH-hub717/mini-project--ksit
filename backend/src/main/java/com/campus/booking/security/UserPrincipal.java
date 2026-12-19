package com.campus.booking.security;

import com.campus.booking.entity.User;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.Collection;
import java.util.Collections;

public class UserPrincipal implements UserDetails {

    private final User user;

    public UserPrincipal(User user) {
        this.user = user;
    }

    public User getUser() {
        return user;
    }

    public Long getId() {
        return user.getId();
    }

    public String getRole() {
        return user.getRole();
    }

    public String getFullName() {
        return user.getFullName();
    }

    public String getStaffId() {
        return user.getStaffId();
    }

    public boolean isOnboarding() {
        if (!"ROLE_FACULTY".equalsIgnoreCase(user.getRole())) {
            return false;
        }
        if (Boolean.TRUE.equals(user.getProfileCompleted())) {
            return false;
        }
        if ("REJECTED".equalsIgnoreCase(user.getApprovalStatus())) {
            return false;
        }
        String email = user.getEmail();
        return email == null || !email.endsWith("@campus.deleted");
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        if (isOnboarding()) {
            return Collections.singletonList(new SimpleGrantedAuthority("ROLE_ONBOARDING"));
        }
        return Collections.singletonList(new SimpleGrantedAuthority(user.getRole()));
    }

    @Override
    public String getPassword() {
        return user.getPasswordHash();
    }

    @Override
    public String getUsername() {
        return user.getEmail();
    }

    @Override
    public boolean isAccountNonExpired() {
        return true;
    }

    @Override
    public boolean isAccountNonLocked() {
        return true;
    }

    @Override
    public boolean isCredentialsNonExpired() {
        return true;
    }

    @Override
    public boolean isEnabled() {
        if (isOnboarding()) {
            return true;
        }
        if ("ROLE_FACULTY".equalsIgnoreCase(user.getRole())
                && !"APPROVED".equalsIgnoreCase(user.getApprovalStatus())) {
            return false;
        }
        return Boolean.TRUE.equals(user.getIsActive());
    }
}

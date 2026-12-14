package com.bigdata.training.security;

import com.bigdata.training.common.Constants;
import lombok.Getter;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.userdetails.UserDetails;

import java.util.ArrayList;
import java.util.Collection;
import java.util.Collections;
import java.util.List;

@Getter
public class LoginUser implements UserDetails {

    private static final long serialVersionUID = 1L;

    private final Long userId;
    private final String username;
    private final String password;
    private final String realName;
    private final Integer status;
    private final List<String> roles;

    public LoginUser(Long userId, String username, String password, String realName,
                     Integer status, List<String> roles) {
        this.userId = userId;
        this.username = username;
        this.password = password;
        this.realName = realName;
        this.status = status;
        this.roles = roles == null ? Collections.<String>emptyList() : roles;
    }

    public boolean hasRole(String roleCode) {
        return roles.contains(roleCode);
    }

    public String primaryRole() {
        if (hasRole(Constants.ROLE_ADMIN)) {
            return Constants.ROLE_ADMIN;
        }
        if (hasRole(Constants.ROLE_TEACHER)) {
            return Constants.ROLE_TEACHER;
        }
        if (hasRole(Constants.ROLE_STUDENT)) {
            return Constants.ROLE_STUDENT;
        }
        return "UNKNOWN";
    }

    @Override
    public Collection<? extends GrantedAuthority> getAuthorities() {
        List<GrantedAuthority> authorities = new ArrayList<GrantedAuthority>();
        for (String role : roles) {
            authorities.add(new SimpleGrantedAuthority("ROLE_" + role));
        }
        return authorities;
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
        return status != null && status == Constants.USER_ENABLED;
    }
}

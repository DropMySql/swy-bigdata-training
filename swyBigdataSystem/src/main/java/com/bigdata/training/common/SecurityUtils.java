package com.bigdata.training.common;

import com.bigdata.training.security.LoginUser;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * 当前登录用户工具类。
 */
public final class SecurityUtils {

    private SecurityUtils() {
    }

    public static LoginUser currentUser() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser)) {
            throw BusinessException.forbidden("登录状态已失效，请重新登录");
        }
        return (LoginUser) authentication.getPrincipal();
    }

    public static LoginUser currentUserOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof LoginUser)) {
            return null;
        }
        return (LoginUser) authentication.getPrincipal();
    }

    public static Long userId() {
        return currentUser().getUserId();
    }

    public static String username() {
        LoginUser user = currentUserOrNull();
        return user == null ? "anonymous" : user.getUsername();
    }

    public static boolean isAdmin() {
        LoginUser user = currentUserOrNull();
        return user != null && user.hasRole(Constants.ROLE_ADMIN);
    }

    public static boolean isTeacher() {
        LoginUser user = currentUserOrNull();
        return user != null && user.hasRole(Constants.ROLE_TEACHER);
    }

    public static boolean isStudent() {
        LoginUser user = currentUserOrNull();
        return user != null && user.hasRole(Constants.ROLE_STUDENT);
    }
}

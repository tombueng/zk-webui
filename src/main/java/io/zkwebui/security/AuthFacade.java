package io.zkwebui.security;

import jakarta.servlet.http.HttpServletRequest;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.stereotype.Component;

/** Convenience accessors for the currently authenticated principal. */
@Component
public class AuthFacade {

    public Authentication authentication() {
        return SecurityContextHolder.getContext().getAuthentication();
    }

    public boolean isAdmin() {
        return isAdmin(authentication());
    }

    public boolean isAdmin(Authentication auth) {
        if (auth == null) {
            return false;
        }
        for (GrantedAuthority a : auth.getAuthorities()) {
            if (Roles.ROLE_ADMIN.equals(a.getAuthority())) {
                return true;
            }
        }
        return false;
    }

    /** Human-friendly login name for display and audit records. */
    public String username() {
        return username(authentication());
    }

    public String username(Authentication auth) {
        if (auth == null) {
            return "anonymous";
        }
        if (auth.getPrincipal() instanceof OidcUser oidc) {
            String name = firstNonBlank(
                    oidc.getPreferredUsername(),
                    oidc.getEmail(),
                    oidc.getFullName(),
                    oidc.getSubject());
            if (name != null) {
                return name;
            }
        }
        return auth.getName();
    }

    public String role() {
        return isAdmin() ? Roles.ADMIN : Roles.USER;
    }

    public String clientIp(HttpServletRequest request) {
        String xff = request.getHeader("X-Forwarded-For");
        if (xff != null && !xff.isBlank()) {
            return xff.split(",")[0].trim();
        }
        return request.getRemoteAddr();
    }

    private static String firstNonBlank(String... values) {
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                return v;
            }
        }
        return null;
    }
}

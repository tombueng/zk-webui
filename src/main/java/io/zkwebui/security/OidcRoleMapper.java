package io.zkwebui.security;

import io.zkwebui.config.AppProperties;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.authority.mapping.GrantedAuthoritiesMapper;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserService;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.oauth2.core.oidc.user.OidcUserAuthority;
import org.springframework.stereotype.Component;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Maps the OIDC {@code roles} claim (as issued by Entra ID app roles, or any configured claim)
 * onto the application's {@code ROLE_ADMIN} / {@code ROLE_USER} authorities.
 */
@Component
public class OidcRoleMapper {

    private final AppProperties props;

    public OidcRoleMapper(AppProperties props) {
        this.props = props;
    }

    /** Maps already-resolved OIDC authorities (covers id-token + userinfo claims). */
    public GrantedAuthoritiesMapper authoritiesMapper() {
        return authorities -> {
            Set<GrantedAuthority> mapped = new LinkedHashSet<>();
            for (GrantedAuthority authority : authorities) {
                if (authority instanceof OidcUserAuthority oidc) {
                    Set<String> roles = new LinkedHashSet<>();
                    roles.addAll(extractRoles(oidc.getIdToken().getClaims()));
                    if (oidc.getUserInfo() != null) {
                        roles.addAll(extractRoles(oidc.getUserInfo().getClaims()));
                    }
                    mapped.addAll(toAuthorities(roles));
                }
            }
            return mapped;
        };
    }

    /**
     * An {@link OAuth2UserService} that re-decorates the {@link OidcUser} with the mapped
     * authorities so that downstream {@code hasRole(...)} checks work on the principal too.
     */
    public OAuth2UserService<OidcUserRequest, OidcUser> userService() {
        OidcUserService delegate = new OidcUserService();
        return userRequest -> {
            OidcUser user = delegate.loadUser(userRequest);
            Set<String> roles = new LinkedHashSet<>(extractRoles(user.getClaims()));
            if (user.getUserInfo() != null) {
                roles.addAll(extractRoles(user.getUserInfo().getClaims()));
            }
            Collection<GrantedAuthority> authorities = toAuthorities(roles);
            String nameAttr = userRequest.getClientRegistration()
                    .getProviderDetails().getUserInfoEndpoint().getUserNameAttributeName();
            if (nameAttr == null || nameAttr.isBlank()) {
                return new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(
                        authorities, user.getIdToken(), user.getUserInfo());
            }
            return new org.springframework.security.oauth2.core.oidc.user.DefaultOidcUser(
                    authorities, user.getIdToken(), user.getUserInfo(), nameAttr);
        };
    }

    private Set<GrantedAuthority> toAuthorities(Set<String> roleValues) {
        Set<GrantedAuthority> authorities = new LinkedHashSet<>();
        AppProperties.Security s = props.getSecurity();
        boolean admin = roleValues.contains(s.getAdminRole());
        boolean user = roleValues.contains(s.getUserRole());
        if (admin) {
            authorities.add(new SimpleGrantedAuthority(Roles.ROLE_ADMIN));
            authorities.add(new SimpleGrantedAuthority(Roles.ROLE_USER));
        } else if (user || s.isDefaultUserAccess()) {
            authorities.add(new SimpleGrantedAuthority(Roles.ROLE_USER));
        }
        return authorities;
    }

    @SuppressWarnings("unchecked")
    private Set<String> extractRoles(Map<String, Object> claims) {
        Object raw = claims.get(props.getSecurity().getRolesClaim());
        Set<String> roles = new LinkedHashSet<>();
        if (raw instanceof Collection<?> c) {
            for (Object o : c) {
                roles.add(String.valueOf(o));
            }
        } else if (raw instanceof String s) {
            for (String part : s.split("[ ,]")) {
                if (!part.isBlank()) {
                    roles.add(part.trim());
                }
            }
        }
        return roles;
    }
}

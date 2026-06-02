package io.zkwebui.web;

import io.zkwebui.config.AppProperties;
import io.zkwebui.security.AuthFacade;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.ControllerAdvice;
import org.springframework.web.bind.annotation.ModelAttribute;

/** Injects the authenticated identity and a few global config values into every view. */
@ControllerAdvice(basePackageClasses = GlobalModelAdvice.class)
public class GlobalModelAdvice {

    private final AuthFacade auth;
    private final AppProperties props;

    public GlobalModelAdvice(AuthFacade auth, AppProperties props) {
        this.auth = auth;
        this.props = props;
    }

    @ModelAttribute("authName")
    public String authName(Authentication authentication) {
        return authentication == null ? null : auth.username(authentication);
    }

    @ModelAttribute("authRole")
    public String authRole(Authentication authentication) {
        return auth.isAdmin(authentication) ? "ADMIN" : "USER";
    }

    @ModelAttribute("isAdmin")
    public boolean isAdmin(Authentication authentication) {
        return auth.isAdmin(authentication);
    }

    @ModelAttribute("scmRepo")
    public String scmRepo() {
        return props.getScmRepo();
    }

    @ModelAttribute("scmRepoPath")
    public String scmRepoPath() {
        return props.getScmRepoPath();
    }
}

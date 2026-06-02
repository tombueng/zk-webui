package io.zkwebui.web;

import io.zkwebui.AbstractZkIntegrationTest;
import io.zkwebui.security.Roles;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrl;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.redirectedUrlPattern;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class WebUiIT extends AbstractZkIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Test
    void unauthenticatedHomeRedirectsToLogin() throws Exception {
        mvc.perform(get("/home"))
                .andExpect(status().is3xxRedirection())
                .andExpect(header().string("Location", containsString("/login")));
    }

    @Test
    void loginPageIsPublicAndOffersOidc() throws Exception {
        mvc.perform(get("/login"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/oauth2/authorization/entra")));
    }

    @Test
    void authenticatedHomeRendersTree() throws Exception {
        mvc.perform(get("/home").with(oidcLogin()
                        .authorities(new SimpleGrantedAuthority(Roles.ROLE_USER))
                        .idToken(t -> t.claim("preferred_username", "reader@corp"))))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("Properties")))
                .andExpect(content().string(containsString("reader@corp")));
    }

    @Test
    void adminCanCreateNodeViaForm() throws Exception {
        mvc.perform(post("/home")
                        .with(oidcLogin().authorities(
                                new SimpleGrantedAuthority(Roles.ROLE_ADMIN),
                                new SimpleGrantedAuthority(Roles.ROLE_USER)))
                        .with(csrf())
                        .param("action", "Save Node")
                        .param("currentPath", "/")
                        .param("displayPath", "/")
                        .param("newNode", "uitest"))
                .andExpect(status().is3xxRedirection())
                .andExpect(redirectedUrl("/home?zkPath=/"));
    }

    @Test
    void actuatorHealthIsPublic() throws Exception {
        mvc.perform(get("/actuator/health")).andExpect(status().isOk());
    }
}

package io.zkwebui.api;

import io.zkwebui.AbstractZkIntegrationTest;
import io.zkwebui.security.Roles;
import org.apache.curator.framework.CuratorFramework;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.OidcLoginRequestPostProcessor;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.oidcLogin;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class NodeRestControllerIT extends AbstractZkIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    CuratorFramework curator;

    static OidcLoginRequestPostProcessor admin() {
        return oidcLogin()
                .authorities(new SimpleGrantedAuthority(Roles.ROLE_ADMIN), new SimpleGrantedAuthority(Roles.ROLE_USER))
                .idToken(t -> t.claim("preferred_username", "admin@corp"));
    }

    static OidcLoginRequestPostProcessor user() {
        return oidcLogin()
                .authorities(new SimpleGrantedAuthority(Roles.ROLE_USER))
                .idToken(t -> t.claim("preferred_username", "reader@corp"));
    }

    @BeforeEach
    void cleanTree() throws Exception {
        if (curator.checkExists().forPath("/it") != null) {
            curator.delete().deletingChildrenIfNeeded().forPath("/it");
        }
    }

    @Test
    void unauthenticatedApiReturns401() throws Exception {
        mvc.perform(get("/api/nodes").param("path", "/"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void adminCanCreateBrowseUpdateAndDeleteProperty() throws Exception {
        mvc.perform(post("/api/nodes").with(admin()).contentType("application/json")
                        .content("{\"path\":\"/\",\"name\":\"it\"}"))
                .andExpect(status().isCreated());

        mvc.perform(post("/api/properties").with(admin()).contentType("application/json")
                        .content("{\"path\":\"/it\",\"name\":\"color\",\"value\":\"blue\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/nodes").with(user()).param("path", "/it"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.path").value("/it"))
                .andExpect(jsonPath("$.leaves[*].name", hasItem("color")))
                .andExpect(jsonPath("$.leaves[?(@.name=='color')].value", hasItem("blue")));

        mvc.perform(put("/api/properties").with(admin()).contentType("application/json")
                        .content("{\"path\":\"/it\",\"name\":\"color\",\"value\":\"green\"}"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/nodes").with(admin()).param("path", "/it"))
                .andExpect(jsonPath("$.leaves[?(@.name=='color')].value", hasItem("green")));

        mvc.perform(delete("/api/properties").with(admin()).param("path", "/it/color"))
                .andExpect(status().isOk());

        mvc.perform(get("/api/nodes").with(admin()).param("path", "/it"))
                .andExpect(jsonPath("$.leaves[*].name", not(hasItem("color"))));
    }

    @Test
    void readOnlyUserCannotWrite() throws Exception {
        mvc.perform(post("/api/properties").with(user()).contentType("application/json")
                        .content("{\"path\":\"/it\",\"name\":\"x\",\"value\":\"1\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void passwordPropertyIsMaskedForUserButVisibleForAdmin() throws Exception {
        mvc.perform(post("/api/nodes").with(admin()).contentType("application/json")
                .content("{\"path\":\"/\",\"name\":\"it\"}")).andExpect(status().isCreated());
        mvc.perform(post("/api/properties").with(admin()).contentType("application/json")
                .content("{\"path\":\"/it\",\"name\":\"db.password\",\"value\":\"s3cr3t\"}"))
                .andExpect(status().isCreated());

        mvc.perform(get("/api/nodes").with(user()).param("path", "/it"))
                .andExpect(jsonPath("$.leaves[?(@.name=='db.password')].value", hasItem("SOPA/PIPA BLACKLISTED VALUE")));

        mvc.perform(get("/api/nodes").with(admin()).param("path", "/it"))
                .andExpect(jsonPath("$.leaves[?(@.name=='db.password')].value", hasItem("s3cr3t")));
    }

    @Test
    void exportThenImportRoundTrips() throws Exception {
        mvc.perform(post("/api/nodes").with(admin()).contentType("application/json")
                .content("{\"path\":\"/\",\"name\":\"it\"}")).andExpect(status().isCreated());
        mvc.perform(post("/api/properties").with(admin()).contentType("application/json")
                .content("{\"path\":\"/it\",\"name\":\"a\",\"value\":\"1\"}")).andExpect(status().isCreated());

        String dump = mvc.perform(get("/api/export").with(admin()).param("path", "/it"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("/it=a=1")))
                .andReturn().getResponse().getContentAsString();

        // delete then re-import the dump
        mvc.perform(delete("/api/nodes").with(admin()).param("path", "/it")).andExpect(status().isOk());
        mvc.perform(post("/api/import").with(admin()).contentType("text/plain").content(dump))
                .andExpect(status().isOk());

        mvc.perform(get("/api/nodes").with(admin()).param("path", "/it"))
                .andExpect(jsonPath("$.leaves[?(@.name=='a')].value", hasItem("1")));
    }

    @Test
    void importRejectsInvalidFormat() throws Exception {
        mvc.perform(post("/api/import").with(admin()).contentType("text/plain")
                        .content("this is not valid"))
                .andExpect(status().isBadRequest());
    }

    @Test
    void searchFindsByValue() throws Exception {
        mvc.perform(post("/api/nodes").with(admin()).contentType("application/json")
                .content("{\"path\":\"/\",\"name\":\"it\"}")).andExpect(status().isCreated());
        mvc.perform(post("/api/properties").with(admin()).contentType("application/json")
                .content("{\"path\":\"/it\",\"name\":\"needle\",\"value\":\"findme123\"}")).andExpect(status().isCreated());

        mvc.perform(get("/api/search").with(admin()).param("q", "findme123"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.results[*].name", hasItem("needle")));
    }
}

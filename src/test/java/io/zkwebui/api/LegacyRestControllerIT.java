package io.zkwebui.api;

import io.zkwebui.AbstractZkIntegrationTest;
import org.apache.curator.framework.CuratorFramework;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.nio.charset.StandardCharsets;

import static org.hamcrest.Matchers.containsString;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class LegacyRestControllerIT extends AbstractZkIntegrationTest {

    @Autowired
    MockMvc mvc;

    @Autowired
    CuratorFramework curator;

    @BeforeEach
    void seed() throws Exception {
        if (curator.checkExists().forPath("/appconfig") != null) {
            curator.delete().deletingChildrenIfNeeded().forPath("/appconfig");
        }
        create("/appconfig/hosts/myhost.com", "/appconfig/dev");
        create("/appconfig/dev/foo", "bar");
        create("/appconfig/dev/secret.password", "hunter2");
    }

    private void create(String path, String value) throws Exception {
        curator.create().creatingParentsIfNeeded().forPath(path, value.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void resolvesPropertyByHostLookup() throws Exception {
        mvc.perform(get("/acd/appconfig").param("host", "myhost.com").param("propNames", "foo"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("foo=bar")));
    }

    @Test
    void exposesPasswordWhenNotBlocked() throws Exception {
        // default blockPwdOverRest=false -> admin access -> password visible
        mvc.perform(get("/acd/appconfig").param("host", "myhost.com").param("propNames", "secret.password"))
                .andExpect(status().isOk())
                .andExpect(content().string(containsString("secret.password=hunter2")));
    }
}

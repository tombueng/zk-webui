package io.zkwebui.api;

import io.zkwebui.config.AppProperties;
import io.zkwebui.security.AuthFacade;
import io.zkwebui.zk.LeafBean;
import io.zkwebui.zk.ZooKeeperService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/**
 * Legacy read-only property lookup compatible with the original zkui
 * {@code /acd/appconfig} endpoint, used by shell scripts.
 *
 * <p>The host name is resolved under {@code /appconfig/hosts/<host>} to a base path, then the
 * requested properties are searched across the standard hierarchy of lookup paths.</p>
 */
@RestController
public class LegacyRestController {

    private static final String ZK_HOSTS = "/appconfig/hosts";

    private final ZooKeeperService zk;
    private final AppProperties props;
    private final AuthFacade auth;

    public LegacyRestController(ZooKeeperService zk, AppProperties props, AuthFacade auth) {
        this.zk = zk;
        this.props = props;
        this.auth = auth;
    }

    @GetMapping(value = "/acd/appconfig", produces = MediaType.TEXT_PLAIN_VALUE)
    public String lookup(@RequestParam(required = false) String cluster,
                         @RequestParam(required = false) String app,
                         @RequestParam(required = false) String host,
                         @RequestParam(name = "propNames", required = false) String[] propNames,
                         HttpServletRequest request) throws Exception {

        boolean admin = !props.isBlockPwdOverRest();
        if (host == null) {
            host = auth.clientIp(request);
        }
        if (propNames == null || propNames.length == 0) {
            return "";
        }

        LeafBean hostsNode;
        if (app != null && zk.exists(ZK_HOSTS + "/" + host + ":" + app)) {
            hostsNode = zk.getNodeValue(ZK_HOSTS, host + ":" + app, admin);
        } else {
            hostsNode = zk.getNodeValue(ZK_HOSTS, host, admin);
        }
        if (hostsNode == null) {
            return "";
        }

        String lookupPath = hostsNode.strValue();
        List<String> searchPath = new ArrayList<>();
        StringBuilder subset = new StringBuilder();
        for (String element : lookupPath.split("/")) {
            subset.append(element).append('/');
            searchPath.add(subset.substring(0, subset.length() - 1));
        }

        addCombinations(searchPath, lookupPath, host, cluster, app);

        StringBuilder out = new StringBuilder();
        for (String propName : propNames) {
            String propValue = null;
            for (String path : searchPath) {
                LeafBean node = zk.getNodeValue(path, propName, admin);
                if (node != null) {
                    propValue = node.strValue();
                }
            }
            if (propValue != null) {
                out.append(propName).append('=').append(propValue).append('\n');
            }
        }
        return out.toString();
    }

    private void addCombinations(List<String> searchPath, String base, String host,
                                 String cluster, String app) throws Exception {
        if (cluster != null && app == null) {
            addIfExists(searchPath, base + "/" + host);
            addIfExists(searchPath, base + "/" + cluster);
            addIfExists(searchPath, base + "/" + cluster + "/" + host);
        } else if (app != null && cluster == null) {
            addIfExists(searchPath, base + "/" + host);
            addIfExists(searchPath, base + "/" + app);
            addIfExists(searchPath, base + "/" + app + "/" + host);
        } else if (app != null) {
            addIfExists(searchPath, base + "/" + host);
            addIfExists(searchPath, base + "/" + app);
            addIfExists(searchPath, base + "/" + app + "/" + host);
            addIfExists(searchPath, base + "/" + cluster);
            addIfExists(searchPath, base + "/" + cluster + "/" + host);
            addIfExists(searchPath, base + "/" + cluster + "/" + app);
            addIfExists(searchPath, base + "/" + cluster + "/" + app + "/" + host);
        }
    }

    private void addIfExists(List<String> searchPath, String path) throws Exception {
        if (zk.exists(path)) {
            searchPath.add(path);
        }
    }
}

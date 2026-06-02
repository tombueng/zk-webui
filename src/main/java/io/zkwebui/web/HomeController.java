package io.zkwebui.web;

import io.zkwebui.config.AppProperties;
import io.zkwebui.history.HistoryService;
import io.zkwebui.security.AuthFacade;
import io.zkwebui.zk.LeafBean;
import io.zkwebui.zk.ZkNode;
import io.zkwebui.zk.ZooKeeperService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.util.List;
import java.util.Set;

@Controller
public class HomeController {

    private final ZooKeeperService zk;
    private final HistoryService history;
    private final AuthFacade auth;
    private final AppProperties props;

    public HomeController(ZooKeeperService zk, HistoryService history, AuthFacade auth, AppProperties props) {
        this.zk = zk;
        this.history = history;
        this.auth = auth;
        this.props = props;
    }

    @GetMapping("/")
    public String root() {
        return "redirect:/home";
    }

    @GetMapping("/home")
    public String home(@RequestParam(required = false) String zkPath,
                       @RequestParam(required = false) String navigate,
                       Model model) throws Exception {
        boolean admin = auth.isAdmin();
        String displayPath;
        String currentPath;
        String parentPath;

        if (zkPath == null || zkPath.isBlank() || "/".equals(zkPath)) {
            displayPath = "/";
            currentPath = "/";
            parentPath = "/";
        } else {
            displayPath = ZooKeeperService.normalize(zkPath);
            currentPath = displayPath + "/";
            int idx = displayPath.lastIndexOf('/');
            parentPath = idx <= 0 ? "/" : displayPath.substring(0, idx);
        }

        ZkNode node = zk.listNodeEntries(displayPath, admin);
        model.addAttribute("displayPath", displayPath);
        model.addAttribute("currentPath", currentPath);
        model.addAttribute("parentPath", parentPath);
        model.addAttribute("folders", node.folders());
        model.addAttribute("leaves", node.leaves());
        model.addAttribute("breadCrumbs", "/".equals(displayPath) ? new String[0] : displayPath.split("/"));
        model.addAttribute("navigate", "true".equals(navigate));
        model.addAttribute("activeNav", "home");
        return "home";
    }

    @PostMapping("/home")
    public String action(@RequestParam String action,
                         @RequestParam(required = false, defaultValue = "/") String currentPath,
                         @RequestParam(required = false, defaultValue = "/") String displayPath,
                         @RequestParam(required = false) String newNode,
                         @RequestParam(required = false) String newProperty,
                         @RequestParam(required = false) String newValue,
                         @RequestParam(required = false) String searchStr,
                         @RequestParam(required = false) String[] nodeChkGroup,
                         @RequestParam(required = false) String[] propChkGroup,
                         RedirectAttributes redirect,
                         Model model,
                         HttpServletRequest request) throws Exception {
        boolean admin = auth.isAdmin();
        switch (action) {
            case "Save Node" -> {
                if (admin && newNode != null && !newNode.isBlank()) {
                    zk.createFolder(currentPath, newNode);
                    redirect.addFlashAttribute("flashMsg", "Node created!");
                    audit(request, "Creating node: " + ZooKeeperService.childPath(
                            ZooKeeperService.normalize(currentPath), newNode));
                }
                return "redirect:/home?zkPath=" + displayPath;
            }
            case "Save Property" -> {
                if (admin && newProperty != null && !newProperty.isBlank()) {
                    zk.createProperty(currentPath, newProperty, newValue);
                    redirect.addFlashAttribute("flashMsg", "Property saved!");
                    audit(request, "Saving property: " + currentPath + newProperty + "=" + mask(newProperty, newValue));
                }
                return "redirect:/home?zkPath=" + displayPath;
            }
            case "Update Property" -> {
                if (admin && newProperty != null && !newProperty.isBlank()) {
                    zk.updateProperty(currentPath, newProperty, newValue);
                    redirect.addFlashAttribute("flashMsg", "Property updated!");
                    audit(request, "Updating property: " + currentPath + newProperty + "=" + mask(newProperty, newValue));
                }
                return "redirect:/home?zkPath=" + displayPath;
            }
            case "Delete" -> {
                if (admin) {
                    if (propChkGroup != null) {
                        zk.deleteLeaves(List.of(propChkGroup));
                        audit(request, "Deleting properties: " + String.join(", ", propChkGroup));
                    }
                    if (nodeChkGroup != null) {
                        zk.deleteFolders(List.of(nodeChkGroup));
                        audit(request, "Deleting nodes: " + String.join(", ", nodeChkGroup));
                    }
                    redirect.addFlashAttribute("flashMsg", "Delete completed!");
                }
                return "redirect:/home?zkPath=" + displayPath;
            }
            case "Search" -> {
                Set<LeafBean> results = zk.search(searchStr == null ? "" : searchStr.trim(), admin);
                model.addAttribute("searchResult", results);
                model.addAttribute("searchStr", searchStr);
                return "search";
            }
            default -> {
                return "redirect:/home";
            }
        }
    }

    private void audit(HttpServletRequest request, String summary) {
        history.record(auth.username(), auth.clientIp(request), summary);
    }

    private static String mask(String name, String value) {
        return ZooKeeperService.isPasswordField(name) ? ZooKeeperService.SOPA_PIPA : value;
    }
}

package io.zkwebui.api;

import io.zkwebui.api.dto.Dtos.CreateNodeRequest;
import io.zkwebui.api.dto.Dtos.LeafView;
import io.zkwebui.api.dto.Dtos.NodeView;
import io.zkwebui.api.dto.Dtos.PropertyRequest;
import io.zkwebui.api.dto.Dtos.SearchResult;
import io.zkwebui.history.HistoryService;
import io.zkwebui.monitor.MonitorService;
import io.zkwebui.security.AuthFacade;
import io.zkwebui.zk.LeafBean;
import io.zkwebui.zk.ZkNode;
import io.zkwebui.zk.ZooKeeperService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import java.util.ArrayList;
import java.util.List;

/** JSON REST API for browsing and mutating ZooKeeper nodes. */
@RestController
@RequestMapping("/api")
public class NodeRestController {

    private final ZooKeeperService zk;
    private final HistoryService history;
    private final MonitorService monitor;
    private final AuthFacade auth;

    public NodeRestController(ZooKeeperService zk, HistoryService history,
                              MonitorService monitor, AuthFacade auth) {
        this.zk = zk;
        this.history = history;
        this.monitor = monitor;
        this.auth = auth;
    }

    @GetMapping("/nodes")
    public NodeView list(@RequestParam(defaultValue = "/") String path) throws Exception {
        String norm = ZooKeeperService.normalize(path);
        ZkNode node = zk.listNodeEntries(norm, auth.isAdmin());
        List<LeafView> leaves = node.leaves().stream().map(LeafView::of).toList();
        return new NodeView(norm, parentOf(norm), node.folders(), leaves);
    }

    @PostMapping("/nodes")
    @ResponseStatus(HttpStatus.CREATED)
    public void createNode(@Valid @RequestBody CreateNodeRequest req, HttpServletRequest http) throws Exception {
        zk.createFolder(req.path(), req.name());
        audit(http, "Creating node: " + ZooKeeperService.childPath(ZooKeeperService.normalize(req.path()), req.name()));
    }

    @PostMapping("/properties")
    @ResponseStatus(HttpStatus.CREATED)
    public void createProperty(@Valid @RequestBody PropertyRequest req, HttpServletRequest http) throws Exception {
        zk.createProperty(req.path(), req.name(), req.value());
        audit(http, "Saving property: " + ZooKeeperService.normalize(req.path()) + "," + req.name() + "=" + masked(req));
    }

    @PutMapping("/properties")
    public void updateProperty(@Valid @RequestBody PropertyRequest req, HttpServletRequest http) throws Exception {
        zk.updateProperty(req.path(), req.name(), req.value());
        audit(http, "Updating property: " + ZooKeeperService.normalize(req.path()) + "," + req.name() + "=" + masked(req));
    }

    @DeleteMapping("/nodes")
    public void deleteNode(@RequestParam String path, HttpServletRequest http) throws Exception {
        zk.deleteFolders(List.of(path));
        audit(http, "Deleting node: " + ZooKeeperService.normalize(path));
    }

    @DeleteMapping("/properties")
    public void deleteProperty(@RequestParam String path, HttpServletRequest http) throws Exception {
        zk.deleteLeaves(List.of(path));
        audit(http, "Deleting property: " + ZooKeeperService.normalize(path));
    }

    @GetMapping("/search")
    public SearchResult search(@RequestParam("q") String query) throws Exception {
        List<LeafView> results = new ArrayList<>();
        for (LeafBean leaf : zk.search(query.trim(), auth.isAdmin())) {
            results.add(LeafView.of(leaf));
        }
        return new SearchResult(query, results);
    }

    @GetMapping(value = "/export", produces = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> export(@RequestParam(defaultValue = "/") String path) throws Exception {
        return ResponseEntity.ok(zk.exportText(path, auth.isAdmin()));
    }

    @PostMapping(value = "/import", consumes = MediaType.TEXT_PLAIN_VALUE)
    public ResponseEntity<String> importData(@RequestBody String body,
                                             @RequestParam(defaultValue = "false") boolean overwrite,
                                             HttpServletRequest http) throws Exception {
        List<String> lines = new ArrayList<>();
        int lineNo = 0;
        for (String raw : body.split("\r?\n")) {
            lineNo++;
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (!line.startsWith("-") && !line.matches("/.+=.+=.*")) {
                return ResponseEntity.badRequest().body("Invalid format at line " + lineNo + ": " + raw);
            }
            lines.add(line);
        }
        zk.importData(lines, overwrite);
        for (String line : lines) {
            audit(http, (line.startsWith("-") ? "Import delete: " : "Import entry: ") + line);
        }
        return ResponseEntity.ok("Imported " + lines.size() + " line(s)");
    }

    @GetMapping("/monitor")
    public List<MonitorService.ServerStats> monitor() {
        return monitor.collect();
    }

    private void audit(HttpServletRequest http, String summary) {
        history.record(auth.username(), auth.clientIp(http), summary);
    }

    private static String masked(PropertyRequest req) {
        return ZooKeeperService.isPasswordField(req.name()) ? ZooKeeperService.SOPA_PIPA : req.value();
    }

    private static String parentOf(String path) {
        if (ZooKeeperService.ROOT.equals(path)) {
            return ZooKeeperService.ROOT;
        }
        int idx = path.lastIndexOf('/');
        return idx <= 0 ? ZooKeeperService.ROOT : path.substring(0, idx);
    }
}

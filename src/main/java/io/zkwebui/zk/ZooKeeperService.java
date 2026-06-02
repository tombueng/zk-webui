package io.zkwebui.zk;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import io.zkwebui.config.AppProperties;
import org.apache.curator.framework.CuratorFramework;
import org.apache.zookeeper.CreateMode;
import org.apache.zookeeper.KeeperException;
import org.apache.zookeeper.ZooDefs;
import org.apache.zookeeper.data.ACL;
import org.apache.zookeeper.data.Id;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;

/**
 * All ZooKeeper interactions used by the UI and REST API.
 *
 * <p>Mirrors the behaviour of the original zkui {@code ZooKeeperUtil}: the tree is modelled as
 * <em>folders</em> (nodes that have children) and <em>leaves</em>/properties (nodes that hold a
 * value and have no children). Password-like properties are masked for non-admins.</p>
 */
@Service
public class ZooKeeperService {

    private static final Logger log = LoggerFactory.getLogger(ZooKeeperService.class);

    public static final String ROOT = "/";
    public static final String SYSTEM_NODE = "zookeeper";
    public static final String SOPA_PIPA = "SOPA/PIPA BLACKLISTED VALUE";

    private final CuratorFramework client;
    private final List<ACL> defaultAcl;

    public ZooKeeperService(CuratorFramework client, AppProperties props) {
        this.client = client;
        this.defaultAcl = parseAcl(props.getDefaultAcl());
    }

    // ----------------------------------------------------------------------------------- listing

    /** Lists folders and leaves directly under {@code path}. */
    public ZkNode listNodeEntries(String path, boolean admin) throws Exception {
        String normPath = normalize(path);
        List<String> folders = new ArrayList<>();
        List<LeafBean> leaves = new ArrayList<>();

        for (String child : children(normPath)) {
            if (ROOT.equals(normPath) && SYSTEM_NODE.equals(child)) {
                continue; // hide /zookeeper for safety
            }
            String childPath = childPath(normPath, child);
            if (!children(childPath).isEmpty()) {
                folders.add(child);
            } else {
                leaves.add(readLeaf(normPath, child, admin));
            }
        }

        Collections.sort(folders);
        Collections.sort(leaves);
        return new ZkNode(folders, leaves);
    }

    // ------------------------------------------------------------------------------------ create

    /**
     * Creates a new folder node. To remain a folder in the zkui model an empty node would look like
     * a leaf, so a placeholder child property is created (identical to the original behaviour).
     */
    public void createFolder(String parentPath, String name) throws Exception {
        String folderPath = childPath(normalize(parentPath), name);
        create(folderPath, new byte[0]);
        create(childPath(folderPath, "foo"), "bar".getBytes(StandardCharsets.UTF_8));
    }

    /** Creates a new leaf/property under {@code parentPath}. */
    public void createProperty(String parentPath, String name, String value) throws Exception {
        create(childPath(normalize(parentPath), name), value == null ? null : value.getBytes(StandardCharsets.UTF_8));
    }

    /** Updates the value of an existing leaf/property. */
    public void updateProperty(String parentPath, String name, String value) throws Exception {
        client.setData().forPath(childPath(normalize(parentPath), name),
                value == null ? new byte[0] : value.getBytes(StandardCharsets.UTF_8));
    }

    // ------------------------------------------------------------------------------------ delete

    public void deleteLeaves(List<String> fullPaths) throws Exception {
        for (String p : fullPaths) {
            client.delete().forPath(normalize(p));
        }
    }

    public void deleteFolders(List<String> fullPaths) throws Exception {
        for (String p : fullPaths) {
            client.delete().deletingChildrenIfNeeded().forPath(normalize(p));
        }
    }

    // ------------------------------------------------------------------------------ search/export

    public Set<LeafBean> search(String searchString, boolean admin) throws Exception {
        Set<LeafBean> result = new TreeSet<>();
        Set<LeafBean> leaves = new TreeSet<>();
        exportInternal(leaves, ROOT, admin);
        for (LeafBean leaf : leaves) {
            String value = externalize(leaf.value());
            if (leaf.fullPath().contains(searchString)
                    || leaf.name().contains(searchString)
                    || value.contains(searchString)) {
                result.add(leaf);
            }
        }
        return result;
    }

    public Set<LeafBean> exportTree(String zkPath, boolean admin) throws Exception {
        Set<LeafBean> leaves = new TreeSet<>();
        exportInternal(leaves, normalize(zkPath), admin);
        return leaves;
    }

    private void exportInternal(Set<LeafBean> acc, String path, boolean admin) throws Exception {
        for (String child : children(path)) {
            if (ROOT.equals(path) && SYSTEM_NODE.equals(child)) {
                continue;
            }
            String childPath = childPath(path, child);
            if (children(childPath).isEmpty()) {
                acc.add(readLeaf(path, child, admin));
            } else {
                exportInternal(acc, childPath, admin);
            }
        }
    }

    /** Renders the export/import text format: one {@code path=name=value} per line. */
    public String exportText(String zkPath, boolean admin) throws Exception {
        StringBuilder sb = new StringBuilder();
        sb.append("#ZkWebUI dump of ").append(normalize(zkPath)).append('\n');
        for (LeafBean leaf : exportTree(zkPath, admin)) {
            sb.append(leaf.path()).append('=').append(leaf.name()).append('=')
              .append(externalize(leaf.value())).append('\n');
        }
        return sb.toString();
    }

    // ------------------------------------------------------------------------------------ import

    /**
     * Imports a list of lines in the zkui format.
     * <ul>
     *   <li>{@code path=name=value} — create (and update when {@code overwrite}) a property</li>
     *   <li>{@code -/full/path} — delete a node</li>
     * </ul>
     */
    public void importData(List<String> lines, boolean overwrite) throws Exception {
        for (String line : lines) {
            if (line.startsWith("-")) {
                String toDelete = normalize(line.substring(1));
                if (exists(toDelete)) {
                    client.delete().forPath(toDelete);
                }
                continue;
            }
            int firstEq = line.indexOf('=');
            int secEq = line.indexOf('=', firstEq + 1);
            String path = line.substring(0, firstEq);
            if (ROOT.equals(path)) {
                path = "";
            }
            String name = line.substring(firstEq + 1, secEq);
            String value = readExternalized(line.substring(secEq + 1));
            String fullPath = path + "/" + name;
            if (fullPath.startsWith("/" + SYSTEM_NODE)) {
                log.debug("Skipping system node import: {}", fullPath);
                continue;
            }
            if (!exists(fullPath)) {
                createPathAndNode(path, name, value.getBytes(StandardCharsets.UTF_8));
            } else if (overwrite) {
                client.setData().forPath(fullPath, value.getBytes(StandardCharsets.UTF_8));
            } else {
                log.info("Skipping existing property {} (overwrite disabled)", fullPath);
            }
        }
    }

    private void createPathAndNode(String path, String name, byte[] data) throws Exception {
        StringBuilder curr = new StringBuilder();
        for (String folder : path.split("/")) {
            if (folder.isEmpty()) {
                continue;
            }
            curr.append('/').append(folder);
            if (!exists(curr.toString())) {
                create(curr.toString(), new byte[0]);
            }
        }
        String leafPath = (path.isEmpty() ? "" : path) + "/" + name;
        if (exists(leafPath)) {
            client.delete().forPath(leafPath);
        }
        create(leafPath, data);
    }

    // ------------------------------------------------------------------------------ value lookup

    /** Reads the value at an arbitrary full path (used by the REST lookup), masking for non-admins. */
    public LeafBean getNodeValue(String parentPath, String name, boolean admin) {
        try {
            String full = childPath(normalize(parentPath), name);
            if (!exists(full)) {
                return null;
            }
            byte[] data = client.getData().forPath(full);
            if (!admin && isPasswordField(name)) {
                return new LeafBean(parentPath, name, SOPA_PIPA.getBytes(StandardCharsets.UTF_8));
            }
            return new LeafBean(parentPath, name, data);
        } catch (Exception e) {
            log.debug("Lookup failed for {}/{}: {}", parentPath, name, e.getMessage());
            return null;
        }
    }

    public boolean exists(String fullPath) throws Exception {
        return client.checkExists().forPath(normalize(fullPath)) != null;
    }

    // ----------------------------------------------------------------------------------- helpers

    private LeafBean readLeaf(String parentPath, String child, boolean admin) throws Exception {
        byte[] data = client.getData().forPath(childPath(parentPath, child));
        if (!admin && isPasswordField(child)) {
            return new LeafBean(parentPath, child, SOPA_PIPA.getBytes(StandardCharsets.UTF_8));
        }
        return new LeafBean(parentPath, child, data);
    }

    private List<String> children(String path) throws Exception {
        try {
            return client.getChildren().forPath(path);
        } catch (KeeperException.NoNodeException e) {
            return Collections.emptyList();
        }
    }

    private void create(String path, byte[] data) throws Exception {
        try {
            client.create().withMode(CreateMode.PERSISTENT).withACL(defaultAcl).forPath(path, data);
        } catch (KeeperException.NodeExistsException ignored) {
            // node already present
        }
    }

    public static boolean isPasswordField(String property) {
        String p = property.toLowerCase();
        return p.contains("pwd") || p.contains("password") || p.contains("passwd");
    }

    public static String externalize(byte[] value) {
        if (value == null) {
            return "";
        }
        return new String(value, StandardCharsets.UTF_8).replace("\n", "\\n").replace("\r", "");
    }

    private static String readExternalized(String raw) {
        return raw.replace("\\n", "\n");
    }

    /** Normalizes a path: ensures a leading slash and strips a trailing slash (except for root). */
    public static String normalize(String path) {
        if (path == null || path.isEmpty()) {
            return ROOT;
        }
        String p = path.startsWith("/") ? path : "/" + path;
        if (p.length() > 1 && p.endsWith("/")) {
            p = p.substring(0, p.length() - 1);
        }
        return p;
    }

    public static String childPath(String parent, String name) {
        return ROOT.equals(parent) ? ROOT + name : parent + "/" + name;
    }

    private List<ACL> parseAcl(String json) {
        if (json == null || json.isBlank()) {
            log.info("No defaultAcl configured: using world:anyone OPEN_ACL_UNSAFE");
            return ZooDefs.Ids.OPEN_ACL_UNSAFE;
        }
        try {
            List<ACL> acls = new ArrayList<>();
            JsonNode root = new ObjectMapper().readTree(json);
            for (JsonNode acl : root.get("acls")) {
                String scheme = acl.get("scheme").asText().trim();
                String id = acl.get("id").asText().trim();
                int perms = 0;
                for (char c : acl.get("perms").asText().toLowerCase().trim().toCharArray()) {
                    perms |= switch (c) {
                        case 'a' -> ZooDefs.Perms.ADMIN;
                        case 'c' -> ZooDefs.Perms.CREATE;
                        case 'd' -> ZooDefs.Perms.DELETE;
                        case 'r' -> ZooDefs.Perms.READ;
                        case 'w' -> ZooDefs.Perms.WRITE;
                        case '*' -> ZooDefs.Perms.ALL;
                        default -> throw new IllegalArgumentException("Illegal ACL permission char: " + c);
                    };
                }
                acls.add(new ACL(perms, new Id(scheme, id)));
            }
            return acls;
        } catch (Exception e) {
            throw new IllegalArgumentException("Unable to parse defaultAcl: " + json, e);
        }
    }
}

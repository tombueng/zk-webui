package io.zkwebui.zk;

import java.nio.charset.StandardCharsets;

/**
 * A leaf znode (a property): a node that holds a value and (in the zkui model) has no children.
 *
 * @param path  parent path of the property
 * @param name  property name (the last path segment)
 * @param value raw bytes of the property value (already masked for non-admins where applicable)
 */
public record LeafBean(String path, String name, byte[] value) implements Comparable<LeafBean> {

    public String strValue() {
        return value == null ? "" : new String(value, StandardCharsets.UTF_8);
    }

    /** Full path of this property, e.g. {@code /a/b/name}. */
    public String fullPath() {
        return "/".equals(path) ? path + name : path + "/" + name;
    }

    @Override
    public int compareTo(LeafBean o) {
        int c = path.compareTo(o.path);
        return c != 0 ? c : name.compareTo(o.name);
    }
}

package io.zkwebui.zk;

import java.util.List;

/**
 * The contents of a znode path: sub-folders (child nodes that have children of their own)
 * and leaves (child nodes that hold a value).
 */
public record ZkNode(List<String> folders, List<LeafBean> leaves) {
}

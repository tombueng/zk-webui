package io.zkwebui.api.dto;

import io.zkwebui.zk.LeafBean;
import io.zkwebui.zk.ZooKeeperService;
import jakarta.validation.constraints.NotBlank;

import java.util.List;

/** Request/response payloads for the JSON REST API. */
public final class Dtos {

    private Dtos() {
    }

    public record LeafView(String name, String value, String fullPath, boolean password) {
        public static LeafView of(LeafBean leaf) {
            return new LeafView(leaf.name(), leaf.strValue(), leaf.fullPath(),
                    ZooKeeperService.isPasswordField(leaf.name()));
        }
    }

    public record NodeView(String path, String parentPath, List<String> folders, List<LeafView> leaves) {
    }

    public record CreateNodeRequest(@NotBlank String path, @NotBlank String name) {
    }

    public record PropertyRequest(@NotBlank String path, @NotBlank String name, String value) {
    }

    public record SearchResult(String query, List<LeafView> results) {
    }
}

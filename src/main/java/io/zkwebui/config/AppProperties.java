package io.zkwebui.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Application configuration mirrored from the original zkui config.cfg.
 * Bound from the {@code zkui.*} namespace.
 */
@ConfigurationProperties(prefix = "zkui")
public class AppProperties {

    /** Comma separated zookeeper ensemble, e.g. {@code host1:2181,host2:2181}. */
    private String zkServer = "localhost:2181";

    /** ZooKeeper session timeout in milliseconds. */
    private int zkSessionTimeoutMs = 30000;

    /** ZooKeeper connection timeout in milliseconds. */
    private int zkConnectionTimeoutMs = 15000;

    /**
     * Default ACL applied to created nodes, JSON form:
     * {@code {"acls":[{"scheme":"ip","id":"10.0.0.1","perms":"*"}]}}.
     * Empty means world:anyone:all (OPEN_ACL_UNSAFE).
     */
    private String defaultAcl = "";

    /** When true, passwords are masked even over the REST lookup API. */
    private boolean blockPwdOverRest = false;

    /** Default http(s) prefix of the SCM repository used by the import dialog. */
    private String scmRepo = "";

    /** Path appended to the SCM repository url. */
    private String scmRepoPath = "";

    /** Message shown on the login page. */
    private String loginMessage = "Sign in with your organization account.";

    private final Security security = new Security();

    public static class Security {
        /** OIDC claim that carries the user's roles/groups. */
        private String rolesClaim = "roles";
        /** Value within {@link #rolesClaim} that grants ADMIN privileges. */
        private String adminRole = "ZKUI.Admin";
        /** Value within {@link #rolesClaim} that grants (read-only) USER privileges. */
        private String userRole = "ZKUI.User";
        /** When true, any successfully authenticated user without an explicit role becomes USER. */
        private boolean defaultUserAccess = true;

        public String getRolesClaim() { return rolesClaim; }
        public void setRolesClaim(String rolesClaim) { this.rolesClaim = rolesClaim; }
        public String getAdminRole() { return adminRole; }
        public void setAdminRole(String adminRole) { this.adminRole = adminRole; }
        public String getUserRole() { return userRole; }
        public void setUserRole(String userRole) { this.userRole = userRole; }
        public boolean isDefaultUserAccess() { return defaultUserAccess; }
        public void setDefaultUserAccess(boolean defaultUserAccess) { this.defaultUserAccess = defaultUserAccess; }
    }

    public String getZkServer() { return zkServer; }
    public void setZkServer(String zkServer) { this.zkServer = zkServer; }
    public int getZkSessionTimeoutMs() { return zkSessionTimeoutMs; }
    public void setZkSessionTimeoutMs(int zkSessionTimeoutMs) { this.zkSessionTimeoutMs = zkSessionTimeoutMs; }
    public int getZkConnectionTimeoutMs() { return zkConnectionTimeoutMs; }
    public void setZkConnectionTimeoutMs(int zkConnectionTimeoutMs) { this.zkConnectionTimeoutMs = zkConnectionTimeoutMs; }
    public String getDefaultAcl() { return defaultAcl; }
    public void setDefaultAcl(String defaultAcl) { this.defaultAcl = defaultAcl; }
    public boolean isBlockPwdOverRest() { return blockPwdOverRest; }
    public void setBlockPwdOverRest(boolean blockPwdOverRest) { this.blockPwdOverRest = blockPwdOverRest; }
    public String getScmRepo() { return scmRepo; }
    public void setScmRepo(String scmRepo) { this.scmRepo = scmRepo; }
    public String getScmRepoPath() { return scmRepoPath; }
    public void setScmRepoPath(String scmRepoPath) { this.scmRepoPath = scmRepoPath; }
    public String getLoginMessage() { return loginMessage; }
    public void setLoginMessage(String loginMessage) { this.loginMessage = loginMessage; }
    public Security getSecurity() { return security; }
}

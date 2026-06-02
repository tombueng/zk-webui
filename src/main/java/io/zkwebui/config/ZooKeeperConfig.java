package io.zkwebui.config;

import org.apache.curator.framework.CuratorFramework;
import org.apache.curator.framework.CuratorFrameworkFactory;
import org.apache.curator.retry.ExponentialBackoffRetry;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration
public class ZooKeeperConfig {

    /**
     * A single, application-managed Curator client for the configured ensemble.
     * Curator transparently handles (re)connection and retries.
     */
    @Bean(destroyMethod = "close")
    public CuratorFramework curatorFramework(AppProperties props) {
        CuratorFramework client = CuratorFrameworkFactory.builder()
                .connectString(props.getZkServer())
                .sessionTimeoutMs(props.getZkSessionTimeoutMs())
                .connectionTimeoutMs(props.getZkConnectionTimeoutMs())
                .retryPolicy(new ExponentialBackoffRetry(1000, 3))
                .build();
        client.start();
        return client;
    }
}

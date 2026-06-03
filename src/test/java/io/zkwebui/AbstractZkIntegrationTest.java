package io.zkwebui;

import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.containers.wait.strategy.Wait;
import org.testcontainers.utility.DockerImageName;

/**
 * Base class that boots a real ZooKeeper instance in Docker (via Testcontainers) and points the
 * application's Curator client at it. A single container is shared across all integration tests.
 */
public abstract class AbstractZkIntegrationTest {

    static final GenericContainer<?> ZOOKEEPER =
            new GenericContainer<>(DockerImageName.parse("zookeeper:3.9.5"))
                    .withExposedPorts(2181)
                    .withEnv("ZOO_4LW_COMMANDS_WHITELIST", "*")
                    .waitingFor(Wait.forLogMessage(".*binding to port.*\\n", 1));

    static {
        ZOOKEEPER.start();
    }

    @DynamicPropertySource
    static void zkProperties(DynamicPropertyRegistry registry) {
        registry.add("zkui.zk-server",
                () -> ZOOKEEPER.getHost() + ":" + ZOOKEEPER.getMappedPort(2181));
        registry.add("zkui.zk-session-timeout-ms", () -> "15000");
    }
}

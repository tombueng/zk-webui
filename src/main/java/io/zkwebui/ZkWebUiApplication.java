package io.zkwebui;

import io.zkwebui.config.AppProperties;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.boot.context.properties.EnableConfigurationProperties;

@SpringBootApplication
@EnableConfigurationProperties(AppProperties.class)
public class ZkWebUiApplication {

    public static void main(String[] args) {
        SpringApplication.run(ZkWebUiApplication.class, args);
    }
}

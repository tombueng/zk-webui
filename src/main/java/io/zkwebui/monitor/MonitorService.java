package io.zkwebui.monitor;

import io.zkwebui.config.AppProperties;
import org.springframework.stereotype.Service;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.io.PrintWriter;
import java.net.InetSocketAddress;
import java.net.Socket;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

/** Queries ZooKeeper server status via the four-letter-word admin commands. */
@Service
public class MonitorService {

    private final AppProperties props;

    public MonitorService(AppProperties props) {
        this.props = props;
    }

    public record ServerStats(String server, String stat, String envi) {
    }

    public List<ServerStats> collect() {
        List<ServerStats> all = new ArrayList<>();
        for (String server : props.getZkServer().split(",")) {
            String s = server.trim();
            if (s.isEmpty()) {
                continue;
            }
            String[] hostPort = s.split(":");
            String host = hostPort[0];
            int port = hostPort.length > 1 ? Integer.parseInt(hostPort[1]) : 2181;
            all.add(new ServerStats(s, fourLetter("stat", host, port), fourLetter("envi", host, port)));
        }
        return all;
    }

    private String fourLetter(String cmd, String host, int port) {
        try (Socket socket = new Socket()) {
            socket.connect(new InetSocketAddress(host, port), 3000);
            socket.setSoTimeout(3000);
            try (PrintWriter out = new PrintWriter(socket.getOutputStream(), true);
                 BufferedReader in = new BufferedReader(
                         new InputStreamReader(socket.getInputStream(), StandardCharsets.UTF_8))) {
                out.println(cmd);
                StringBuilder sb = new StringBuilder();
                String line;
                while ((line = in.readLine()) != null) {
                    sb.append(line).append('\n');
                }
                return sb.toString();
            }
        } catch (IOException e) {
            return "Unable to run '" + cmd + "' against " + host + ":" + port + " - " + e.getMessage();
        }
    }
}

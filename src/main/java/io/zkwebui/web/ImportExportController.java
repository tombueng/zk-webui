package io.zkwebui.web;

import io.zkwebui.history.HistoryService;
import io.zkwebui.security.AuthFacade;
import io.zkwebui.zk.ZooKeeperService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Controller;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.multipart.MultipartFile;
import org.springframework.web.servlet.mvc.support.RedirectAttributes;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

@Controller
public class ImportExportController {

    private final ZooKeeperService zk;
    private final HistoryService history;
    private final AuthFacade auth;

    public ImportExportController(ZooKeeperService zk, HistoryService history, AuthFacade auth) {
        this.zk = zk;
        this.history = history;
        this.auth = auth;
    }

    @GetMapping("/export")
    public ResponseEntity<String> export(@RequestParam(required = false, defaultValue = "/") String zkPath)
            throws Exception {
        String body = zk.exportText(zkPath, auth.isAdmin());
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"" + exportFileName(zkPath) + "\"")
                .contentType(MediaType.TEXT_PLAIN)
                .body(body);
    }

    /** Builds a download filename from the exported node path, e.g. {@code /services/payments}
     *  -> {@code zk-export-services-payments.txt}, root -> {@code zk-export-root.txt}. */
    static String exportFileName(String zkPath) {
        String slug = ZooKeeperService.normalize(zkPath)
                .replaceAll("^/", "")
                .replaceAll("[^A-Za-z0-9._-]+", "-")
                .replaceAll("(^-+|-+$)", "");
        return "zk-export-" + (slug.isEmpty() ? "root" : slug) + ".txt";
    }

    @PostMapping("/import")
    public String importData(@RequestParam(required = false) MultipartFile scmFile,
                             @RequestParam(required = false, defaultValue = "false") boolean scmOverwrite,
                             @RequestParam(required = false, defaultValue = "") String scmServer,
                             @RequestParam(required = false, defaultValue = "") String scmFilePath,
                             @RequestParam(required = false, defaultValue = "") String scmFileRevision,
                             RedirectAttributes redirect,
                             HttpServletRequest request) throws Exception {
        if (!auth.isAdmin()) {
            redirect.addFlashAttribute("flashMsg", "Import requires admin privileges.");
            return "redirect:/home";
        }

        String content;
        String source;
        if (scmFile != null && !scmFile.isEmpty()) {
            content = new String(scmFile.getBytes(), StandardCharsets.UTF_8);
            source = scmFile.getOriginalFilename();
        } else if (!scmFilePath.isBlank()) {
            source = scmServer + scmFileRevision + "@" + scmFilePath;
            content = fetchUrl(source);
        } else {
            redirect.addFlashAttribute("flashMsg", "No import file provided.");
            return "redirect:/home";
        }

        List<String> lines = new ArrayList<>();
        int lineNo = 0;
        for (String raw : content.split("\r?\n")) {
            lineNo++;
            String line = raw.trim();
            if (line.isEmpty() || line.startsWith("#")) {
                continue;
            }
            if (!line.startsWith("-") && !line.matches("/.+=.+=.*")) {
                redirect.addFlashAttribute("flashMsg", "Invalid format at line " + lineNo + ": " + raw);
                return "redirect:/home";
            }
            lines.add(line);
        }

        zk.importData(lines, scmOverwrite);
        for (String line : lines) {
            audit(request, "File: " + source + ", " + (line.startsWith("-") ? "Deleting: " : "Adding: ") + line);
        }
        redirect.addFlashAttribute("flashMsg", "Import completed!");
        return "redirect:/home";
    }

    private String fetchUrl(String url) throws IOException, InterruptedException {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest req = HttpRequest.newBuilder(URI.create(url)).GET().build();
        HttpResponse<String> resp = client.send(req, HttpResponse.BodyHandlers.ofString(StandardCharsets.UTF_8));
        try (BufferedReader ignored = new BufferedReader(new InputStreamReader(
                new java.io.ByteArrayInputStream(resp.body().getBytes(StandardCharsets.UTF_8))))) {
            return resp.body();
        }
    }

    private void audit(HttpServletRequest request, String summary) {
        history.record(auth.username(), auth.clientIp(request), summary);
    }
}

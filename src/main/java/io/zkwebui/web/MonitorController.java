package io.zkwebui.web;

import io.zkwebui.monitor.MonitorService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;

@Controller
public class MonitorController {

    private final MonitorService monitor;

    public MonitorController(MonitorService monitor) {
        this.monitor = monitor;
    }

    @GetMapping("/monitor")
    public String monitor(Model model) {
        model.addAttribute("servers", monitor.collect());
        model.addAttribute("activeNav", "monitor");
        return "monitor";
    }
}

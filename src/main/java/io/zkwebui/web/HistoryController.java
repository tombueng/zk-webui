package io.zkwebui.web;

import io.zkwebui.history.HistoryService;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
public class HistoryController {

    private final HistoryService history;

    public HistoryController(HistoryService history) {
        this.history = history;
    }

    @GetMapping("/history")
    public String history(Model model) {
        model.addAttribute("historyLst", history.recent());
        model.addAttribute("historyNode", "");
        model.addAttribute("activeNav", "history");
        return "history";
    }

    @PostMapping("/history")
    public String filtered(@RequestParam(required = false) String action,
                           @RequestParam(required = false, defaultValue = "") String historyNode,
                           Model model) {
        if (!"showhistory".equals(action)) {
            return "redirect:/history";
        }
        model.addAttribute("historyLst", history.byNode(historyNode));
        model.addAttribute("historyNode", historyNode);
        model.addAttribute("activeNav", "history");
        return "history";
    }
}

package io.zkwebui.history;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Service
public class HistoryService {

    private final HistoryRepository repository;

    public HistoryService(HistoryRepository repository) {
        this.repository = repository;
    }

    @Transactional
    public void record(String user, String ip, String summary) {
        repository.save(new History(user, ip, summary, Instant.now()));
    }

    @Transactional(readOnly = true)
    public List<History> recent() {
        return repository.findTop500ByOrderByChangeDateDesc();
    }

    @Transactional(readOnly = true)
    public List<History> byNode(String fragment) {
        return repository.findByChangeSummaryContainingOrderByChangeDateDesc(fragment);
    }
}

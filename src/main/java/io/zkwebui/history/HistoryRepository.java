package io.zkwebui.history;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface HistoryRepository extends JpaRepository<History, Long> {

    List<History> findTop500ByOrderByChangeDateDesc();

    List<History> findByChangeSummaryContainingOrderByChangeDateDesc(String fragment);
}

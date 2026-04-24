package com.finvu.analytics.jobs.service;

import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import java.util.Optional;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Service;

@Service
public class BillingService {

    private static final Logger log = LoggerFactory.getLogger(BillingService.class);
    private final BillingExportOrchestrator exportOrchestrator;

    public BillingService(BillingExportOrchestrator exportOrchestrator) {
        this.exportOrchestrator = exportOrchestrator;
    }

    public void runScheduledExport() {
        YearMonth previousMonth = YearMonth.from(LocalDate.now(ZoneId.systemDefault())).minusMonths(1);
        exportOrchestrator.exportMonth(previousMonth, "scheduled");
    }

    @Async
    public void runManualExport(Optional<YearMonth> month) {
        YearMonth yearMonth = month.orElseGet(() -> YearMonth.from(LocalDate.now(ZoneId.systemDefault())).minusMonths(1));
        log.info("Starting async export for month: {}", yearMonth);
        
        try {
            exportOrchestrator.exportMonth(yearMonth, "manual");
            log.info("Completed async export for month: {}", yearMonth);
        } catch (Exception e) {
            log.error("Failed async export for month: {}", yearMonth, e);
        }
    }
}

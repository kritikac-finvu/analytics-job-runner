package com.finvu.analytics.jobs.job;

import com.finvu.analytics.jobs.service.BillingService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "jobs.billing.export", name = "enabled", havingValue = "true")
public class BillingJob {

    private static final Logger log = LoggerFactory.getLogger(BillingJob.class);

    private final BillingService billingService;

    public BillingJob(BillingService billingService) {
        this.billingService = billingService;
    }

    @Scheduled(cron = "${jobs.billing.export.cron}")
    public void runOnSchedule() {
        log.info("Billing Job Execution Start");
        billingService.runScheduledExport();
    }
}

package com.finvu.analytics.jobs.controller;

import com.finvu.analytics.jobs.service.BillingService;
import java.time.YearMonth;
import java.util.Map;
import java.util.Optional;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/jobs")
public class JobTriggerController {

    private final BillingService billingService;

    public JobTriggerController(BillingService billingService) {
        this.billingService = billingService;
    }

    @PostMapping("/billing/run")
    public ResponseEntity<?> runBilling(
            @RequestParam(required = false) Integer year,
            @RequestParam(required = false) Integer month) {
        Optional<YearMonth> targetMonth = (year != null && month != null)
            ? Optional.of(YearMonth.of(year, month))
            : Optional.empty();
        
        billingService.runManualExport(targetMonth);
        return ResponseEntity.accepted().body(Map.of("status", "started"));
    }
}

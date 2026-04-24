package com.finvu.analytics.jobs.service;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;

import java.time.YearMonth;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class BillingServiceTest {

    @Mock
    private BillingExportOrchestrator orchestrator;

    private BillingService billingService;

    @BeforeEach
    void setUp() {
        billingService = new BillingService(orchestrator);
    }

    @Test
    void scheduledExport_invokesOrchestrator() {
        billingService.runScheduledExport();
        verify(orchestrator).exportMonth(any(YearMonth.class), eq("scheduled"));
    }

    @Test
    void manualExport_alwaysInvokesOrchestrator() {
        YearMonth target = YearMonth.of(2025, 4);
        Optional<YearMonth> month = Optional.of(target);
        billingService.runManualExport(month);

        verify(orchestrator).exportMonth(eq(target), eq("manual"));
    }
}

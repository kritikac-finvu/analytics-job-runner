package com.finvu.analytics.jobs.service;

import com.finvu.analytics.jobs.client.ZohoWorkDriveFolderService;
import com.finvu.analytics.jobs.client.ZohoWorkDriveUploadClient;
import com.finvu.analytics.jobs.repository.BillingLogRepository;
import com.finvu.analytics.jobs.util.ZipExportFiles;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardCopyOption;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Comparator;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Service
public class BillingExportOrchestrator {

    private static final Logger log = LoggerFactory.getLogger(BillingExportOrchestrator.class);

    @Value("${zoho.workdrive.enabled:false}")
    private boolean zohoEnabled;

    @Value("${jobs.billing.export.zoho-parent-folder-id:}")
    private String zohoParentFolderId;

    @Value("${jobs.billing.export.artefact-path:/tmp/billing}")
    private String artefactPath;

    @Value("${jobs.billing.export.use-month-subfolders:true}")
    private boolean useMonthSubfolders;

    private final BillingLogRepository billingLogRepository;
    private final ZohoWorkDriveUploadClient zohoUpload;
    private final ZohoWorkDriveFolderService zohoFolders;

    public BillingExportOrchestrator(
            BillingLogRepository billingLogRepository,
            ZohoWorkDriveUploadClient zohoUpload,
            ZohoWorkDriveFolderService zohoFolders) {
        this.billingLogRepository = billingLogRepository;
        this.zohoUpload = zohoUpload;
        this.zohoFolders = zohoFolders;
    }

    public void exportMonth(YearMonth month, String mode) {
        LocalDate start = month.atDay(1);
        LocalDate end = month.plusMonths(1).atDay(1);

        List<String> fiuIds = billingLogRepository.distinctFiuIds(start, end);
        if (fiuIds.isEmpty()) {
            log.info("No data found for month {} (mode: {})", month, mode);
            return;
        }

        try {
            // Create persistent work directory for this month
            Path monthDir = Paths.get(artefactPath, month.toString());
            Files.createDirectories(monthDir);
            log.info("Exporting {} FIUs for month {} to {}", fiuIds.size(), month, monthDir);

            // Export CSVs
            for (String fiuId : fiuIds) {
                exportFiu(month, start, end, fiuId, monthDir);
            }

            // Create ZIP in same directory
            String zipName = BillingLogRepository.buildMonthZipFileName(month);
            Path zipFile = monthDir.resolve(zipName);
            log.info("Creating ZIP file {} from {} CSV files...", zipName, fiuIds.size());
            ZipExportFiles.zipDirectory(monthDir, zipFile);
            long zipSizeMB = Files.size(zipFile) / (1024 * 1024);
            log.info("Created ZIP {} ({} MB)", zipName, zipSizeMB);

            // Upload to Zoho if enabled
            if (zohoEnabled && zohoParentFolderId != null && !zohoParentFolderId.isBlank()) {
                log.info("Starting upload to Zoho...");
                uploadToZoho(month, zipFile);
                log.info("Upload complete - cleaning up local files");
                // Only delete after successful upload
                cleanup(monthDir);
                log.info("Export complete for month {} - uploaded and cleaned up (mode: {})", month, mode);
            } else {
                log.info("Export complete for month {} - files kept in {} (mode: {})", month, monthDir, mode);
            }

        } catch (Exception e) {
            log.error("Export failed for month {}: {} - files kept for retry", month, e.getMessage(), e);
            throw new IllegalStateException("Billing export failed", e);
        }
    }

    private void exportFiu(YearMonth month, LocalDate start, LocalDate end, String fiuId, Path path) {
        try {
            String csvName = BillingLogRepository.buildFiuCsvFileName(fiuId, month);
            Path csvPath = path.resolve(csvName);
            long rows = billingLogRepository.streamFiuToCsv(fiuId, start, end, csvPath);
            log.info("Exported {} rows for FIU '{}' to {}", rows, fiuId, csvName);
        } catch (Exception e) {
            log.error("Failed to export FIU '{}': {}", fiuId, e.getMessage());
            throw new IllegalStateException("FIU export failed: " + fiuId, e);
        }
    }

    private void uploadToZoho(YearMonth month, Path zipFile) throws Exception {
        String parentFolder = useMonthSubfolders
                ? zohoFolders.getOrCreateMonthFolder(month, zohoParentFolderId)
                : zohoParentFolderId;

        String zipName = zipFile.getFileName().toString();
        zohoUpload.upload(zipFile, zipName, parentFolder);
        log.info("Uploaded {} to Zoho folder {}", zipName, parentFolder);
    }

    private void cleanup(Path dir) {
        if (dir != null && Files.exists(dir)) {
            try (var paths = Files.walk(dir)) {
                paths.sorted(Comparator.reverseOrder()).forEach(p -> {
                    try {
                        Files.delete(p);
                    } catch (Exception ignored) {}
                });
                log.info("Cleaned up work directory {}", dir);
            } catch (Exception e) {
                log.warn("Failed to cleanup directory {}: {}", dir, e.getMessage());
            }
        }
    }
}

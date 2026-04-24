package com.finvu.analytics.jobs.util;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.zip.ZipEntry;
import java.util.zip.ZipFile;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

class ZipExportFilesTest {

    @TempDir
    Path tempDir;

    @Test
    void zipDirectory_createsValidZip() throws Exception {
        Path sourceDir = tempDir.resolve("source");
        Files.createDirectories(sourceDir);
        Files.writeString(sourceDir.resolve("file1.txt"), "content1");
        Files.writeString(sourceDir.resolve("file2.txt"), "content2");

        Path zipFile = tempDir.resolve("output.zip");
        ZipExportFiles.zipDirectory(sourceDir, zipFile);

        assertTrue(Files.exists(zipFile));
        assertTrue(Files.size(zipFile) > 0);

        try (ZipFile zip = new ZipFile(zipFile.toFile())) {
            List<String> entries = zip.stream().map(ZipEntry::getName).toList();
            assertEquals(2, entries.size());
            assertTrue(entries.contains("file1.txt"));
            assertTrue(entries.contains("file2.txt"));
        }
    }
}

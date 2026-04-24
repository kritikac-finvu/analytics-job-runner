package com.finvu.analytics.jobs.util;

import java.io.BufferedInputStream;
import java.io.OutputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.zip.Deflater;
import java.util.zip.ZipEntry;
import java.util.zip.ZipOutputStream;

public final class ZipExportFiles {

    private ZipExportFiles() {}

    public static void zipDirectory(Path sourceDir, Path targetZip) throws Exception {
        if (!Files.isDirectory(sourceDir)) {
            throw new IllegalArgumentException("Source must be a directory");
        }

        Files.createDirectories(targetZip.getParent());

        try (OutputStream out = Files.newOutputStream(targetZip);
             ZipOutputStream zipOutputStream = new ZipOutputStream(out)) {
            zipOutputStream.setLevel(Deflater.DEFAULT_COMPRESSION);

            String targetZipName = targetZip.getFileName().toString();
            
            try (var paths = Files.walk(sourceDir)) {
                paths.filter(Files::isRegularFile)
                     .filter(file -> !file.getFileName().toString().equals(targetZipName))
                     .forEach(file -> {
                    try {
                        String entryName = sourceDir.relativize(file).toString().replace('\\', '/');
                        zipOutputStream.putNextEntry(new ZipEntry(entryName));
                        try (var in = new BufferedInputStream(Files.newInputStream(file))) {
                            in.transferTo(zipOutputStream);
                        }
                        zipOutputStream.closeEntry();
                    } catch (Exception e) {
                        throw new RuntimeException(e);
                    }
                });
            }
        }
    }
}

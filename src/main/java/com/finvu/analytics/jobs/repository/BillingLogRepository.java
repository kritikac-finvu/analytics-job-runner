package com.finvu.analytics.jobs.repository;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.sql.ResultSet;
import java.sql.ResultSetMetaData;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

@Repository
public class BillingLogRepository {

    private static final Logger log = LoggerFactory.getLogger(BillingLogRepository.class);
    
    @Autowired
    private JdbcTemplate clickHouseJdbcTemplate;

    public List<String> distinctFiuIds(LocalDate start, LocalDate end) {
        String sql = "SELECT DISTINCT fiu_id FROM billing_log " +
                     "WHERE request_event_date >= '" + start + "' " +
                     "AND request_event_date < '" + end + "' ORDER BY fiu_id";

        return clickHouseJdbcTemplate.execute((org.springframework.jdbc.core.ConnectionCallback<List<String>>) con -> {
            try (var stmt = con.createStatement();
                 var rs = stmt.executeQuery(sql)) {
                List<String> ids = new ArrayList<>();
                while (rs.next()) {
                    ids.add(rs.getString(1));
                }
                log.info("Discovered {} FIUs for period {} to {}", ids.size(), start, end);
                return ids;
            }
        });
    }

    public long streamFiuToCsv(String fiuId, LocalDate start, LocalDate end, Path csvPath) {
        String sql = "SELECT * FROM billing_log " +
                     "WHERE request_event_date >= '" + start + "' " +
                     "AND request_event_date < '" + end + "' AND fiu_id = ?";

        Long rows = clickHouseJdbcTemplate.execute((org.springframework.jdbc.core.ConnectionCallback<Long>) con -> {
            try (var ps = con.prepareStatement(sql)) {
                ps.setString(1, fiuId);
                try (var rs = ps.executeQuery()) {
                    return writeCsv(rs, csvPath);
                }
            } catch (Exception e) {
                throw new RuntimeException("Failed to write CSV", e);
            }
        });
        return rows != null ? rows : 0L;
    }

    private long writeCsv(ResultSet rs, Path csvPath) throws Exception {
        Files.createDirectories(csvPath.getParent());

        try (var writer = Files.newBufferedWriter(csvPath, StandardCharsets.UTF_8)) {
            ResultSetMetaData meta = rs.getMetaData();
            int cols = meta.getColumnCount();

            // Write header
            for (int i = 1; i <= cols; i++) {
                if (i > 1) writer.write(',');
                writer.write(escapeCsv(meta.getColumnLabel(i)));
            }
            writer.newLine();

            // Write rows
            long count = 0;
            while (rs.next()) {
                for (int i = 1; i <= cols; i++) {
                    if (i > 1) writer.write(',');
                    writer.write(escapeCsv(rs.getObject(i)));
                }
                writer.newLine();
                count++;
            }
            return count;
        }
    }

    private static String escapeCsv(Object value) {
        if (value == null) return "";
        
        String raw = value instanceof Object[] ? Arrays.toString((Object[]) value)
                   : value instanceof String[] ? Arrays.toString((String[]) value)
                   : value.toString();
        
        boolean quote = raw.indexOf(',') >= 0 || raw.indexOf('"') >= 0 
                     || raw.indexOf('\n') >= 0 || raw.indexOf('\r') >= 0;
        String escaped = raw.replace("\"", "\"\"");
        return quote ? "\"" + escaped + "\"" : escaped;
    }

    public static String buildFiuCsvFileName(String fiuId, YearMonth month) {
        return fiuId + "_" + month + ".csv";
    }

    public static String buildMonthZipFileName(YearMonth month) {
        return "finvu_billing_" + month + ".zip";
    }
}

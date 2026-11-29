package com.portfolio.finance.integration;

import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Resolves unique domain project codes to UUIDs (same DB, no FK — ARCH-08).
 */
@Component
@RequiredArgsConstructor
public class DomainProjectLookup {

    private final JdbcTemplate jdbc;

    public Map<String, UUID> resolveCodes(Collection<String> codes) {
        Map<String, UUID> found = new HashMap<>();
        if (codes == null || codes.isEmpty()) {
            return found;
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String raw : codes) {
            if (raw != null && !raw.isBlank()) {
                unique.add(raw.trim());
            }
        }
        for (String code : unique) {
            List<UUID> ids = jdbc.query(
                    "SELECT id FROM domain.projects WHERE lower(code) = lower(?)",
                    (rs, rowNum) -> (UUID) rs.getObject("id"),
                    code);
            if (!ids.isEmpty()) {
                found.put(normalize(code), ids.getFirst());
            }
        }
        return found;
    }

    public static String normalize(String code) {
        return code.trim().toUpperCase(Locale.ROOT);
    }
}

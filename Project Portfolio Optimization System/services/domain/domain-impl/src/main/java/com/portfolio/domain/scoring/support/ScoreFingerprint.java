package com.portfolio.domain.scoring.support;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;


public final class ScoreFingerprint {

    private ScoreFingerprint() {}

    public static String of(
            UUID modelId,
            int versionNo,
            String missingPolicy,
            UUID projectId,
            Map<String, BigDecimal> weightByCode,
            Map<String, BigDecimal> rawByCode) {
        return HexFormat.of().formatHex(sha256(payload(modelId, versionNo, missingPolicy, projectId, weightByCode, rawByCode)));
    }

    public static String payload(
            UUID modelId,
            int versionNo,
            String missingPolicy,
            UUID projectId,
            Map<String, BigDecimal> weightByCode,
            Map<String, BigDecimal> rawByCode) {
        StringBuilder payload = new StringBuilder();
        payload.append("model=").append(modelId);
        payload.append("|version=").append(versionNo);
        payload.append("|policy=").append(missingPolicy);
        payload.append("|project=").append(projectId);
        appendPairs(payload, "w:", weightByCode);
        appendPairs(payload, "v:", rawByCode);
        return payload.toString();
    }


    static String canonical(BigDecimal value) {
        return value.stripTrailingZeros().toPlainString();
    }

    private static void appendPairs(StringBuilder payload, String prefix, Map<String, BigDecimal> values) {
        List<String> codes = new ArrayList<>(values.keySet());
        codes.sort(Comparator.naturalOrder());
        for (String code : codes) {
            payload.append('|').append(prefix).append(code).append('=').append(canonical(values.get(code)));
        }
    }

    private static byte[] sha256(String payload) {
        try {
            return MessageDigest.getInstance("SHA-256").digest(payload.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}

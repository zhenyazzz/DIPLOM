package com.portfolio.domain.portfolio.support;

import com.fasterxml.jackson.annotation.JsonInclude;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.SerializationFeature;
import tools.jackson.databind.json.JsonMapper;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.Map;

public final class SnapshotCodec {

    private static final ObjectMapper MAPPER = JsonMapper.builder()
            .changeDefaultPropertyInclusion(inclusion -> inclusion.withValueInclusion(JsonInclude.Include.NON_NULL))
            .enable(SerializationFeature.ORDER_MAP_ENTRIES_BY_KEYS)
            .build();

    private SnapshotCodec() {}

    public static JsonNode tree(Map<String, Object> source) {
        return MAPPER.valueToTree(source);
    }

    public static String canonical(Map<String, Object> source) {
        try {
            return MAPPER.writeValueAsString(source);
        } catch (JacksonException ex) {
            throw new IllegalStateException("Cannot serialize run snapshot", ex);
        }
    }

    public static String canonical(JsonNode node) {
        try {
            return MAPPER.writeValueAsString(MAPPER.treeToValue(node, Object.class));
        } catch (JacksonException ex) {
            throw new IllegalStateException("Cannot serialize run snapshot", ex);
        }
    }

    public static byte[] bytes(Map<String, Object> source) {
        return canonical(source).getBytes(StandardCharsets.UTF_8);
    }

    public static String sha256(String canonical) {
        try {
            byte[] hash = MessageDigest.getInstance("SHA-256").digest(canonical.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(hash);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 is not available", ex);
        }
    }
}

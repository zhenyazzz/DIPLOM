package com.portfolio.domain.audit.support;

import java.util.Locale;
import java.util.Map;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

public final class AuditPayloadSanitizer {

    public static final int MAX_STRING_LENGTH = 2000;
    public static final int MAX_PAYLOAD_CHARS = 8000;

    private AuditPayloadSanitizer() {}

    public static ObjectNode sanitize(ObjectNode source) {
        ObjectNode target = JsonNodeFactory.instance.objectNode();
        if (source == null) {
            return target;
        }
        for (Map.Entry<String, JsonNode> entry : source.properties()) {
            copySafe(target, entry.getKey(), entry.getValue());
        }
        return target;
    }

    public static ObjectNode limitSize(ObjectNode sanitized) {
        if (sanitized == null) {
            return omittedPayload();
        }
        if (sanitized.toString().length() <= MAX_PAYLOAD_CHARS) {
            return sanitized;
        }
        return omittedPayload();
    }

    private static ObjectNode omittedPayload() {
        ObjectNode omitted = JsonNodeFactory.instance.objectNode();
        omitted.put("omitted", "payload_exceeds_safe_size");
        return omitted;
    }

    private static void copySafe(ObjectNode target, String key, JsonNode value) {
        if (sensitive(key)) {
            return;
        }
        JsonNode cleaned = clean(value);
        if (cleaned != null) {
            target.set(key, cleaned);
        }
    }

    private static JsonNode clean(JsonNode value) {
        if (value == null || value.isNull()) {
            return value;
        }
        if (value.isObject()) {
            return sanitize((ObjectNode) value);
        }
        if (value.isArray()) {
            ArrayNode array = JsonNodeFactory.instance.arrayNode();
            value.forEach(item -> {
                JsonNode cleaned = clean(item);
                if (cleaned != null) {
                    array.add(cleaned);
                }
            });
            return array;
        }
        if (value.isTextual() && value.asText().length() > MAX_STRING_LENGTH) {
            return JsonNodeFactory.instance.stringNode("[omitted]");
        }
        return value;
    }

    private static boolean sensitive(String key) {
        if (key == null || key.isBlank()) {
            return true;
        }
        String normalized = key.toLowerCase(Locale.ROOT).replace("_", "").replace("-", "");
        if (normalized.contains("password") || normalized.contains("secret")) {
            return true;
        }
        if (normalized.contains("filecontent")
                || normalized.contains("filebytes")
                || normalized.contains("filebody")
                || normalized.contains("filedata")) {
            return true;
        }
        return normalized.equals("token")
                || normalized.equals("refreshtoken")
                || normalized.equals("accesstoken")
                || normalized.equals("apikey")
                || normalized.equals("authorization")
                || normalized.equals("bytes")
                || normalized.equals("rawbytes")
                || normalized.equals("contentbytes")
                || normalized.equals("attachmentcontent")
                || normalized.equals("documentbody")
                || normalized.equals("rawcontent");
    }
}

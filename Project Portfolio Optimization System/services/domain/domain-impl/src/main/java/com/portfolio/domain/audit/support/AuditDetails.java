package com.portfolio.domain.audit.support;

import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

public final class AuditDetails {

    private AuditDetails() {}

    public static String statusChange(String fromStatus, String toStatus, String projectCode, String reason) {
        ObjectNode node = JsonNodeFactory.instance.objectNode();
        node.put("fromStatus", fromStatus);
        node.put("toStatus", toStatus);
        node.put("projectCode", projectCode);
        if (reason != null && !reason.isBlank()) {
            node.put("reason", reason.trim());
        }
        return node.toString();
    }
}

package com.portfolio.domain.portfolio.support;

import tools.jackson.databind.JsonNode;
import com.portfolio.contracts.calc.BinaryItem;
import com.portfolio.contracts.calc.BinaryLink;
import com.portfolio.contracts.calc.OptimizeBinaryRequest;
import com.portfolio.domain.portfolio.support.RunVerifier.CandidateView;
import com.portfolio.domain.portfolio.support.RunVerifier.LinkView;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class SnapshotRequests {

    private SnapshotRequests() {}

    public static OptimizeBinaryRequest toCalc(JsonNode snapshot) {
        OptimizeBinaryRequest.Builder builder = OptimizeBinaryRequest.newBuilder()
                .setBudget(required(snapshot, "totalBudget"));
        Integer maxProjects = maxProjects(snapshot);
        if (maxProjects != null) {
            builder.setMaxProjects(maxProjects);
        }
        for (JsonNode candidate : array(snapshot, "candidates")) {
            String flag = required(candidate, "selectionFlag");
            if (SelectionFlags.FORBIDDEN.equals(flag)) {
                continue;
            }
            builder.addItems(BinaryItem.newBuilder()
                    .setId(required(candidate, "projectId"))
                    .setScore(required(candidate, "score"))
                    .setCost(required(candidate, "cost"))
                    .setMandatory(SelectionFlags.MANDATORY.equals(flag))
                    .setForbidden(false)
                    .build());
        }
        for (JsonNode link : array(snapshot, "links")) {
            builder.addLinks(BinaryLink.newBuilder()
                    .setFromId(required(link, "fromProjectId"))
                    .setToId(required(link, "toProjectId"))
                    .setLinkType(required(link, "linkType"))
                    .build());
        }
        return builder.build();
    }

    public static BigDecimal budget(JsonNode snapshot) {
        return new BigDecimal(required(snapshot, "totalBudget"));
    }

    public static Integer maxProjects(JsonNode snapshot) {
        JsonNode node = snapshot.get("maxProjects");
        if (node == null || node.isNull()) {
            return null;
        }
        return node.intValue();
    }

    public static List<CandidateView> candidates(JsonNode snapshot) {
        List<CandidateView> rows = new ArrayList<>();
        for (JsonNode candidate : array(snapshot, "candidates")) {
            BigDecimal score = candidate.hasNonNull("score")
                    ? new BigDecimal(candidate.get("score").asText())
                    : BigDecimal.ZERO;
            rows.add(new CandidateView(
                    UUID.fromString(required(candidate, "projectId")),
                    required(candidate, "selectionFlag"),
                    score,
                    new BigDecimal(required(candidate, "cost"))));
        }
        return rows;
    }

    public static List<LinkView> links(JsonNode snapshot) {
        List<LinkView> rows = new ArrayList<>();
        for (JsonNode link : array(snapshot, "links")) {
            rows.add(new LinkView(
                    UUID.fromString(required(link, "fromProjectId")),
                    UUID.fromString(required(link, "toProjectId")),
                    required(link, "linkType")));
        }
        return rows;
    }

    private static List<JsonNode> array(JsonNode node, String field) {
        JsonNode value = node.get(field);
        List<JsonNode> rows = new ArrayList<>();
        if (value != null && value.isArray()) {
            value.forEach(rows::add);
        }
        return rows;
    }

    private static String required(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull() || value.asText().isBlank()) {
            throw new IllegalArgumentException(field + " is required");
        }
        return value.asText();
    }
}

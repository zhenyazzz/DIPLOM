package com.portfolio.gateway.graphql;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.file.Files;
import java.nio.file.Path;
import org.junit.jupiter.api.Test;

class ProjectCardStatusReasonTaskTest {

    @Test
    void projectCardDeclaresNullableStatusReason() throws Exception {
        Path schemaPath = resolvePortfolioSchema();
        assertThat(Files.exists(schemaPath)).isTrue();
        String schema = Files.readString(schemaPath);
        String projectCard = projectCardTypeBlock(schema);
        assertThat(projectCard).containsPattern("(?m)^\\s*statusReason\\s*:\\s*String\\s*$");
    }

    private static String projectCardTypeBlock(String schema) {
        int typeAt = schema.indexOf("type ProjectCard");
        assertThat(typeAt).isGreaterThanOrEqualTo(0);
        int open = schema.indexOf('{', typeAt);
        int close = schema.indexOf('}', open);
        assertThat(open).isGreaterThan(typeAt);
        assertThat(close).isGreaterThan(open);
        return schema.substring(open + 1, close);
    }

    private static Path resolvePortfolioSchema() {
        Path moduleRelative = Path.of("src/main/resources/graphql/portfolio.graphqls");
        if (Files.exists(moduleRelative)) {
            return moduleRelative;
        }
        return Path.of("services/gateway/src/main/resources/graphql/portfolio.graphqls");
    }
}

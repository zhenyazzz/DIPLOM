package com.portfolio.gateway.catalog;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.lang.reflect.Modifier;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.stream.Stream;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Profile;

class DomainPersistencePathTaskTest {

    @Test
    void inMemoryStubMustNotBeMainProductionSourceOfTruth() throws Exception {
        Path stubInMain = resolveStubMainSource();
        assertThat(Files.exists(stubInMain))
                .as("StubDomainProjectCatalog must stay under src/test as mock-only; production path is gRPC/Domain")
                .isFalse();

        Path stubInTest = resolveStubTestSource();
        assertThat(Files.exists(stubInTest) || Files.exists(stubInMain))
                .as("StubDomainProjectCatalog mock must remain available for the test profile")
                .isTrue();
    }

    @Test
    void productionMustShipNonStubDomainProjectCatalogImplementation() throws Exception {
        List<Path> productionImpls = findProductionCatalogImplementations();

        assertThat(productionImpls)
                .as("Outside test profile, DomainProjectCatalog must be backed by a non-stub adapter to Domain Service")
                .isNotEmpty();
    }

    @Test
    void stubCatalogIfPresentMustBeTestProfileOnly() throws Exception {
        Path stubInMain = resolveStubMainSource();
        Path stubInTest = resolveStubTestSource();
        if (!Files.exists(stubInMain) && Files.exists(stubInTest)) {
            return;
        }

        Class<?> stubClass = Class.forName("com.portfolio.gateway.catalog.stub.StubDomainProjectCatalog");
        Profile profile = stubClass.getAnnotation(Profile.class);
        assertThat(profile)
                .as("StubDomainProjectCatalog must be @Profile(\"test\") so default profile uses Domain Service")
                .isNotNull();
        assertThat(profile.value()).contains("test");
    }

    @Test
    void domainProjectCatalogPortRemainsTheGatewayBoundary() throws Exception {
        Class<?> port = Class.forName("com.portfolio.gateway.catalog.port.DomainProjectCatalog");
        assertThat(port.isInterface() || Modifier.isAbstract(port.getModifiers())).isTrue();
    }

    private static List<Path> findProductionCatalogImplementations() throws IOException {
        List<Path> roots = new ArrayList<>();
        Path direct = Path.of("src/main/java/com/portfolio/gateway/catalog");
        Path nested = Path.of("services/gateway/src/main/java/com/portfolio/gateway/catalog");
        if (Files.isDirectory(direct)) {
            roots.add(direct);
        }
        if (Files.isDirectory(nested)) {
            roots.add(nested);
        }

        List<Path> found = new ArrayList<>();
        for (Path root : roots) {
            try (Stream<Path> walk = Files.walk(root)) {
                walk.filter(Files::isRegularFile)
                        .filter(path -> path.getFileName().toString().endsWith(".java"))
                        .filter(path -> {
                            String name = path.getFileName().toString();
                            return name.contains("DomainProjectCatalog")
                                    && !name.equals("DomainProjectCatalog.java")
                                    && !name.startsWith("Stub");
                        })
                        .forEach(found::add);
            }
        }
        return found;
    }

    private static Path resolveStubMainSource() {
        Path direct = Path.of("src/main/java/com/portfolio/gateway/catalog/stub/StubDomainProjectCatalog.java");
        if (Files.exists(direct)) {
            return direct;
        }
        return Path.of(
                "services/gateway/src/main/java/com/portfolio/gateway/catalog/stub/StubDomainProjectCatalog.java");
    }

    private static Path resolveStubTestSource() {
        Path direct = Path.of("src/test/java/com/portfolio/gateway/catalog/stub/StubDomainProjectCatalog.java");
        if (Files.exists(direct)) {
            return direct;
        }
        return Path.of(
                "services/gateway/src/test/java/com/portfolio/gateway/catalog/stub/StubDomainProjectCatalog.java");
    }
}

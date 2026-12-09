package com.portfolio.gateway.graphql;

import com.portfolio.common.security.jwt.AccessTokenClaims;
import com.portfolio.common.security.jwt.AccessTokenVerifier;
import com.portfolio.gateway.security.IdentitySessionClient;
import graphql.ExecutionInput;
import graphql.ExecutionResult;
import graphql.ExecutionResultImpl;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import graphql.language.Document;
import graphql.language.Field;
import graphql.language.FragmentDefinition;
import graphql.language.FragmentSpread;
import graphql.language.InlineFragment;
import graphql.language.OperationDefinition;
import graphql.language.Selection;
import graphql.language.SelectionSet;
import graphql.parser.InvalidSyntaxException;
import graphql.parser.Parser;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.graphql.server.WebGraphQlInterceptor;
import org.springframework.graphql.server.WebGraphQlRequest;
import org.springframework.graphql.server.WebGraphQlResponse;
import org.springframework.graphql.support.DefaultExecutionGraphQlResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.stereotype.Component;
import reactor.core.publisher.Mono;

@Component
@RequiredArgsConstructor
public class GraphqlSecurityInterceptor implements WebGraphQlInterceptor {

    private final AccessTokenVerifier accessTokenVerifier;
    private final IdentitySessionClient identitySessionClient;

    @Override
    public Mono<WebGraphQlResponse> intercept(WebGraphQlRequest request, Chain chain) {
        List<String> rootFields;
        try {
            rootFields = rootFields(request);
        } catch (InvalidSyntaxException | IllegalArgumentException ex) {
            return Mono.just(errorResponse(
                    request,
                    "BAD_REQUEST",
                    "Invalid or empty GraphQL document. Send JSON: {\"query\":\"...\"}"));
        }

        boolean needsAuth = rootFields.stream().anyMatch(GraphqlOperationAccess::requiresAuthentication);
        if (!needsAuth) {
            return chain.next(request);
        }

        String rawToken = bearerToken(request);
        if (rawToken == null) {
            return Mono.just(errorResponse(request, "UNAUTHORIZED", "Authentication required"));
        }

        AccessTokenClaims claims;
        try {
            claims = accessTokenVerifier.verify(rawToken);
        } catch (IllegalArgumentException ex) {
            return Mono.just(errorResponse(request, "UNAUTHORIZED", "Invalid or expired access token"));
        }

        if (claims.jti() == null || claims.jti().isBlank()) {
            return Mono.just(errorResponse(request, "UNAUTHORIZED", "Access token has no jti"));
        }

        if (!identitySessionClient.isSessionActive(rawToken)) {
            return Mono.just(errorResponse(request, "UNAUTHORIZED", "Access session is not active"));
        }

        String role = claims.role();
        for (String field : rootFields) {
            if (!GraphqlOperationAccess.isAllowed(field, role)) {
                return Mono.just(errorResponse(
                        request,
                        "FORBIDDEN",
                        "Role " + role + " is not allowed to perform " + field));
            }
        }

        request.configureExecutionInput((executionInput, builder) -> builder
                .graphQLContext(context -> {
                    context.put(AccessTokenClaims.class, claims);
                    context.put("accessTokenClaims", claims);
                    context.put("accessToken", rawToken);
                })
                .build());
        return chain.next(request);
    }

    private static String bearerToken(WebGraphQlRequest request) {
        String header = request.getHeaders().getFirst(HttpHeaders.AUTHORIZATION);
        if (header == null || header.isBlank()) {
            return null;
        }
        String value = header.trim();
        if (value.length() < 8 || !value.regionMatches(true, 0, "Bearer ", 0, 7)) {
            return null;
        }
        String token = value.substring(7).trim();
        return token.isEmpty() ? null : token;
    }

    private static List<String> rootFields(WebGraphQlRequest request) {
        String raw = request.getDocument();
        if (raw == null || raw.isBlank()) {
            throw new IllegalArgumentException("empty GraphQL document");
        }
        Document document = new Parser().parseDocument(raw);
        OperationDefinition operation = selectOperation(document, request.getOperationName());
        if (operation == null || operation.getSelectionSet() == null) {
            return List.of();
        }
        Map<String, FragmentDefinition> fragments = new HashMap<>();
        document.getDefinitions().stream()
                .filter(FragmentDefinition.class::isInstance)
                .map(FragmentDefinition.class::cast)
                .forEach(fragment -> fragments.putIfAbsent(fragment.getName(), fragment));
        List<String> fields = new ArrayList<>();
        collectRootFields(operation.getSelectionSet(), fragments, fields, new HashSet<>());
        return fields;
    }

    private static void collectRootFields(
            SelectionSet selectionSet,
            Map<String, FragmentDefinition> fragments,
            List<String> fields,
            Set<String> visitedFragments) {
        if (selectionSet == null) {
            return;
        }
        for (Selection<?> selection : selectionSet.getSelections()) {
            if (selection instanceof Field field) {
                fields.add(field.getName());
            } else if (selection instanceof InlineFragment inlineFragment) {
                collectRootFields(inlineFragment.getSelectionSet(), fragments, fields, visitedFragments);
            } else if (selection instanceof FragmentSpread fragmentSpread) {
                String name = fragmentSpread.getName();
                if (name == null || !visitedFragments.add(name)) {
                    continue;
                }
                FragmentDefinition definition = fragments.get(name);
                if (definition != null) {
                    collectRootFields(definition.getSelectionSet(), fragments, fields, visitedFragments);
                }
            }
        }
    }

    private static OperationDefinition selectOperation(Document document, String operationName) {
        List<OperationDefinition> operations = document.getDefinitions().stream()
                .filter(OperationDefinition.class::isInstance)
                .map(OperationDefinition.class::cast)
                .toList();
        if (operations.isEmpty()) {
            return null;
        }
        if (operationName == null || operationName.isBlank()) {
            return operations.getFirst();
        }
        return operations.stream()
                .filter(op -> operationName.equals(op.getName()))
                .findFirst()
                .orElse(null);
    }

    private static WebGraphQlResponse errorResponse(WebGraphQlRequest request, String code, String message) {
        ErrorType errorType =
                switch (code) {
                    case "FORBIDDEN" -> ErrorType.FORBIDDEN;
                    case "BAD_REQUEST" -> ErrorType.BAD_REQUEST;
                    default -> ErrorType.UNAUTHORIZED;
                };
        GraphQLError error = GraphqlErrorBuilder.newError()
                .errorType(errorType)
                .message(message)
                .extensions(Map.of("code", code))
                .build();
        ExecutionResult result = ExecutionResultImpl.newExecutionResult()
                .addError(error)
                .build();
        String query = request.getDocument();
        if (query == null || query.isBlank()) {
            query = "{ __typename }";
        }
        ExecutionInput.Builder inputBuilder = ExecutionInput.newExecutionInput().query(query);
        if (request.getOperationName() != null) {
            inputBuilder.operationName(request.getOperationName());
        }
        return new WebGraphQlResponse(new DefaultExecutionGraphQlResponse(inputBuilder.build(), result));
    }
}

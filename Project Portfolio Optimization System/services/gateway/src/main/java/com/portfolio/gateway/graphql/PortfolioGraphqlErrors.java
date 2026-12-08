package com.portfolio.gateway.graphql;

import com.portfolio.gateway.catalog.exception.CatalogValidationException;
import com.portfolio.gateway.catalog.exception.ConflictException;
import com.portfolio.gateway.catalog.exception.IllegalStatusTransitionException;
import com.portfolio.gateway.catalog.exception.InvalidProjectIdException;
import com.portfolio.gateway.catalog.exception.ProjectNotFoundException;
import com.portfolio.gateway.catalog.exception.UpstreamUnavailableException;
import graphql.GraphQLError;
import graphql.GraphqlErrorBuilder;
import java.util.Map;
import org.springframework.graphql.data.method.annotation.GraphQlExceptionHandler;
import org.springframework.graphql.execution.ErrorType;
import org.springframework.web.bind.annotation.ControllerAdvice;

@ControllerAdvice
public class PortfolioGraphqlErrors {

    @GraphQlExceptionHandler
    public GraphQLError notFound(ProjectNotFoundException ex) {
        return GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(ErrorType.NOT_FOUND)
                .extensions(Map.of("code", "NOT_FOUND"))
                .build();
    }

    @GraphQlExceptionHandler
    public GraphQLError badId(InvalidProjectIdException ex) {
        return GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(ErrorType.BAD_REQUEST)
                .extensions(Map.of("code", "BAD_REQUEST"))
                .build();
    }

    @GraphQlExceptionHandler
    public GraphQLError illegalTransition(IllegalStatusTransitionException ex) {
        return GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(ErrorType.BAD_REQUEST)
                .extensions(Map.of("code", "ILLEGAL_STATUS_TRANSITION"))
                .build();
    }

    @GraphQlExceptionHandler
    public GraphQLError conflict(ConflictException ex) {
        return GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(ErrorType.BAD_REQUEST)
                .extensions(Map.of("code", "DUPLICATE_CODE"))
                .build();
    }

    @GraphQlExceptionHandler
    public GraphQLError invalid(CatalogValidationException ex) {
        String raw = ex.getMessage() == null ? "" : ex.getMessage();
        int colon = raw.indexOf(':');
        String code = colon > 0 ? raw.substring(0, colon).trim() : "BAD_REQUEST";
        String message = colon >= 0 ? raw.substring(colon + 1).trim() : raw;
        if (message.isBlank()) {
            message = "Request rejected";
        }
        if (code.isBlank() || !code.matches("[A-Z][A-Z0-9_]*")) {
            code = "BAD_REQUEST";
        }
        ErrorType type = "INTERNAL_ERROR".equals(code) ? ErrorType.INTERNAL_ERROR : ErrorType.BAD_REQUEST;
        return GraphqlErrorBuilder.newError()
                .message(message)
                .errorType(type)
                .extensions(Map.of("code", code))
                .build();
    }

    @GraphQlExceptionHandler
    public GraphQLError upstream(UpstreamUnavailableException ex) {
        return GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(ErrorType.INTERNAL_ERROR)
                .extensions(Map.of("code", ex.getCode()))
                .build();
    }

    @GraphQlExceptionHandler
    public GraphQLError security(GraphqlSecurityException ex) {
        ErrorType type = "FORBIDDEN".equals(ex.getCode()) ? ErrorType.FORBIDDEN : ErrorType.UNAUTHORIZED;
        return GraphqlErrorBuilder.newError()
                .message(ex.getMessage())
                .errorType(type)
                .extensions(Map.of("code", ex.getCode()))
                .build();
    }

    @GraphQlExceptionHandler
    public GraphQLError unexpected(Throwable ex) {
        if (ex instanceof GraphqlSecurityException security) {
            return security(security);
        }
        return GraphqlErrorBuilder.newError()
                .message("Unexpected server error")
                .errorType(ErrorType.INTERNAL_ERROR)
                .extensions(Map.of("code", "INTERNAL_ERROR"))
                .build();
    }
}

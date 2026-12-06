package com.portfolio.common.security.trace;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.web.filter.OncePerRequestFilter;

@Order(Ordered.HIGHEST_PRECEDENCE + 20)
public class CorrelationIdFilter extends OncePerRequestFilter {

    @Override
    protected void doFilterInternal(
            HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        try {
            String incoming = firstNonBlank(
                    request.getHeader(TraceContext.HEADER_TRACE_ID),
                    request.getHeader(TraceContext.HEADER_CORRELATION_ID));
            if (incoming == null) {
                TraceContext.ensure();
            } else {
                TraceContext.install(incoming);
            }
            String traceId = TraceContext.ensure();
            response.setHeader(TraceContext.HEADER_TRACE_ID, traceId);
            response.setHeader(TraceContext.HEADER_CORRELATION_ID, traceId);
            filterChain.doFilter(request, response);
        } finally {
            TraceContext.clear();
        }
    }

    private static String firstNonBlank(String first, String second) {
        if (first != null && !first.isBlank()) {
            return first.trim();
        }
        if (second != null && !second.isBlank()) {
            return second.trim();
        }
        return null;
    }
}

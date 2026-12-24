package com.selassies.table.config;

import io.restassured.filter.Filter;
import io.restassured.filter.FilterContext;
import io.restassured.response.Response;
import io.restassured.specification.FilterableRequestSpecification;
import io.restassured.specification.FilterableResponseSpecification;

public final class SanitizedAllureExchangeFilter implements Filter {

    @Override
    public Response filter(
            FilterableRequestSpecification request,
            FilterableResponseSpecification responseSpecification,
            FilterContext context) {
        Response response = context.next(request, responseSpecification);
        String requestBody = request.getBody() == null ? "" : request.getBody().toString();
        String responseBody = response.asString();
        String exchange = """
                Request: %s %s
                Request Content-Type: %s
                Request body:
                %s

                Response status: %s
                Response Content-Type: %s
                Response Location: %s
                Response body:
                %s
                """.formatted(
                request.getMethod(),
                request.getURI(),
                request.getContentType(),
                sanitize(requestBody),
                response.getStatusLine(),
                response.getContentType(),
                response.getHeader("Location"),
                sanitize(responseBody));

        SanitizedExchangeRecorder.record(exchange);
        return response;
    }

    private static String sanitize(String body) {
        return body.replaceAll(
                        "(?i)(\"(?:guestName|phone|email)\"\\s*:\\s*\")[^\"]*(\")",
                        "$1[REDACTED]$2")
                .replaceAll("(?i)(Authorization\\s*:\\s*)[^\\r\\n]+", "$1[REDACTED]");
    }
}

package com.selassies.table.tests;

import io.restassured.response.Response;

import java.util.Arrays;
import java.util.Map;

import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertTrue;

final class ApiAssertions {

    private ApiAssertions() {
    }

    static void assertErrorResponse(
            Response response, int expectedStatus, String... expectedFields) {
        response.then()
                .statusCode(expectedStatus)
                .contentType("application/json")
                .body("timestamp", notNullValue())
                .body("status", equalTo(expectedStatus))
                .body("error", not(emptyString()))
                .body("message", not(emptyString()))
                .body("fields", notNullValue());

        if (expectedFields.length > 0) {
            Map<String, Object> fields = response.jsonPath().getMap("fields");
            assertTrue(fields.keySet().containsAll(Arrays.asList(expectedFields)),
                    "Expected error fields " + Arrays.toString(expectedFields));
        }
    }
}

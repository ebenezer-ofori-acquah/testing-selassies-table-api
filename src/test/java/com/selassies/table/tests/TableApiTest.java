package com.selassies.table.tests;

import io.restassured.RestAssured;
import io.restassured.response.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import com.selassies.table.config.TestConfig;
import com.selassies.table.data.TableTestData;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.notNullValue;

class TableApiTest {

    private final List<Long> createdTableIds = new ArrayList<>();

    @BeforeAll
    static void configureRestAssured() {
        RestAssured.baseURI = TestConfig.apiBaseUrl();
    }

    @AfterEach
    void cleanUpCreatedTables() {
        createdTableIds.forEach(tableId ->
                given()
                        .when()
                        .delete("/api/tables/{id}", tableId)
                        .then()
                        .statusCode(anyOf(is(204), is(404))));
        createdTableIds.clear();
    }

    @Test
    void createsAndReadsTable() {
        String label = uniqueLabel();
        Response created = createTable(label, 4, "Patio");
        long tableId = created.jsonPath().getLong("id");
        createdTableIds.add(tableId);

        created.then()
                .statusCode(201)
                .header("Location", notNullValue())
                .body("id", equalTo((int) tableId))
                .body("label", equalTo(label))
                .body("seats", equalTo(4))
                .body("area", equalTo("Patio"));

        given()
                .when()
                .get("/api/tables/{id}", tableId)
                .then()
                .statusCode(200)
                .body("id", equalTo((int) tableId))
                .body("label", equalTo(label));
    }

    @Test
    void updatesTable() {
        long tableId = createTable(uniqueLabel(), 4, "Patio")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        createdTableIds.add(tableId);

        String updatedLabel = uniqueLabel();
        given()
                .contentType("application/json")
                .body(TableTestData.validTable(updatedLabel, 6, "Main Hall"))
                .when()
                .put("/api/tables/{id}", tableId)
                .then()
                .statusCode(200)
                .body("id", equalTo((int) tableId))
                .body("label", equalTo(updatedLabel))
                .body("seats", equalTo(6))
                .body("area", equalTo("Main Hall"));
    }

    @Test
    void retiresTable() {
        long tableId = createTable(uniqueLabel(), 4, "Patio")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        createdTableIds.add(tableId);

        given()
                .when()
                .delete("/api/tables/{id}", tableId)
                .then()
                .statusCode(204);

        given()
                .when()
                .get("/api/tables/{id}", tableId)
                .then()
                .statusCode(404);
    }

    private static Response createTable(String label, int seats, String area) {
        return given()
                .contentType("application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(TableTestData.validTable(label, seats, area))
                .when()
                .post("/api/tables");
    }

    private static String uniqueLabel() {
        return "API Test Table " + UUID.randomUUID();
    }
}

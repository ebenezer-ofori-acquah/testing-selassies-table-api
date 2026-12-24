package com.selassies.table.tests;

import com.selassies.table.config.TestConfig;
import com.selassies.table.data.TableTestData;
import io.restassured.RestAssured;
import io.restassured.response.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

class TableApiTest {

    private final List<Long> createdTableIds = new ArrayList<>();
    private final List<Long> createdReservationIds = new ArrayList<>();

    @BeforeAll
    static void configureRestAssured() {
        RestAssured.baseURI = TestConfig.apiBaseUrl();
    }

    @AfterEach
    void cleanUpCreatedResources() {
        createdReservationIds.forEach(reservationId ->
                given()
                        .when()
                        .delete("/api/reservations/{id}", reservationId)
                        .then()
                        .statusCode(anyOf(is(204), is(404))));
        createdReservationIds.clear();

        createdTableIds.forEach(tableId ->
                given()
                        .when()
                        .delete("/api/tables/{id}", tableId)
                        .then()
                        .statusCode(anyOf(is(204), is(404))));
        createdTableIds.clear();
    }

    @Test
    void listsActiveTablesIncludingTheTableCreatedForTheTest() {
        String label = uniqueLabel();
        long tableId = createAndTrackTable(label, 4, "Patio");

        given()
                .when()
                .get("/api/tables")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", hasItem((int) tableId))
                .body("label", hasItem(label));
    }

    @Test
    void createsAndReadsTable() {
        String label = uniqueLabel();
        Response created = createTable(label, 4, "Patio", uniqueKey());
        long tableId = created.jsonPath().getLong("id");
        createdTableIds.add(tableId);

        created.then()
                .statusCode(201)
                .contentType("application/json")
                .header("Location", equalTo(RestAssured.baseURI + "/api/tables/" + tableId))
                .body("id", equalTo((int) tableId))
                .body("label", equalTo(label))
                .body("seats", equalTo(4))
                .body("area", equalTo("Patio"));

        given()
                .when()
                .get("/api/tables/{id}", tableId)
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", equalTo((int) tableId))
                .body("label", equalTo(label))
                .body("seats", equalTo(4))
                .body("area", equalTo("Patio"));
    }

    @Test
    void rejectsAnUnknownTableIdWithTheErrorContract() {
        assertErrorResponse(
                given().when().get("/api/tables/{id}", Long.MAX_VALUE),
                404,
                null);
    }

    @Test
    void rejectsANonNumericTableIdWithTheErrorContract() {
        assertErrorResponse(
                given().when().get("/api/tables/{id}", "not-a-number"),
                400,
                "id");
    }

    @Test
    void replaysTableCreationForTheSameKeyAndBodyWithoutCreatingADuplicate() {
        String label = uniqueLabel();
        String key = uniqueKey();
        String body = TableTestData.validTable(label, 4, "Patio");

        Response first = postTable(body, key);
        long tableId = first.jsonPath().getLong("id");
        createdTableIds.add(tableId);
        Response retry = postTable(body, key);

        first.then().statusCode(201).contentType("application/json");
        retry.then()
                .statusCode(201)
                .contentType("application/json")
                .body("id", equalTo((int) tableId));
        org.junit.jupiter.api.Assertions.assertEquals(first.asString(), retry.asString());
        org.junit.jupiter.api.Assertions.assertEquals(first.header("Location"), retry.header("Location"));

        List<Integer> matchingIds = given()
                .when()
                .get("/api/tables")
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getList("findAll { it.label == '" + label + "' }.id", Integer.class);
        org.junit.jupiter.api.Assertions.assertEquals(List.of((int) tableId), matchingIds);
    }

    @Test
    void rejectsReusingATableKeyWithADifferentBody() {
        String key = uniqueKey();
        Response created = createTable(uniqueLabel(), 4, "Patio", key);
        createdTableIds.add(created.jsonPath().getLong("id"));

        assertErrorResponse(
                postTable(TableTestData.validTable(uniqueLabel(), 5, "Main Hall"), key),
                409,
                null);
    }

    @Test
    void rejectsInvalidTableDataWithFieldErrors() {
        assertErrorResponse(
                postTable("{\"label\":\" \",\"seats\":0,\"area\":\"Patio\"}", uniqueKey()),
                400,
                "label");
    }

    @Test
    void requiresAnIdempotencyKeyWhenCreatingATable() {
        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(TableTestData.validTable(uniqueLabel(), 4, "Patio"))
                        .when()
                        .post("/api/tables"),
                400,
                "Idempotency-Key");
    }

    @Test
    void rejectsAnInvalidTableUpdateWithFieldErrors() {
        long tableId = createAndTrackTable(uniqueLabel(), 4, "Patio");

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body("{\"label\":\"Updated\",\"seats\":0,\"area\":\"Patio\"}")
                        .when()
                        .put("/api/tables/{id}", tableId),
                400,
                "seats");
    }

    @Test
    void updatesTable() {
        long tableId = createAndTrackTable(uniqueLabel(), 4, "Patio");
        String updatedLabel = uniqueLabel();

        given()
                .contentType("application/json")
                .body(TableTestData.validTable(updatedLabel, 6, "Main Hall"))
                .when()
                .put("/api/tables/{id}", tableId)
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", equalTo((int) tableId))
                .body("label", equalTo(updatedLabel))
                .body("seats", equalTo(6))
                .body("area", equalTo("Main Hall"));
    }

    @Test
    void rejectsUpdatingAnUnknownTableWithTheErrorContract() {
        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(TableTestData.validTable(uniqueLabel(), 4, "Patio"))
                        .when()
                        .put("/api/tables/{id}", Long.MAX_VALUE),
                404,
                null);
    }

    @Test
    void rejectsReducingCapacityBelowAnActiveReservation() {
        long tableId = createAndTrackTable(uniqueLabel(), 4, "Patio");
        long reservationId = createReservation(tableId, 4);
        createdReservationIds.add(reservationId);

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(TableTestData.validTable(uniqueLabel(), 3, "Patio"))
                        .when()
                        .put("/api/tables/{id}", tableId),
                409,
                null);

        given()
                .when()
                .get("/api/tables/{id}", tableId)
                .then()
                .statusCode(200)
                .body("seats", equalTo(4));
    }

    @Test
    void retiresTableAndHidesItFromSubsequentReads() {
        long tableId = createAndTrackTable(uniqueLabel(), 4, "Patio");

        given()
                .when()
                .delete("/api/tables/{id}", tableId)
                .then()
                .statusCode(204)
                .body(emptyString());

        assertErrorResponse(
                given().when().get("/api/tables/{id}", tableId),
                404,
                null);
    }

    @Test
    void rejectsDeletingAnUnknownTableWithTheErrorContract() {
        assertErrorResponse(
                given().when().delete("/api/tables/{id}", Long.MAX_VALUE),
                404,
                null);
    }

    @Test
    void rejectsDeletingWithANonNumericTableIdWithTheErrorContract() {
        assertErrorResponse(
                given().when().delete("/api/tables/{id}", "not-a-number"),
                400,
                "id");
    }

    private long createAndTrackTable(String label, int seats, String area) {
        Response response = createTable(label, seats, area, uniqueKey());
        long tableId = response.then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        createdTableIds.add(tableId);
        return tableId;
    }

    private long createReservation(long tableId, int partySize) {
        String requestBody = """
                {"tableId":%d,"date":"%s","time":"18:30:00","partySize":%d,
                 "guestName":"API Test Guest","phone":"0244000111"}
                """.formatted(tableId, LocalDate.now().plusDays(3), partySize);

        return given()
                .contentType("application/json")
                .header("Idempotency-Key", uniqueKey())
                .body(requestBody)
                .when()
                .post("/api/reservations")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
    }

    private static Response createTable(String label, int seats, String area, String key) {
        return postTable(TableTestData.validTable(label, seats, area), key);
    }

    private static Response postTable(String body, String key) {
        return given()
                .contentType("application/json")
                .header("Idempotency-Key", key)
                .body(body)
                .when()
                .post("/api/tables");
    }

    private static void assertErrorResponse(Response response, int expectedStatus, String expectedField) {
        response.then()
                .statusCode(expectedStatus)
                .contentType("application/json")
                .body("timestamp", notNullValue())
                .body("status", equalTo(expectedStatus))
                .body("error", not(emptyString()))
                .body("message", not(emptyString()))
                .body("fields", notNullValue());

        if (expectedField != null) {
            response.then().body("fields." + expectedField, notNullValue());
        }
    }

    private static String uniqueLabel() {
        return "API Test Table " + UUID.randomUUID();
    }

    private static String uniqueKey() {
        return UUID.randomUUID().toString();
    }
}

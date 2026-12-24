package com.selassies.table.tests;

import com.selassies.table.config.SanitizedAllureAttachmentExtension;
import com.selassies.table.data.TableRequestBody;
import io.restassured.response.Response;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.util.List;
import java.util.UUID;

import static com.selassies.table.tests.ApiAssertions.assertErrorResponse;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;

@ExtendWith(SanitizedAllureAttachmentExtension.class)
class TableApiTest extends ApiTestSupport {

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
        trackTable(tableId);

        created.then()
                .statusCode(201)
                .contentType("application/json")
                .header("Location", endsWith("/api/tables/" + tableId))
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
                404);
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
        String body = TableRequestBody.validTable(label, 4, "Patio");

        Response first = postTable(body, key);
        long tableId = first.jsonPath().getLong("id");
        trackTable(tableId);
        Response retry = postTable(body, key);

        first.then()
                .statusCode(201)
                .contentType("application/json")
                .body("id", equalTo((int) tableId))
                .body("label", equalTo(label))
                .body("seats", equalTo(4))
                .body("area", equalTo("Patio"));
        retry.then()
                .statusCode(201)
                .contentType("application/json")
                .body("id", equalTo((int) tableId));
        retry.then()
                .body("label", equalTo(label))
                .body("seats", equalTo(4))
                .body("area", equalTo("Patio"));
        assertEquals(first.jsonPath().getLong("id"), retry.jsonPath().getLong("id"));
        assertEquals(first.header("Location"), retry.header("Location"));

        List<Integer> matchingIds = given()
                .when()
                .get("/api/tables")
                .then()
                .statusCode(200)
                .extract()
                .jsonPath()
                .getList("findAll { it.label == '" + label + "' }.id", Integer.class);
        assertEquals(List.of((int) tableId), matchingIds);
    }

    @Test
    void rejectsReusingATableKeyWithADifferentBody() {
        String key = uniqueKey();
        Response created = createTable(uniqueLabel(), 4, "Patio", key);
        trackTable(created.jsonPath().getLong("id"));

        assertErrorResponse(
                postTable(TableRequestBody.validTable(uniqueLabel(), 5, "Main Hall"), key),
                409);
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
                        .body(TableRequestBody.validTable(uniqueLabel(), 4, "Patio"))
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
                .body(TableRequestBody.validTable(updatedLabel, 6, "Main Hall"))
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
                        .body(TableRequestBody.validTable(uniqueLabel(), 4, "Patio"))
                        .when()
                        .put("/api/tables/{id}", Long.MAX_VALUE),
                404);
    }

    @Test
    void rejectsReducingCapacityBelowAnActiveReservation() {
        long tableId = createAndTrackTable(uniqueLabel(), 4, "Patio");
        createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 4);

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(TableRequestBody.validTable(uniqueLabel(), 3, "Patio"))
                        .when()
                        .put("/api/tables/{id}", tableId),
                409);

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
                404);
    }

    @Test
    void rejectsDeletingAnUnknownTableWithTheErrorContract() {
        assertErrorResponse(
                given().when().delete("/api/tables/{id}", Long.MAX_VALUE),
                404);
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
        return trackTable(tableId);
    }

    private static Response createTable(String label, int seats, String area, String key) {
        return postTable(TableRequestBody.validTable(label, seats, area), key);
    }

    private static Response postTable(String body, String key) {
        return given()
                .contentType("application/json")
                .header("Idempotency-Key", key)
                .body(body)
                .when()
                .post("/api/tables");
    }

    private static String uniqueLabel() {
        return "API Test Table " + UUID.randomUUID();
    }
}

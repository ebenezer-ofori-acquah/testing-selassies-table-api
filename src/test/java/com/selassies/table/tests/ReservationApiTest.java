package com.selassies.table.tests;

import com.selassies.table.config.SanitizedAllureAttachmentExtension;
import com.selassies.table.data.ReservationRequestBody;
import com.selassies.table.data.TableRequestBody;
import io.restassured.response.Response;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.util.Map;
import java.util.UUID;

import static com.selassies.table.tests.ApiAssertions.assertErrorResponse;
import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(SanitizedAllureAttachmentExtension.class)
class ReservationApiTest extends ApiTestSupport {

    @Test
    void listsActiveReservationsIncludingTheReservationCreatedForTheTest() {
        long tableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        long reservationId = createAndTrackReservation(tableId, date, DEFAULT_TIME, 2);

        given()
                .when()
                .get("/api/reservations")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", hasItem((int) reservationId))
                .body("find { it.id == " + reservationId + " }.tableId", equalTo((int) tableId));
    }

    @Test
    void filtersActiveReservationsByDate() {
        long tableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        long reservationId = createAndTrackReservation(tableId, date, DEFAULT_TIME, 2);

        given()
                .queryParam("date", date.toString())
                .when()
                .get("/api/reservations")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", hasItem((int) reservationId))
                .body("date", everyItem(equalTo(date.toString())));
    }

    @Test
    void rejectsAnInvalidReservationDateFilterWithTheErrorContract() {
        assertErrorResponse(
                given()
                        .queryParam("date", "not-a-date")
                        .when()
                        .get("/api/reservations"),
                400,
                "date");
    }

    @Test
    void getsAnActiveReservationWithItsCompleteRepresentation() {
        long tableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        long reservationId = createAndTrackReservation(tableId, date, DEFAULT_TIME, 2);

        given()
                .when()
                .get("/api/reservations/{id}", reservationId)
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", equalTo((int) reservationId))
                .body("tableId", equalTo((int) tableId))
                .body("date", equalTo(date.toString()))
                .body("time", equalTo(DEFAULT_TIME))
                .body("partySize", equalTo(2))
                .body("guestName", equalTo("API Test Guest"))
                .body("phone", equalTo(TEST_PHONE));
    }

    @Test
    void rejectsGettingAReservationWithANonNumericId() {
        assertErrorResponse(
                given().when().get("/api/reservations/{id}", "not-a-number"),
                400,
                "id");
    }

    @Test
    void rejectsGettingAnUnknownReservation() {
        assertErrorResponse(
                given().when().get("/api/reservations/{id}", Long.MAX_VALUE),
                404);
    }

    @Test
    void createsAReservationAndReturnsItsLocationAndContractFields() {
        long tableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        String requestBody = reservationBody(tableId, date, DEFAULT_TIME, 3);

        Response response = postReservation(requestBody, uniqueKey());
        long reservationId = response.jsonPath().getLong("id");
        trackReservation(reservationId);

        response.then()
                .statusCode(201)
                .contentType("application/json")
                .header(
                        "Location",
                        endsWith("/api/reservations/" + reservationId))
                .body("id", equalTo((int) reservationId))
                .body("tableId", equalTo((int) tableId))
                .body("date", equalTo(date.toString()))
                .body("time", equalTo(DEFAULT_TIME))
                .body("partySize", equalTo(3))
                .body("guestName", equalTo("API Test Guest"))
                .body("phone", equalTo(TEST_PHONE));
    }

    @Test
    void requiresAnIdempotencyKeyToCreateAReservation() {
        long tableId = createAndTrackTable(4);

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(reservationBody(tableId, bookingDate(), DEFAULT_TIME, 2))
                        .when()
                        .post("/api/reservations"),
                400,
                "Idempotency-Key");
    }

    @Test
    void rejectsABlankIdempotencyKeyWhenCreatingAReservation() {
        long tableId = createAndTrackTable(4);

        assertErrorResponse(
                postReservation(reservationBody(tableId, bookingDate(), DEFAULT_TIME, 2), " "),
                400,
                "Idempotency-Key");
    }

    @Test
    void rejectsAnOverlongIdempotencyKeyWhenCreatingAReservation() {
        long tableId = createAndTrackTable(4);

        assertErrorResponse(
                postReservation(
                        reservationBody(tableId, bookingDate(), DEFAULT_TIME, 2),
                        "x".repeat(256)),
                400,
                "Idempotency-Key");
    }

    @Test
    void rejectsInvalidReservationFieldsWithFieldErrors() {
        String invalidBody = """
                {"tableId":0,"date":null,"time":null,"partySize":0,
                 "guestName":" ","phone":"invalid"}
                """;

        Response response = postReservation(invalidBody, uniqueKey());
        assertErrorResponse(
                response, 400, "tableId", "date", "time", "partySize", "guestName", "phone");
    }

    @Test
    void rejectsCreatingAReservationForAnUnknownTable() {
        assertErrorResponse(
                postReservation(
                        reservationBody(Long.MAX_VALUE, bookingDate(), DEFAULT_TIME, 2),
                        uniqueKey()),
                404);
    }

    @Test
    void rejectsCreatingAReservationThatExceedsTableCapacity() {
        long tableId = createAndTrackTable(2);

        Response response = postReservation(
                reservationBody(tableId, bookingDate(), DEFAULT_TIME, 3), uniqueKey());
        assertErrorResponse(response, 409);
        response.then().body("message", containsString("capacity"));
    }

    @Test
    @DisplayName("TC-RES-RETRY-001: replaying the same request does not create a duplicate")
    void replaysTheSameReservationForTheSameKeyAndBodyWithoutCreatingADuplicate() {
        long tableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        String body = reservationBody(tableId, date, DEFAULT_TIME, 2);
        String idempotencyKey = uniqueKey();

        Response first = postReservation(body, idempotencyKey);
        first.then().statusCode(201).contentType("application/json");
        long reservationId = first.jsonPath().getLong("id");
        trackReservation(reservationId);

        Response retry = postReservation(body, idempotencyKey);
        retry.then()
                .statusCode(201)
                .contentType("application/json")
                .body("id", equalTo((int) reservationId));

        assertEquals(first.jsonPath().getLong("id"), retry.jsonPath().getLong("id"));
        retry.then()
                .body("tableId", equalTo((int) tableId))
                .body("date", equalTo(date.toString()))
                .body("time", equalTo(DEFAULT_TIME))
                .body("partySize", equalTo(2))
                .body("guestName", equalTo("API Test Guest"))
                .body("phone", equalTo(TEST_PHONE));
        assertEquals(first.header("Location"), retry.header("Location"));
        assertTrue(first.header("Location").endsWith("/api/reservations/" + reservationId));

        given()
                .queryParam("date", date.toString())
                .when()
                .get("/api/reservations")
                .then()
                .statusCode(200)
                .body("findAll { it.tableId == " + tableId
                        + " && it.time == '" + DEFAULT_TIME + "' }.size()", equalTo(1));
    }

    @Test
    @DisplayName("TC-RES-CONFLICT-001: a different key cannot book an occupied slot")
    void rejectsASecondReservationForTheSameSlotWithADifferentKey() {
        long tableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        long firstReservationId = createAndTrackReservation(tableId, date, DEFAULT_TIME, 2);

        Response conflict = postReservation(
                reservationBody(tableId, date, DEFAULT_TIME, 2), uniqueKey());
        assertErrorResponse(conflict, 409);

        given()
                .when()
                .get("/api/reservations/{id}", firstReservationId)
                .then()
                .statusCode(200)
                .body("id", equalTo((int) firstReservationId))
                .body("tableId", equalTo((int) tableId));

        given()
                .queryParam("date", date.toString())
                .when()
                .get("/api/reservations")
                .then()
                .statusCode(200)
                .body("findAll { it.tableId == " + tableId
                        + " && it.time == '" + DEFAULT_TIME + "' }.size()", equalTo(1));
    }

    @Test
    @DisplayName("TC-RES-RETRY-002: reusing a successful key with a changed body conflicts")
    void rejectsReusingASuccessfulReservationKeyWithADifferentBody() {
        long tableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        String idempotencyKey = uniqueKey();
        String originalBody = ReservationRequestBody.validReservation(
                tableId, date, DEFAULT_TIME, 2, "Original API Guest", TEST_PHONE);
        long originalReservationId = postReservation(originalBody, idempotencyKey)
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        trackReservation(originalReservationId);

        String changedBody = ReservationRequestBody.validReservation(
                tableId, date, DEFAULT_TIME, 2, "Changed API Guest", TEST_PHONE);
        assertErrorResponse(postReservation(changedBody, idempotencyKey), 409);

        given()
                .queryParam("date", date.toString())
                .when()
                .get("/api/reservations")
                .then()
                .statusCode(200)
                .body("findAll { it.tableId == " + tableId
                        + " && it.time == '" + DEFAULT_TIME + "' }.size()", equalTo(1))
                .body("find { it.id == " + originalReservationId + " }.guestName",
                        equalTo("Original API Guest"));
    }

    @Test
    void updatesAnActiveReservationAndReturnsTheUpdatedRepresentation() {
        long tableId = createAndTrackTable(5);
        long reservationId = createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 2);
        LocalDate updatedDate = followingBookingDate();
        String updatedBody = ReservationRequestBody.validReservation(
                tableId, updatedDate, "20:30:00", 4, "Updated API Guest", TEST_PHONE);

        given()
                .contentType("application/json")
                .body(updatedBody)
                .when()
                .put("/api/reservations/{id}", reservationId)
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", equalTo((int) reservationId))
                .body("tableId", equalTo((int) tableId))
                .body("date", equalTo(updatedDate.toString()))
                .body("time", equalTo("20:30:00"))
                .body("partySize", equalTo(4))
                .body("guestName", equalTo("Updated API Guest"))
                .body("phone", equalTo(TEST_PHONE));
    }

    @Test
    void rejectsAnInvalidReservationUpdateWithFieldErrors() {
        long tableId = createAndTrackTable(4);
        long reservationId = createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 2);
        String invalidBody = """
                {"tableId":%d,"date":"%s","time":"%s","partySize":0,
                 "guestName":" ","phone":"invalid"}
                """.formatted(tableId, bookingDate(), DEFAULT_TIME);

        Response response = given()
                .contentType("application/json")
                .body(invalidBody)
                .when()
                .put("/api/reservations/{id}", reservationId);

        assertErrorResponse(response, 400, "partySize", "guestName", "phone");
    }

    @Test
    void rejectsUpdatingAReservationWithANonNumericId() {
        long tableId = createAndTrackTable(4);

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(reservationBody(tableId, bookingDate(), DEFAULT_TIME, 2))
                        .when()
                        .put("/api/reservations/{id}", "not-a-number"),
                400,
                "id");
    }

    @Test
    void rejectsUpdatingAnUnknownReservation() {
        long tableId = createAndTrackTable(4);

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(reservationBody(tableId, bookingDate(), DEFAULT_TIME, 2))
                        .when()
                        .put("/api/reservations/{id}", Long.MAX_VALUE),
                404);
    }

    @Test
    void rejectsUpdatingAReservationToAnOccupiedTableSlot() {
        long firstTableId = createAndTrackTable(4);
        long secondTableId = createAndTrackTable(4);
        LocalDate date = bookingDate();
        createAndTrackReservation(firstTableId, date, DEFAULT_TIME, 2);
        long reservationToUpdate = createAndTrackReservation(secondTableId, date, "20:00:00", 2);

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(reservationBody(firstTableId, date, DEFAULT_TIME, 2))
                        .when()
                        .put("/api/reservations/{id}", reservationToUpdate),
                409);
    }

    @Test
    void rejectsUpdatingAReservationBeyondTableCapacity() {
        long tableId = createAndTrackTable(3);
        long reservationId = createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 2);

        Response response = given()
                .contentType("application/json")
                .body(reservationBody(tableId, followingBookingDate(), DEFAULT_TIME, 4))
                .when()
                .put("/api/reservations/{id}", reservationId);

        assertErrorResponse(response, 409);
        response.then().body("message", containsString("capacity"));
    }

    @Test
    void rejectsUpdatingAReservationToAnUnknownTable() {
        long tableId = createAndTrackTable(4);
        long reservationId = createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 2);

        assertErrorResponse(
                given()
                        .contentType("application/json")
                        .body(reservationBody(Long.MAX_VALUE, bookingDate(), DEFAULT_TIME, 2))
                        .when()
                        .put("/api/reservations/{id}", reservationId),
                404);
    }

    @Test
    void cancelsAnActiveReservationAndItCanNoLongerBeRead() {
        long tableId = createAndTrackTable(4);
        long reservationId = createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 2);

        given()
                .when()
                .delete("/api/reservations/{id}", reservationId)
                .then()
                .statusCode(204)
                .body(emptyString());

        assertErrorResponse(
                given().when().get("/api/reservations/{id}", reservationId),
                404);
    }

    @Test
    void rejectsCancelingAnAlreadyCanceledReservation() {
        long tableId = createAndTrackTable(4);
        long reservationId = createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 2);

        given().when().delete("/api/reservations/{id}", reservationId)
                .then().statusCode(204);
        assertErrorResponse(
                given().when().delete("/api/reservations/{id}", reservationId),
                404);
    }

    @Test
    void rejectsCancelingAnUnknownReservation() {
        assertErrorResponse(
                given().when().delete("/api/reservations/{id}", Long.MAX_VALUE),
                404);
    }

    @Test
    void rejectsCancelingAReservationWithANonNumericId() {
        assertErrorResponse(
                given().when().delete("/api/reservations/{id}", "not-a-number"),
                400,
                "id");
    }

    private long createAndTrackTable(int seats) {
        String label = "API Test Reservation Table " + UUID.randomUUID();
        long tableId = given()
                .contentType("application/json")
                .header("Idempotency-Key", uniqueKey())
                .body(TableRequestBody.validTable(label, seats, "Reservation Test Area"))
                .when()
                .post("/api/tables")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        return trackTable(tableId);
    }

    private static Response postReservation(String body, String idempotencyKey) {
        return given()
                .contentType("application/json")
                .header("Idempotency-Key", idempotencyKey)
                .body(body)
                .when()
                .post("/api/reservations");
    }

    private static String reservationBody(
            long tableId, LocalDate date, String time, int partySize) {
        return ReservationRequestBody.validReservation(
                tableId, date, time, partySize, "API Test Guest", TEST_PHONE);
    }
}

package com.selassies.table.tests;

import com.selassies.table.config.TestConfig;
import com.selassies.table.config.SanitizedAllureAttachmentExtension;
import com.selassies.table.config.SanitizedAllureExchangeFilter;
import com.selassies.table.data.TableRequestBody;
import io.restassured.RestAssured;
import io.restassured.response.Response;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.emptyString;
import static org.hamcrest.Matchers.equalTo;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.notNullValue;

@ExtendWith(SanitizedAllureAttachmentExtension.class)
class AvailabilityApiTest {

    private final List<Long> createdTableIds = new ArrayList<>();
    private final List<Long> createdReservationIds = new ArrayList<>();

    @BeforeAll
    static void configureRestAssured() {
        RestAssured.baseURI = TestConfig.apiBaseUrl();
        RestAssured.filters(new SanitizedAllureExchangeFilter());
    }

    @AfterEach
    void cleanUpCreatedResources() {
        createdReservationIds.forEach(reservationId ->
                given()
                        .when()
                        .delete("/api/reservations/{id}", reservationId)
                        .then()
                        .statusCode(org.hamcrest.Matchers.anyOf(
                                org.hamcrest.Matchers.is(204), org.hamcrest.Matchers.is(404))));
        createdReservationIds.clear();

        createdTableIds.forEach(tableId ->
                given()
                        .when()
                        .delete("/api/tables/{id}", tableId)
                        .then()
                        .statusCode(org.hamcrest.Matchers.anyOf(
                                org.hamcrest.Matchers.is(204), org.hamcrest.Matchers.is(404))));
        createdTableIds.clear();
    }

    @Test
    void returnsSuitableTablesForAnUnoccupiedSlot() {
        long tableId = createAndTrackTable(6);

        given()
                .queryParam("date", bookingDate().toString())
                .queryParam("time", "19:15:00")
                .queryParam("partySize", 4)
                .when()
                .get("/api/availability")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", hasItem((int) tableId))
                .body("find { it.id == " + tableId + " }.seats", equalTo(6));
    }

    @Test
    void excludesATableWithAnActiveReservationAtTheRequestedSlot() {
        long tableId = createAndTrackTable(4);
        long reservationId = createReservation(tableId, bookingDate(), 2);
        createdReservationIds.add(reservationId);

        given()
                .queryParam("date", bookingDate().toString())
                .queryParam("time", "19:15:00")
                .queryParam("partySize", 2)
                .when()
                .get("/api/availability")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("id", not(hasItem((int) tableId)));
    }

    @Test
    void returnsAnEmptyArrayWhenNoTableCanFitTheParty() {
        given()
                .queryParam("date", bookingDate().toString())
                .queryParam("time", "19:15:00")
                .queryParam("partySize", Integer.MAX_VALUE)
                .when()
                .get("/api/availability")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .body("$", empty());
    }

    @Test
    void rejectsZeroPartySizeWithTheErrorContract() {
        assertInvalidAvailabilityQuery("2026-12-28", "19:00:00", "0", "partySize");
    }

    @Test
    void rejectsMalformedDateWithTheErrorContract() {
        assertInvalidAvailabilityQuery("not-a-date", "19:00:00", "2", "date");
    }

    @Test
    void rejectsMalformedTimeWithTheErrorContract() {
        assertInvalidAvailabilityQuery("2026-12-28", "not-a-time", "2", "time");
    }

    private long createAndTrackTable(int seats) {
        String label = "API Test Availability " + UUID.randomUUID();
        Response response = given()
                .contentType("application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(TableRequestBody.validTable(label, seats, "Availability Test Area"))
                .when()
                .post("/api/tables");

        long tableId = response.then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        createdTableIds.add(tableId);
        return tableId;
    }

    private long createReservation(long tableId, LocalDate date, int partySize) {
        String requestBody = """
                {"tableId":%d,"date":"%s","time":"19:15:00","partySize":%d,
                 "guestName":"Availability Test Guest","phone":"0244000111"}
                """.formatted(tableId, date, partySize);

        return given()
                .contentType("application/json")
                .header("Idempotency-Key", UUID.randomUUID().toString())
                .body(requestBody)
                .when()
                .post("/api/reservations")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
    }

    private static void assertInvalidAvailabilityQuery(
            String date, String time, String partySize, String expectedField) {
        Response response = given()
                .queryParam("date", date)
                .queryParam("time", time)
                .queryParam("partySize", partySize)
                .when()
                .get("/api/availability");

        response.then()
                .statusCode(400)
                .contentType("application/json")
                .body("timestamp", notNullValue())
                .body("status", equalTo(400))
                .body("error", not(emptyString()))
                .body("message", not(emptyString()))
                .body("fields", notNullValue())
                .body("fields." + expectedField, notNullValue());
    }

    private static LocalDate bookingDate() {
        return LocalDate.now().plusDays(5);
    }
}

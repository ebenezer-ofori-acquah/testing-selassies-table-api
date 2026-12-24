package com.selassies.table.tests;

import com.selassies.table.config.SanitizedAllureExchangeFilter;
import com.selassies.table.config.TestConfig;
import com.selassies.table.data.ReservationRequestBody;
import io.restassured.RestAssured;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeAll;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static io.restassured.RestAssured.given;
import static org.hamcrest.Matchers.anyOf;
import static org.hamcrest.Matchers.is;

abstract class ApiTestSupport {

    protected static final String DEFAULT_TIME = "19:15:00";
    protected static final String TEST_PHONE = "0244000111";
    private static final int BOOKING_DATE_OFFSET_DAYS = 7;
    private static final int FOLLOWING_BOOKING_DATE_OFFSET_DAYS = 8;

    private final List<Long> createdReservationIds = new ArrayList<>();
    private final List<Long> createdTableIds = new ArrayList<>();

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

    protected final long trackTable(long tableId) {
        createdTableIds.add(tableId);
        return tableId;
    }

    protected final long trackReservation(long reservationId) {
        createdReservationIds.add(reservationId);
        return reservationId;
    }

    protected final long createAndTrackReservation(
            long tableId, LocalDate date, String time, int partySize) {
        String body = ReservationRequestBody.validReservation(
                tableId, date, time, partySize, "API Test Guest", TEST_PHONE);
        long reservationId = given()
                .contentType("application/json")
                .header("Idempotency-Key", uniqueKey())
                .body(body)
                .when()
                .post("/api/reservations")
                .then()
                .statusCode(201)
                .extract()
                .jsonPath()
                .getLong("id");
        return trackReservation(reservationId);
    }

    protected static LocalDate bookingDate() {
        return LocalDate.now().plusDays(BOOKING_DATE_OFFSET_DAYS);
    }

    protected static LocalDate followingBookingDate() {
        return LocalDate.now().plusDays(FOLLOWING_BOOKING_DATE_OFFSET_DAYS);
    }

    protected static String uniqueKey() {
        return UUID.randomUUID().toString();
    }
}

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
import static org.hamcrest.Matchers.empty;
import static org.hamcrest.Matchers.equalTo;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@ExtendWith(SanitizedAllureAttachmentExtension.class)
class AvailabilityApiTest extends ApiTestSupport {

    @Test
    void returnsSuitableTablesForAnUnoccupiedSlot() {
        long tableId = createAndTrackTable(6);

        Response response = given()
                .queryParam("date", bookingDate().toString())
                .queryParam("time", DEFAULT_TIME)
                .queryParam("partySize", 4)
                .when()
                .get("/api/availability");
        response.then().statusCode(200).contentType("application/json")
                .body("find { it.id == " + tableId + " }.seats", equalTo(6));
        List<Long> availableTableIds = response.jsonPath().getList("id", Long.class);
        assertTrue(availableTableIds.contains(tableId));
    }

    @Test
    void excludesATableWithAnActiveReservationAtTheRequestedSlot() {
        long tableId = createAndTrackTable(4);
        createAndTrackReservation(tableId, bookingDate(), DEFAULT_TIME, 2);

        List<Long> availableTableIds = given()
                .queryParam("date", bookingDate().toString())
                .queryParam("time", DEFAULT_TIME)
                .queryParam("partySize", 2)
                .when()
                .get("/api/availability")
                .then()
                .statusCode(200)
                .contentType("application/json")
                .extract()
                .jsonPath()
                .getList("id", Long.class);
        assertFalse(availableTableIds.contains(tableId));
    }

    @Test
    void returnsAnEmptyArrayWhenNoTableCanFitTheParty() {
        given()
                .queryParam("date", bookingDate().toString())
                .queryParam("time", DEFAULT_TIME)
                .queryParam("partySize", 1000)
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
        return trackTable(tableId);
    }

    private static void assertInvalidAvailabilityQuery(
            String date, String time, String partySize, String expectedField) {
        Response response = given()
                .queryParam("date", date)
                .queryParam("time", time)
                .queryParam("partySize", partySize)
                .when()
                .get("/api/availability");

        assertErrorResponse(response, 400, expectedField);
    }
}

package com.selassies.table.data;

import java.time.LocalDate;

public final class ReservationRequestBody {

    private ReservationRequestBody() {
    }

    public static String validReservation(
            long tableId, LocalDate date, String time, int partySize, String guestName) {
        return """
                {"tableId":%d,"date":"%s","time":"%s","partySize":%d,
                 "guestName":"%s","phone":"0244000111"}
                """.formatted(tableId, date, time, partySize, guestName);
    }
}

package com.selassies.table.config;

import java.util.ArrayList;
import java.util.List;

final class SanitizedExchangeRecorder {

    private static final ThreadLocal<List<String>> EXCHANGES =
            ThreadLocal.withInitial(ArrayList::new);

    private SanitizedExchangeRecorder() {
    }

    static void record(String exchange) {
        EXCHANGES.get().add(exchange);
    }

    static List<String> drain() {
        List<String> exchanges = List.copyOf(EXCHANGES.get());
        EXCHANGES.remove();
        return exchanges;
    }

    static void clear() {
        EXCHANGES.remove();
    }
}

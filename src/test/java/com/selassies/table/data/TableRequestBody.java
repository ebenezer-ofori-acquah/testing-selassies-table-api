package com.selassies.table.data;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;

public final class TableRequestBody {

    private static final String TABLE_TEMPLATE = loadTemplate();

    private TableRequestBody() {
    }

    public static String validTable(String label, int seats, String area) {
        return TABLE_TEMPLATE
                .replace("${label}", label)
                .replace("\"seats\": 1", "\"seats\": " + seats)
                .replace("${area}", area);
    }

    private static String loadTemplate() {
        try (InputStream input = TableRequestBody.class.getClassLoader()
                .getResourceAsStream("test-data/table.json")) {
            if (input == null) {
                throw new IllegalStateException("Missing test resource: test-data/table.json");
            }
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException exception) {
            throw new IllegalStateException(
                    "Unable to read test resource: test-data/table.json", exception);
        }
    }
}

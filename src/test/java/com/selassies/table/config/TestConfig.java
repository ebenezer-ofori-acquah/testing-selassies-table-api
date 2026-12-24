package com.selassies.table.config;

public final class TestConfig {

    private static final String DEFAULT_API_BASE_URL = "http://localhost:8080";

    private TestConfig() {
    }

    public static String apiBaseUrl() {
        String systemProperty = System.getProperty("api.base.url");
        if (systemProperty != null && !systemProperty.isBlank()) {
            return systemProperty;
        }

        String environmentVariable = System.getenv("API_BASE_URL");
        if (environmentVariable != null && !environmentVariable.isBlank()) {
            return environmentVariable;
        }

        return DEFAULT_API_BASE_URL;
    }
}

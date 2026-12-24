package com.selassies.table.config;

import io.qameta.allure.Allure;
import org.junit.jupiter.api.extension.AfterEachCallback;
import org.junit.jupiter.api.extension.BeforeEachCallback;
import org.junit.jupiter.api.extension.ExtensionContext;
import org.junit.jupiter.api.extension.TestExecutionExceptionHandler;

import java.util.List;

public final class SanitizedAllureAttachmentExtension
        implements BeforeEachCallback, AfterEachCallback, TestExecutionExceptionHandler {

    @Override
    public void beforeEach(ExtensionContext context) {
        SanitizedExchangeRecorder.clear();
    }

    @Override
    public void handleTestExecutionException(
            ExtensionContext context, Throwable cause) throws Throwable {
        List<String> exchanges = SanitizedExchangeRecorder.drain();
        if (!exchanges.isEmpty()) {
            Allure.attachment(
                    "Sanitized HTTP exchanges",
                    "text/plain",
                    String.join("\n\n--------------------\n\n", exchanges));
        }
        throw cause;
    }

    @Override
    public void afterEach(ExtensionContext context) {
        SanitizedExchangeRecorder.clear();
    }
}

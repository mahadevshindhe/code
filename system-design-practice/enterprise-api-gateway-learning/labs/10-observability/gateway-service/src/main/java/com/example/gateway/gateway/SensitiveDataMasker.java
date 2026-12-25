package com.example.gateway.gateway;

import java.util.regex.Pattern;

import ch.qos.logback.classic.spi.ILoggingEvent;
import org.springframework.boot.json.JsonWriter;
import org.springframework.boot.logging.structured.StructuredLoggingJsonMembersCustomizer;

/**
 * Last line of defence: masks secrets in every string of a log event, including exception texts.
 * The first line is not to log them at all.
 */
public class SensitiveDataMasker implements StructuredLoggingJsonMembersCustomizer<ILoggingEvent> {

    private static final Pattern SECRETS = Pattern.compile(
            "(?i)\\b(bearer|basic)\\s+[a-z0-9._~+/-]+=*" // authorisation header
                    + "|\\beyJ[\\w-]+\\.[\\w-]+\\.[\\w-]*" // JWT
                    + "|\\b\\d{4}[ -]?\\d{4}[ -]?\\d{4}[ -]?\\d{1,7}\\b"); // card number

    @Override
    public void customize(JsonWriter.Members<ILoggingEvent> members) {
        members.applyingValueProcessor(JsonWriter.ValueProcessor.of(String.class, SensitiveDataMasker::mask));
    }

    static String mask(String text) {
        return SECRETS.matcher(text).replaceAll("***");
    }
}

package com.example.docling;

import java.io.IOException;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.security.DigestOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;

/** Same bytes, same options, same server version: the same conversion, so the same key. */
public record ConversionKey(String value) {

    public static ConversionKey of(Path file, String optionsJson, String serverVersion) throws IOException {
        MessageDigest sha;
        try {
            sha = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
        Files.copy(file, new DigestOutputStream(OutputStream.nullOutputStream(), sha));
        // Length prefixes stop "ab"+"c" and "a"+"bc" from producing the same key.
        for (String part : List.of(optionsJson, serverVersion)) {
            sha.update((part.length() + ":" + part).getBytes(StandardCharsets.UTF_8));
        }
        return new ConversionKey(HexFormat.of().formatHex(sha.digest()));
    }
}

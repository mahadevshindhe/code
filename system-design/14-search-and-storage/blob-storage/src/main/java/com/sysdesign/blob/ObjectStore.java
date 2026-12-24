package com.sysdesign.blob;

import java.io.ByteArrayOutputStream;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.SortedMap;
import java.util.SortedSet;
import java.util.TreeMap;
import java.util.TreeSet;

/**
 * A versioned, S3-style bucket: a flat, sorted map from key to immutable objects. There is no append and
 * no partial update; "changing" an object writes a whole new version. Single-threaded model.
 */
public final class ObjectStore {

    /** One immutable version. A delete marker has no data and hides the versions below it. */
    public record Version(String id, String etag, byte[] data, boolean deleteMarker) {
    }

    /** Keys directly under the prefix, and the "folders" below it. */
    public record Listing(List<String> keys, SortedSet<String> commonPrefixes) {
    }

    private record Upload(String key, SortedMap<Integer, byte[]> parts) {
    }

    private final int minPartSize;
    private final TreeMap<String, List<Version>> objects = new TreeMap<>();
    private final Map<String, Upload> uploads = new HashMap<>();
    private int nextId = 1;

    /** @param minPartSize smallest allowed multipart part except the last one (5 MiB on S3) */
    public ObjectStore(int minPartSize) {
        this.minPartSize = minPartSize;
    }

    public Version put(String key, byte[] data) {
        return addVersion(key, hex(md5(data)), data.clone(), false);
    }

    /** Conditional write ({@code If-None-Match: *}): the first writer wins, others get HTTP 412. */
    public Version putIfAbsent(String key, byte[] data) {
        if (get(key).isPresent()) {
            throw new IllegalStateException("412 Precondition Failed: " + key + " exists");
        }
        return put(key, data);
    }

    public Optional<byte[]> get(String key) {
        List<Version> versions = objects.getOrDefault(key, List.of());
        return versions.isEmpty() || versions.getLast().deleteMarker()
                ? Optional.empty()
                : Optional.of(versions.getLast().data().clone());
    }

    public Optional<byte[]> getVersion(String key, String versionId) {
        return objects.getOrDefault(key, List.of()).stream()
                .filter(v -> v.id().equals(versionId) && !v.deleteMarker())
                .map(v -> v.data().clone())
                .findFirst();
    }

    /** HTTP {@code Range: bytes=first-last}; both ends are inclusive and {@code last} may exceed the size. */
    public byte[] getRange(String key, int first, int last) {
        byte[] data = get(key).orElseThrow(() -> new IllegalArgumentException("404 Not Found: " + key));
        if (first < 0 || first >= data.length || last < first) {
            throw new IllegalArgumentException("416 Range Not Satisfiable");
        }
        return Arrays.copyOfRange(data, first, Math.min(last, data.length - 1) + 1);
    }

    /** Hides the object behind a delete marker; older versions stay readable by id (and billable). */
    public void delete(String key) {
        addVersion(key, null, null, true);
    }

    /** Folders do not exist: they are key prefixes grouped at the next '/'. */
    public Listing list(String prefix) {
        List<String> keys = new ArrayList<>();
        SortedSet<String> folders = new TreeSet<>();
        for (String key : objects.tailMap(prefix).keySet()) {
            if (!key.startsWith(prefix)) {
                break;
            }
            if (get(key).isEmpty()) {
                continue;
            }
            int slash = key.indexOf('/', prefix.length());
            if (slash < 0) {
                keys.add(key);
            } else {
                folders.add(key.substring(0, slash + 1));
            }
        }
        return new Listing(keys, folders);
    }

    public String createMultipartUpload(String key) {
        String uploadId = "upload-" + nextId++;
        uploads.put(uploadId, new Upload(key, new TreeMap<>()));
        return uploadId;
    }

    /** Parts may arrive in any order and in parallel; re-sending a part number replaces it (safe retry). */
    public String uploadPart(String uploadId, int partNumber, byte[] data) {
        upload(uploadId).parts().put(partNumber, data.clone());
        return hex(md5(data));
    }

    /** Validates the client's part list, then makes the whole object visible at once. */
    public Version completeMultipartUpload(String uploadId, SortedMap<Integer, String> partEtags) {
        Upload upload = upload(uploadId);
        if (partEtags.isEmpty()) {
            throw new IllegalArgumentException("no parts");
        }
        var body = new ByteArrayOutputStream();
        var digests = new ByteArrayOutputStream();
        for (var e : partEtags.entrySet()) {
            byte[] part = upload.parts().get(e.getKey());
            if (part == null || !hex(md5(part)).equals(e.getValue())) {
                throw new IllegalArgumentException("InvalidPart: " + e.getKey());
            }
            if (part.length < minPartSize && !e.getKey().equals(partEtags.lastKey())) {
                throw new IllegalArgumentException("EntityTooSmall: part " + e.getKey());
            }
            body.writeBytes(part);
            digests.writeBytes(md5(part));
        }
        uploads.remove(uploadId);
        String etag = hex(md5(digests.toByteArray())) + "-" + partEtags.size();
        return addVersion(upload.key(), etag, body.toByteArray(), false);
    }

    private Upload upload(String uploadId) {
        Upload upload = uploads.get(uploadId);
        if (upload == null) {
            throw new IllegalArgumentException("NoSuchUpload: " + uploadId);
        }
        return upload;
    }

    private Version addVersion(String key, String etag, byte[] data, boolean deleteMarker) {
        Version v = new Version("v" + nextId++, etag, data, deleteMarker);
        objects.computeIfAbsent(key, k -> new ArrayList<>()).add(v);
        return v;
    }

    private static byte[] md5(byte[] data) {
        try {
            return MessageDigest.getInstance("MD5").digest(data); // checksum as in S3 ETags, not security
        } catch (NoSuchAlgorithmException e) {
            throw new IllegalStateException(e);
        }
    }

    private static String hex(byte[] bytes) {
        return HexFormat.of().formatHex(bytes);
    }
}

package com.sysdesign.blob;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.TreeMap;

/** Runs every blob storage scenario in order. */
public class BlobDemo {

    public static void main(String[] args) {
        flatNamespace();
        versioning();
        presignedUrls();
        multipartUpload();
        conditionalWrite();
        erasureCoding();
    }

    static void flatNamespace() {
        header("1. Flat namespace: folders are only key prefixes");
        ObjectStore store = new ObjectStore(5);
        for (String key : new String[]{"readme.txt", "users/1/avatar.png", "users/2/avatar.png", "logs/2026/12/24.gz"}) {
            store.put(key, bytes("x"));
        }
        System.out.println("list ''       -> " + store.list(""));
        System.out.println("list 'users/' -> " + store.list("users/"));
    }

    static void versioning() {
        header("2. Versioning: overwrites and deletes are recoverable");
        ObjectStore store = new ObjectStore(5);
        var v1 = store.put("contract.pdf", bytes("signed"));
        store.put("contract.pdf", bytes("oops"));
        store.delete("contract.pdf");
        System.out.println("get after delete: " + store.get("contract.pdf").map(BlobDemo::text));
        System.out.println("get version " + v1.id() + ":   " + store.getVersion("contract.pdf", v1.id()).map(BlobDemo::text));
    }

    static void presignedUrls() {
        header("3. Presigned URL: one method, one key, limited time");
        UrlSigner signer = new UrlSigner("photos.example.com", bytes("demo-secret-not-for-production"));
        Instant now = Instant.parse("2026-12-24T10:00:00Z");
        String url = signer.presign("PUT", "users/1/avatar.png", now, Duration.ofMinutes(5));
        System.out.println(url);
        System.out.println("PUT now:            " + signer.verify("PUT", url, now));
        System.out.println("GET with same URL:  " + signer.verify("GET", url, now));
        System.out.println("PUT to users/2:     " + signer.verify("PUT", url.replace("users/1", "users/2"), now));
        System.out.println("PUT after 6 min:    " + signer.verify("PUT", url, now.plusSeconds(360)));
    }

    static void multipartUpload() {
        header("4. Multipart upload: parallel parts, retry one part, atomic completion (min part = 5 bytes here)");
        ObjectStore store = new ObjectStore(5);
        String id = store.createMultipartUpload("video.mp4");
        var etags = new TreeMap<Integer, String>();
        etags.put(3, store.uploadPart(id, 3, bytes("!")));
        etags.put(1, store.uploadPart(id, 1, bytes("hello ")));
        store.uploadPart(id, 2, bytes("w0rl"));                       // corrupted on the wire: ETag mismatch
        etags.put(2, store.uploadPart(id, 2, bytes("world")));        // only this part is sent again
        System.out.println("visible before completion: " + store.get("video.mp4").isPresent());
        var object = store.completeMultipartUpload(id, etags);
        System.out.println("after completion: '" + text(store.get("video.mp4").orElseThrow()) + "' etag " + object.etag());
        System.out.println("Range bytes=6-10: '" + text(store.getRange("video.mp4", 6, 10)) + "'");
    }

    static void conditionalWrite() {
        header("5. Conditional write: If-None-Match: * lets exactly one writer create the key");
        ObjectStore store = new ObjectStore(5);
        store.putIfAbsent("jobs/42.lock", bytes("worker-a"));
        try {
            store.putIfAbsent("jobs/42.lock", bytes("worker-b"));
        } catch (IllegalStateException e) {
            System.out.println("worker-b: " + e.getMessage());
        }
        System.out.println("owner: " + text(store.get("jobs/42.lock").orElseThrow()));
    }

    static void erasureCoding() {
        header("6. Erasure coding: rebuild a lost fragment without keeping full copies");
        byte[] data = bytes("durability without three full copies");
        byte[][] fragments = ErasureCoder.encode(data, 4);
        int stored = fragments.length * fragments[0].length;
        fragments[2] = null;
        System.out.println("disk 2 lost, decoded: " + text(ErasureCoder.decode(fragments, data.length)));
        System.out.println("data " + data.length + " B: 4+1 erasure coding stores " + stored + " B, 3 copies store " + 3 * data.length + " B");
    }

    private static byte[] bytes(String s) {
        return s.getBytes(StandardCharsets.UTF_8);
    }

    private static String text(byte[] b) {
        return new String(b, StandardCharsets.UTF_8);
    }

    private static void header(String title) {
        System.out.println();
        System.out.println("=== " + title);
    }
}

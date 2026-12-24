package com.sysdesign.blob;

import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;

import static org.junit.jupiter.api.Assertions.*;

class BlobTest {

    private static final Instant NOW = Instant.parse("2026-12-24T10:00:00Z");

    private final ObjectStore store = new ObjectStore(5);
    private final UrlSigner signer = new UrlSigner("b.example.com", "secret".getBytes());

    @Test
    void listingGroupsKeysAtTheNextSlash() {
        store.put("a.txt", new byte[1]);
        store.put("img/1.png", new byte[1]);
        store.put("img/raw/2.png", new byte[1]);
        store.put("imgx", new byte[1]);
        store.put("img/gone.png", new byte[1]);
        store.delete("img/gone.png");
        assertEquals(List.of("a.txt", "imgx"), store.list("").keys());
        assertEquals(Set.of("img/"), store.list("").commonPrefixes());
        assertEquals(List.of("img/1.png"), store.list("img/").keys());
        assertEquals(Set.of("img/raw/"), store.list("img/").commonPrefixes());
    }

    @Test
    void oldVersionsSurviveOverwriteAndDelete() {
        var v1 = store.put("k", "one".getBytes());
        store.put("k", "two".getBytes());
        assertArrayEquals("two".getBytes(), store.get("k").orElseThrow());
        store.delete("k");
        assertTrue(store.get("k").isEmpty());
        assertArrayEquals("one".getBytes(), store.getVersion("k", v1.id()).orElseThrow());
    }

    @Test
    void storedObjectsAreIsolatedFromCallerArrays() {
        byte[] data = "abc".getBytes();
        store.put("k", data);
        data[0] = 'X';
        store.get("k").orElseThrow()[1] = 'X';
        assertArrayEquals("abc".getBytes(), store.get("k").orElseThrow());
    }

    @Test
    void rangeIsInclusiveAndClampedToTheObject() {
        store.put("k", "0123456789".getBytes());
        assertArrayEquals("234".getBytes(), store.getRange("k", 2, 4));
        assertArrayEquals("89".getBytes(), store.getRange("k", 8, 100));
        assertArrayEquals("9".getBytes(), store.getRange("k", 9, Integer.MAX_VALUE));
        assertThrows(IllegalArgumentException.class, () -> store.getRange("k", 10, 11));
    }

    @Test
    void conditionalPutSucceedsOnlyOnceButAgainAfterDelete() {
        store.putIfAbsent("lock", "a".getBytes());
        assertThrows(IllegalStateException.class, () -> store.putIfAbsent("lock", "b".getBytes()));
        store.delete("lock");
        assertDoesNotThrow(() -> store.putIfAbsent("lock", "b".getBytes()));
    }

    @Test
    void multipartAssemblesPartsInNumberOrderAndIsInvisibleUntilComplete() {
        String id = store.createMultipartUpload("k");
        var etags = new TreeMap<Integer, String>();
        etags.put(2, store.uploadPart(id, 2, "Z".getBytes()));
        etags.put(1, store.uploadPart(id, 1, "12345".getBytes()));
        assertTrue(store.get("k").isEmpty());
        assertTrue(store.completeMultipartUpload(id, etags).etag().endsWith("-2"));
        assertArrayEquals("12345Z".getBytes(), store.get("k").orElseThrow());
        assertThrows(IllegalArgumentException.class, () -> store.completeMultipartUpload(id, etags));
    }

    @Test
    void multipartRejectsWrongEtagAndSmallNonLastPart() {
        String id = store.createMultipartUpload("k");
        String small = store.uploadPart(id, 1, "123".getBytes());
        String last = store.uploadPart(id, 2, "4".getBytes());
        assertThrows(IllegalArgumentException.class,
                () -> store.completeMultipartUpload(id, new TreeMap<>(Map.of(1, "bad", 2, last))));
        assertThrows(IllegalArgumentException.class,
                () -> store.completeMultipartUpload(id, new TreeMap<>(Map.of(1, small, 2, last))));
    }

    @Test
    void presignedUrlIsBoundToMethodKeyAndTime() {
        String url = signer.presign("GET", "users/1/my photo?.png", NOW, Duration.ofMinutes(5));
        assertTrue(signer.verify("GET", url, NOW));
        assertFalse(signer.verify("PUT", url, NOW));
        assertFalse(signer.verify("GET", url.replace("users/1", "users/2"), NOW));
        assertFalse(signer.verify("GET", url, NOW.plus(Duration.ofMinutes(5))));
        long expires = NOW.plus(Duration.ofMinutes(5)).getEpochSecond();
        assertFalse(signer.verify("GET", url.replace("" + expires, "" + (expires + 9999)), NOW), "expiry is signed too");
    }

    @Test
    void malformedOrUnsignedUrlsAreRejected() {
        assertFalse(signer.verify("GET", "https://b.example.com/k", NOW));
        assertFalse(signer.verify("GET", "not a url", NOW));
        assertFalse(signer.verify("GET", "https://b.example.com/k?expires=99999999999&signature=zz", NOW));
    }

    @Test
    void anySingleLostFragmentCanBeRebuilt() {
        byte[] data = "0123456789".getBytes(); // not divisible by 4: exercises padding
        for (int lost = 0; lost <= 4; lost++) {
            byte[][] fragments = ErasureCoder.encode(data, 4);
            fragments[lost] = null;
            assertArrayEquals(data, ErasureCoder.decode(fragments, data.length));
        }
        byte[][] fragments = ErasureCoder.encode(data, 4);
        fragments[0] = null;
        fragments[1] = null;
        assertThrows(IllegalStateException.class, () -> ErasureCoder.decode(fragments, data.length));
    }
}

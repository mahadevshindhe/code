package com.sysdesign.grpc.wire;

import java.util.ArrayList;
import java.util.List;

/**
 * Two versions of the same message, as protoc would generate them:
 * <pre>
 * message User {                      // v1
 *   int64 id = 1; string name = 2; string email = 3; repeated string roles = 4; bool active = 5;
 * }
 * message User {                      // v2 adds a field with a NEW number; old numbers untouched
 *   ...same 1-5...; string phone = 6;
 * }
 * </pre>
 */
public final class UserMessages {

    private UserMessages() {
    }

    public record UserV1(long id, String name, String email, List<String> roles, boolean active) {
    }

    public record UserV2(long id, String name, String email, List<String> roles, boolean active, String phone) {
    }

    public static byte[] encode(UserV1 u) {
        return new ProtoWriter().int64(1, u.id()).string(2, u.name()).string(3, u.email())
                .strings(4, u.roles()).bool(5, u.active()).toByteArray();
    }

    public static byte[] encode(UserV2 u) {
        return new ProtoWriter().int64(1, u.id()).string(2, u.name()).string(3, u.email())
                .strings(4, u.roles()).bool(5, u.active()).string(6, u.phone()).toByteArray();
    }

    /** A v1 reader: skips any field number it does not know (forward compatibility). */
    public static UserV1 decodeV1(byte[] bytes) {
        ProtoReader r = new ProtoReader(bytes);
        long id = 0;
        String name = "", email = "";
        List<String> roles = new ArrayList<>();
        boolean active = false;
        for (int field = r.nextField(); field != 0; field = r.nextField()) {
            switch (field) {
                case 1 -> id = r.int64();
                case 2 -> name = r.string();
                case 3 -> email = r.string();
                case 4 -> roles.add(r.string());
                case 5 -> active = r.bool();
                default -> r.skip();
            }
        }
        return new UserV1(id, name, email, roles, active);
    }

    /** A v2 reader: fields missing from old messages get proto3 defaults (backward compatibility). */
    public static UserV2 decodeV2(byte[] bytes) {
        ProtoReader r = new ProtoReader(bytes);
        long id = 0;
        String name = "", email = "", phone = "";
        List<String> roles = new ArrayList<>();
        boolean active = false;
        for (int field = r.nextField(); field != 0; field = r.nextField()) {
            switch (field) {
                case 1 -> id = r.int64();
                case 2 -> name = r.string();
                case 3 -> email = r.string();
                case 4 -> roles.add(r.string());
                case 5 -> active = r.bool();
                case 6 -> phone = r.string();
                default -> r.skip();
            }
        }
        return new UserV2(id, name, email, roles, active, phone);
    }

    /** The same data as JSON, for a size comparison. */
    public static String toJson(UserV1 u) {
        return "{\"id\":" + u.id() + ",\"name\":\"" + u.name() + "\",\"email\":\"" + u.email() + "\",\"roles\":["
                + String.join(",", u.roles().stream().map(s -> '"' + s + '"').toList()) + "],\"active\":" + u.active() + "}";
    }
}

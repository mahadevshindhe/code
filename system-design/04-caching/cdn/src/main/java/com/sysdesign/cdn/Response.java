package com.sysdesign.cdn;

import java.util.Set;

/** What travels between tiers. cacheStatus is what the X-Cache header would say. */
public record Response(int status, String body, String cacheControl, Set<String> surrogateKeys, String cacheStatus) {

    public Response withCacheStatus(String s) {
        return new Response(status, body, cacheControl, surrogateKeys, s);
    }

    public static Response error(int status, String message) {
        return new Response(status, message, null, Set.of(), "ERROR");
    }
}

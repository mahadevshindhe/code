package com.designpatterns.behavioral.chainofresponsibility.after;

import org.junit.jupiter.api.Test;

import java.util.Set;

import static org.junit.jupiter.api.Assertions.*;

class HandlerTest {

    private Handler fullChain() {
        Handler chain = new AuthHandler(Set.of("t1"));
        chain.linkWith(new RoleHandler()).linkWith(new BodyHandler());
        return chain;
    }

    @Test
    void eachHandlerCanStopTheRequest() {
        Handler chain = fullChain();
        assertEquals("401 Unauthorized", chain.handle(new Request(null, "USER", "/home", "x")));
        assertEquals("403 Forbidden", chain.handle(new Request("t1", "USER", "/admin", "x")));
        assertEquals("400 Bad Request", chain.handle(new Request("t1", "USER", "/home", " ")));
        assertEquals("200 OK", chain.handle(new Request("t1", "ADMIN", "/admin", "x")));
    }

    @Test
    void chainsAreReconfiguredWithoutChangingHandlers() {
        Handler publicApi = new BodyHandler(); // no auth for public endpoints
        assertEquals("200 OK", publicApi.handle(new Request(null, null, "/public", "x")));
    }

    @Test
    void handlersAreTestableAlone() {
        assertNull(new RoleHandler().check(new Request("t", "USER", "/home", "x")));
        assertEquals("403 Forbidden", new RoleHandler().check(new Request("t", "USER", "/admin/x", "x")));
    }
}

package com.designpatterns.creational.singleton.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class AppConfigTest {

    @Test
    void problem_everyInstanceReloadsConfig() {
        int before = AppConfig.LOADS.get();
        new AppConfig();
        new AppConfig();
        assertEquals(before + 2, AppConfig.LOADS.get());
    }

    @Test
    void problem_instancesDisagree() {
        AppConfig a = new AppConfig();
        AppConfig b = new AppConfig();
        a.set("env", "prod");
        assertEquals("dev", b.get("env"));
    }
}

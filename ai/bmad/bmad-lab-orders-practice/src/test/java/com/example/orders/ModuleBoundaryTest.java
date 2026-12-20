package com.example.orders;

import org.junit.jupiter.api.Test;
import org.springframework.modulith.core.ApplicationModules;

class ModuleBoundaryTest {

    @Test // AD-1
    void modulesUseOnlyEachOthersPublicApi() {
        ApplicationModules.of(OrdersApplication.class).verify();
    }
}

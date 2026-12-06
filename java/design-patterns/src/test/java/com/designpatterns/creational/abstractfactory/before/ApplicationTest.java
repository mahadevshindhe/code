package com.designpatterns.creational.abstractfactory.before;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationTest {

    @Test
    void rendersComponentsBasedOnOsChecks() {
        Application app = new Application("mac");
        assertEquals("Mac button", app.renderButton());
        assertEquals("Mac checkbox", app.renderCheckbox());
    }

    @Test
    void problem_unknownOsFailsInEveryMethod() {
        Application app = new Application("linux");
        assertThrows(IllegalArgumentException.class, app::renderButton);
        assertThrows(IllegalArgumentException.class, app::renderCheckbox);
    }
}

package com.designpatterns.creational.abstractfactory.after;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ApplicationTest {

    @Test
    void factoryProducesAMatchingFamily() {
        assertEquals("Mac button + Mac checkbox", new Application(GUIFactory.forOs("mac")).render());
        assertEquals("Windows button + Windows checkbox", new Application(GUIFactory.forOs("windows")).render());
    }

    @Test
    void productsFromOneFactoryAreAlwaysCompatible() {
        GUIFactory factory = new WindowsFactory();
        assertInstanceOf(WindowsButton.class, factory.createButton());
        assertInstanceOf(WindowsCheckbox.class, factory.createCheckbox());
    }

    @Test
    void osIsCheckedOnlyOnceWhenChoosingTheFactory() {
        assertThrows(IllegalArgumentException.class, () -> GUIFactory.forOs("linux"));
    }
}

package com.designpatterns.creational.abstractfactory.after;

/**
 * AFTER: one factory creates a whole family of matching products.
 * The OS is checked once, when the factory is chosen.
 */
public interface GUIFactory {

    Button createButton();

    Checkbox createCheckbox();

    static GUIFactory forOs(String os) {
        return switch (os) {
            case "windows" -> new WindowsFactory();
            case "mac" -> new MacFactory();
            default -> throw new IllegalArgumentException("Unsupported OS: " + os);
        };
    }
}

class WindowsFactory implements GUIFactory {
    @Override public Button createButton() { return new WindowsButton(); }
    @Override public Checkbox createCheckbox() { return new WindowsCheckbox(); }
}

class MacFactory implements GUIFactory {
    @Override public Button createButton() { return new MacButton(); }
    @Override public Checkbox createCheckbox() { return new MacCheckbox(); }
}

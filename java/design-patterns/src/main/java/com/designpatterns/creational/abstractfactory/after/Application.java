package com.designpatterns.creational.abstractfactory.after;

/** The client depends only on the abstract factory and abstract products. */
public class Application {

    private final Button button;
    private final Checkbox checkbox;

    public Application(GUIFactory factory) {
        this.button = factory.createButton();
        this.checkbox = factory.createCheckbox();
    }

    public String render() {
        return button.paint() + " + " + checkbox.paint();
    }
}

package com.designpatterns.creational.abstractfactory.after;

/** Abstract product B. */
public interface Checkbox {
    String paint();
}

class WindowsCheckbox implements Checkbox {
    @Override
    public String paint() { return "Windows checkbox"; }
}

class MacCheckbox implements Checkbox {
    @Override
    public String paint() { return "Mac checkbox"; }
}

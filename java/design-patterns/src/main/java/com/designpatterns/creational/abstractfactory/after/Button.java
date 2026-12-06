package com.designpatterns.creational.abstractfactory.after;

/** Abstract product A. */
public interface Button {
    String paint();
}

class WindowsButton implements Button {
    @Override
    public String paint() { return "Windows button"; }
}

class MacButton implements Button {
    @Override
    public String paint() { return "Mac button"; }
}

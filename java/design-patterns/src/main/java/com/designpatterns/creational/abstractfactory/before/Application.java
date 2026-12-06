package com.designpatterns.creational.abstractfactory.before;

/**
 * BEFORE: every component creation checks the operating system.
 * <ul>
 *   <li>Nothing stops code from mixing a Windows button with a Mac checkbox.</li>
 *   <li>Supporting a new OS means editing every if/else in the application.</li>
 * </ul>
 */
public class Application {

    private final String os;

    public Application(String os) {
        this.os = os;
    }

    public String renderButton() {
        if ("windows".equals(os)) return new WindowsButton().paint();
        if ("mac".equals(os)) return new MacButton().paint();
        throw new IllegalArgumentException("Unsupported OS: " + os);
    }

    public String renderCheckbox() {
        if ("windows".equals(os)) return new WindowsCheckbox().paint();
        if ("mac".equals(os)) return new MacCheckbox().paint();
        throw new IllegalArgumentException("Unsupported OS: " + os);
    }
}

class WindowsButton { String paint() { return "Windows button"; } }
class MacButton { String paint() { return "Mac button"; } }
class WindowsCheckbox { String paint() { return "Windows checkbox"; } }
class MacCheckbox { String paint() { return "Mac checkbox"; } }

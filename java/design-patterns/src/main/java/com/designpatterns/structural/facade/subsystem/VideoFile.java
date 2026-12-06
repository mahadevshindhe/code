package com.designpatterns.structural.facade.subsystem;

/** Part of a complex third-party video library. */
public record VideoFile(String name) {
    public String extension() {
        return name.substring(name.lastIndexOf('.') + 1);
    }
}

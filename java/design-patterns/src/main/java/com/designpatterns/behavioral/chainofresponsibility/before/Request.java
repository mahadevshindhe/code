package com.designpatterns.behavioral.chainofresponsibility.before;

/** An incoming HTTP-like request. */
public record Request(String token, String role, String path, String body) { }

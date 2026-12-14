package com.sysdesign.caching;

/** What the application calls: each caching strategy implements it differently. */
public interface Store {

    String read(String key);

    void write(String key, String value);
}

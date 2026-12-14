package com.sysdesign.cdn;

/** Anything a cache can fetch from: the origin, or a parent cache tier (origin shield). */
public interface Upstream {

    Response fetch(String url);
}

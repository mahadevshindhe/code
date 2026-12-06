# Proxy

> **Category:** Structural · **Reference:** [refactoring.guru/design-patterns/proxy](https://refactoring.guru/design-patterns/proxy)

## Intent
Provide a substitute or placeholder for another object, to control access to the original.

## Problem (before)
A page calls a slow remote video service on every render, even for the same video.

```java
page.render("42");
page.render("42");
service.calls();   // 2: the same download twice
```

Putting caching into `VideoPage` would mix concerns and need repeating in every other client of the service. The third-party service class itself can't be changed.

## Solution (after)
`CachedVideoService` implements the same `VideoService` interface, wraps the real service, and caches results. Clients receive the proxy instead of the real object and don't change at all.

```java
VideoPage page = new VideoPage(new CachedVideoService(new YouTubeService()));
```

## Structure
```mermaid
classDiagram
    class VideoService {
        <<interface>>
        +downloadVideo(id)
    }
    VideoService <|.. YouTubeService
    VideoService <|.. CachedVideoService
    CachedVideoService --> YouTubeService : delegates
    VideoPage --> VideoService
```

### Kinds of proxy
| Kind | Purpose |
|---|---|
| Caching | Reuse results (this example) |
| Virtual | Create a heavy object lazily |
| Protection | Check access rights before delegating |
| Remote | Represent an object in another process (RMI, gRPC stubs) |
| Logging / metrics | Record calls (Spring AOP, `java.lang.reflect.Proxy`) |

## When to use
- You need lazy initialisation, access control, caching, logging or remote access without changing the real class or its clients.

## Pros and cons
| Pros | Cons |
|---|---|
| Controls the service invisibly to clients | Adds a layer, so responses may be delayed |
| Works even if the real object isn't ready | More classes |
| Open/Closed: new proxies, no client changes | |

**Related:** [Decorator](decorator.md) has the same structure but is composed by the client to add features, while a proxy usually manages its subject's lifecycle. [Adapter](adapter.md) changes the interface, and a proxy keeps it.

## Code
- Before: [`VideoPage.java`](../../src/main/java/com/designpatterns/structural/proxy/before/VideoPage.java), [`YouTubeService.java`](../../src/main/java/com/designpatterns/structural/proxy/before/YouTubeService.java)
- After: [`VideoService.java`](../../src/main/java/com/designpatterns/structural/proxy/after/VideoService.java), [`CachedVideoService.java`](../../src/main/java/com/designpatterns/structural/proxy/after/CachedVideoService.java), [`YouTubeService.java`](../../src/main/java/com/designpatterns/structural/proxy/after/YouTubeService.java), [`VideoPage.java`](../../src/main/java/com/designpatterns/structural/proxy/after/VideoPage.java)
- Tests: [before](../../src/test/java/com/designpatterns/structural/proxy/before/VideoPageTest.java) · [after](../../src/test/java/com/designpatterns/structural/proxy/after/CachedVideoServiceTest.java)

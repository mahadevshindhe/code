# Facade

> **Category:** Structural · **Reference:** [refactoring.guru/design-patterns/facade](https://refactoring.guru/design-patterns/facade)

## Intent
Provide a simplified interface to a library, a framework, or any other complex set of classes.

## Problem (before)
Converting a video needs four classes from a third-party library (`VideoFile`, `CodecFactory`, `BitrateReader`, `AudioMixer`), called in the right order.

```java
VideoFile file = new VideoFile(fileName);
CodecFactory codecs = new CodecFactory();
String buffer = new BitrateReader().read(file, codecs.extract(file));
String converted = reader.convert(buffer, codecs.forFormat(format));
return new AudioMixer().fix(converted);
```

- Every client repeats this orchestration.
- Business code is tightly coupled to library internals, so a library upgrade breaks all clients.

## Solution (after)
`VideoConverter` exposes one method and hides the subsystem.

```java
new VideoConverter().convert("cat.ogg", "mp4");
```

## Structure
```mermaid
classDiagram
    class VideoConverter {
        +convert(fileName, format)
    }
    VideoClient --> VideoConverter
    VideoConverter --> VideoFile
    VideoConverter --> CodecFactory
    VideoConverter --> BitrateReader
    VideoConverter --> AudioMixer
```

## When to use
- You need a simple interface to a complex subsystem.
- You want to structure a subsystem into layers, with a facade as the entry point of each.

## Pros and cons
| Pros | Cons |
|---|---|
| Isolates clients from subsystem complexity | A facade can become a "god object" coupled to everything |
| Library swaps touch one class | |

**Related:** [Adapter](adapter.md) wraps one object to fit an existing interface, while Facade defines a new interface for many objects. [Mediator](../behavioral/mediator.md) also centralises communication, but its colleagues know about it. A facade is often a [Singleton](../creational/singleton.md).

## Code
- Subsystem: [`subsystem/`](../../src/main/java/com/designpatterns/structural/facade/subsystem)
- Before: [`VideoClient.java`](../../src/main/java/com/designpatterns/structural/facade/before/VideoClient.java)
- After: [`VideoConverter.java`](../../src/main/java/com/designpatterns/structural/facade/after/VideoConverter.java), [`VideoClient.java`](../../src/main/java/com/designpatterns/structural/facade/after/VideoClient.java)
- Tests: [before](../../src/test/java/com/designpatterns/structural/facade/before/VideoClientTest.java) · [after](../../src/test/java/com/designpatterns/structural/facade/after/VideoConverterTest.java)

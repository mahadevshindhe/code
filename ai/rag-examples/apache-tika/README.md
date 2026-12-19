# Apache Tika 4.3.0 practice labs

Eight small labs, one Maven module each. Every lab has a `main` you can run, JUnit 5 tests, and a challenge. Sample documents are generated in memory by `Fixtures`, so there is nothing to download.

You need JDK 17 or newer and Maven 3.9. The first build downloads Tika and its parsers.

## Run it

From this directory:

```bash
# All tests, one module at a time
mvn test

# In parallel. Labs 06 and 08 start extra JVMs, so this only helps with RAM to spare
mvn -T 2 test

# One lab's tests
mvn -pl lab04-recursive-embedded -am test

# One lab's program
mvn -q -pl lab01-facade-handlers -am compile exec:java
mvn -q -pl lab02-detection-streams -am compile exec:java
mvn -q -pl lab03-metadata -am compile exec:java
mvn -q -pl lab04-recursive-embedded -am compile exec:java
mvn -q -pl lab05-json-config -am compile exec:java
mvn -q -pl lab06-limits-timeouts -am compile exec:java
mvn -q -pl lab07-custom-parser-language -am compile exec:java
mvn -q -pl lab08-server-pipes -am compile exec:java
```

Keep `-am`: it builds `lab-common`, which every lab uses.

The first PDF parsed on a machine is slow because PDFBox scans your system fonts and caches the result.

## Layout

```text
pom.xml                          versions, BOM import, plugin setup
lab-common/                      Fixtures, pipes configuration, shared Tika dependencies
lab01-facade-handlers/           Tika facade, Markdown/XHTML/text output, limits
lab02-detection-streams/         Detector, TikaInputStream, rewind and spooling
lab03-metadata/                  typed properties, tk: keys, write guards
lab04-recursive-embedded/        RecursiveParserWrapper, custom extractor
lab05-json-config/               TikaLoader, tika-config.json, per-request overrides
lab06-limits-timeouts/           corrupt files, zip bombs, nesting, timeouts
lab07-custom-parser-language/    custom Parser, ParserDecorator, LanguageDetector
lab08-server-pipes/              tika-server over HttpClient, tika-pipes
```

## Maven notes for 4.x

-   `tika-parsers-standard-package` is published as a POM, not a jar. Leave out `<type>pom</type>` and the build fails looking for a jar that does not exist.
-   `tika-bom` manages most modules, but not `tika-server-standard` or `tika-annotation-processor`. Those two need an explicit version.
-   `@TikaComponent` is handled by an annotation processor. Labs 06 and 07 list it under `annotationProcessorPaths` because JDK 23 and later no longer run processors found on the classpath.
-   Tika excludes `poi-ooxml-lite`. It can read Word files, but you cannot create them with POI on the same classpath. `Fixtures.docx()` writes the XML parts itself for that reason.

---

## Lab 01: facade and content handlers

`Lab01Handlers` parses one HTML page four ways. The handler, not the parser, decides the output format.

**Expected output (shortened)**

```text
== Default 4.x handler (Markdown)
Tika Field Notes

# Release plan

- detect
- parse

|Lab|Topic|
|---|---|
|1|Handlers|

== Limits (limit 12 on 50 characters)
facade:             '012345678901' (no signal that text is missing)
BodyContentHandler: Limited[text=012345678901, truncated=true]
```

**Notice**

-   `TikaLoader` gives you a Markdown handler by default. The `Tika` facade still returns plain text.
-   The facade stops at 100,000 characters and does not tell you. `BodyContentHandler` throws, and the text it had already written is still there.
-   Bold text in the HTML does not come through as `**parser**` in Markdown.

**Try breaking it:** parse `Fixtures.pdf(...)` with more than 100,000 characters of text through `new Tika().parseToString(...)`. How would your application find out that text is missing?

## Lab 02: MIME detection and streams

**Expected output (shortened)**

```text
PDF named .txt   -> application/pdf
text named .pdf  -> text/plain
text named .csv  -> text/csv
docx named .zip  -> application/vnd.openxmlformats-officedocument.wordprocessingml.document

passthrough:        IOException: Cannot seek in passthrough mode. Call enableRewind() first. ...
enableRewind first: rewound, next byte is '%'
enableRewind late:  IOException: Cannot enable rewind: position is 4, must be 0. ...
spooling:           hasFile before=false, after=true, size=5, exists after close=false
```

**Notice**

-   Bytes win over the file name. The name can only narrow a compatible type, such as text to CSV.
-   A `TikaInputStream` over a raw `InputStream` starts in passthrough mode. Call `enableRewind()` before the first read. Streams over a `byte[]` or a file can always rewind.
-   `getPath()` writes a temp file that disappears when the stream closes, so never keep the path.

**Try breaking it:** `isSpoofed` reports a Word file named `archive.zip` as spoofed, although a `.docx` really is a zip. Use `TikaLoader.getMediaTypeRegistry().isSpecializationOf(...)` to allow that case while still catching text named `.pdf`.

## Lab 03: metadata and namespaces

**Expected output (shortened)**

```text
custom:Reviewer = [Grace Hopper]
dc:title = [Quarterly Report]
tk:parsed-by = [org.apache.tika.parser.DefaultParser, ...]

tk:content     rejected: Writing reserved key 'tk:content' via the String API is not allowed ...
X-TIKA:content rejected: ...
my-app:owner   accepted
Property and KeyPrefix routes: {crm:tk:content=[harmless here], tk:resource-name=[report.docx]}

== Limiter: maxFieldSize 10
title:     Quart
truncated: true
```

**Notice**

-   `tk:` replaces the 3.x `X-TIKA:` prefix. Both are reserved, so a file cannot forge them.
-   Use a `Property` for keys Tika owns, and `add(KeyPrefix, name, value)` for names from a document.
-   A limit of 10 keeps only five letters: the limiter counts two bytes per character.
-   Create metadata with `Metadata.newInstance(context)`. `new Metadata()` ignores a configured limiter.

**Try breaking it:** `metadata.setTrusted("tk:content", "forged")` succeeds. Which of your own code paths should be allowed to call it?

## Lab 04: recursive parsing and embedded documents

`bundle.zip` holds a Word file, an email with a PDF attached, and a fake `setup.exe`.

**Expected output (shortened)**

```text
depth=0 path=(container) type=application/zip
depth=1 path=/report.docx type=application/vnd.openxmlformats-officedocument.wordprocessingml.document
depth=2 path=/mail.eml/numbers.pdf type=application/pdf
depth=1 path=/mail.eml type=message/rfc822
depth=1 path=/setup.exe type=application/x-msdownload

== Custom extractor: raw bytes, .exe skipped
1:report.docx
2:mail.eml
3:numbers.pdf
```

**Notice**

-   The container is first in the list. After that a child comes before its parent, because it finishes first.
-   `CollectingExtractor` extends `ParsingEmbeddedDocumentExtractor`. Implement the interface from scratch and you lose the depth, count and deadline checks.
-   It calls `enableRewind()` and `rewind()` so the parser can still read the bytes it copied.

**Try breaking it:** rename an entry to `../../evil.txt`, then look at `tk:embedded-resource-path`. This is why the lab never turns an embedded name into a file path.

## Lab 05: JSON configuration and TikaLoader

The configuration is in `lab05-json-config/src/main/resources/tika-config.json`. It replaces the `TikaConfig` XML of earlier versions.

**Expected output (shortened)**

```text
config file (maxPages 1):     page one
PDFParserConfig (maxPages 2): page one page two
JSON (maxPages -1):           page one page two page three

Unknown configuration key(s): [parser]. Valid keys: [...]
```

**Notice**

-   Pass the context from `loadParseContext()` to `parse`, or the `parse-context` section has no effect.
-   `context.set(PDFParserConfig.class, ...)` replaces the configured object. `setJsonConfig("pdf-parser", ...)` merges over it.
-   Build one `TikaLoader` at startup and reuse it. It caches what it loads.

**Try breaking it:** misspell a field inside `pdf-parser`, such as `maxPagez`. Does it fail in `TikaLoader.load`, or later? Compare that with the misspelled top-level key above.

## Lab 06: limits, malformed input and timeouts

**Expected output (shortened)**

```text
corrupt PDF:      TikaException: TIKA-198: Illegal IOException from org.apache.tika.parser.pdf.PDFParser...
half a docx:      finished, zip:salvaged=true
zip with bad PDF: finished
  broken.pdf -> embedded exception recorded
  good.txt -> ok
strict limits:    TikaException: Zip bomb detected!
maxDepth 3:       4 documents, depth-limit-reached=true
parsed 3 attachments, task-deadline-reached=true
fork: status=TIMEOUT, processCrash=true
```

You may see fewer parsed attachments on a slow machine. The stalled fork also logs an ERROR with a stack trace just before it exits. That is the timeout working.

**Notice**

-   "No exception" does not mean "complete". A truncated `.docx` is salvaged and parses without an error, so check `zip:salvaged` and the `tk:exception:` keys.
-   A corrupt attachment is recorded on its own record and its siblings still parse.
-   The zip-bomb check compares characters produced with bytes read. The defaults allow 1000:1 after a million characters, so this lab lowers both.
-   There are two timeouts. `totalTaskTimeoutMillis` covers the whole task, and `progressTimeoutMillis` covers silence.
-   In your own JVM the total timeout is only checked between embedded documents, so it cannot stop a stuck parser. Only a forked parse (pipes or tika-server) can be killed. Use one for untrusted files.

**Try breaking it:** run `parse(slowZip(60_000), "slow.zip", totalTimeout(1000))`. How long does it take, and why not one second?

## Lab 07: custom parser and language detection

`FrontMatterParser` reads a `key: value` header and passes the body to `TXTParser`. `LanguageParser` wraps any parser and records the language of its text in the same pass.

**Expected output (shortened)**

```text
The committe -> 'eng' HIGH
Le comité s' -> 'fra' HIGH
Der Ausschus -> 'deu' HIGH
ok           -> 'diq' LOW

type:        text/x-front-matter
title:       Réunion du mardi
forged key:  forged
language:    fra
```

On Windows, accents may print wrongly in an older console. The tests check the real values.

**Notice**

-   The 4.x `parse` method takes a `TikaInputStream`. The `InputStream` version is gone.
-   `custom-mimetypes.xml` must be at the root of the classpath. The 1.x and 2.x location, `org/apache/tika/mime/`, has been ignored without a warning since 3.0.
-   Language codes have three letters (`eng`, not `en`). Two characters of text still get an answer, so check `isReasonablyCertain()`.

**Try breaking it:** change the glob in `custom-mimetypes.xml` to `*.fm`. FrameMaker already owns it. Read the error, then decide how you would catch this before production.

## Lab 08: tika-server and tika-pipes

The lab starts tika-server from its own classpath on a free port, calls it, and stops it.

Call

Returns

`GET /version`

version text

`PUT /detect`

MIME type

`PUT /tika/md`, `/tika/text`, `/tika/html`, `/tika/xml`

content in that format

`PUT /meta`

JSON metadata for the container

`PUT /rmeta/text`

JSON array, one object per document

To run a server separately, download `tika-server-standard-4.3.0.zip` from [https://tika.apache.org/download.html](https://tika.apache.org/download.html), unzip it, and run `java -jar tika-server-standard-4.3.0.jar`.

**The pipes flow**

```text
your code -- FetchEmitTuple(id, FetchKey, EmitKey) --> PipesParser
                                                          |
                                                          v   forked JVM
                          file-system-fetcher --> parse --> file-system-emitter
                                                          |
your code <-------------- PipesResult(status) ------------+
```

To move to production, change the configuration and keep the flow: use an S3 or HTTP fetcher and an OpenSearch emitter, put the plugin zips in `plugin-roots`, and use `tika-async-cli` for bulk loads.

**Expected output (shortened)**

```text
version: Apache Tika 4.3.0
detect:  application/pdf

broken.pdf -> EMIT_SUCCESS_PARSE_EXCEPTION
numbers.pdf -> EMIT_SUCCESS
report.docx -> EMIT_SUCCESS
wrote ...outbroken.pdf.json
```

**Notice**

-   `isSuccess()` is true for `EMIT_SUCCESS_PARSE_EXCEPTION`. Check the exact status.
-   The default emit strategy, `DYNAMIC`, returns small results to you as `PARSE_SUCCESS` and writes nothing. The lab sets `EMIT_ALL`.
-   `/pipes` and `/async` are off unless you set `allowPipes`, because they let callers read files and reach network resources. Never expose them to untrusted clients.

**Try breaking it:** in `PipesIngest.run`, add a file name that does not exist to the list being parsed. Which status do you get, and do the remaining files still get processed?
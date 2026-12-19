# Docling for a Java architect

Docling turns PDFs, Office files, images and audio into one typed document tree. It is Python plus ML models, so from Java it is always a remote service. Most of the architecture follows from that.

Versions used here: docling-java 0.8.2, docling-serve 1.43.0, JDK 26. Claims come from the source of those releases unless marked **estimate**.

## Run it

```bash
mvn test                          # 14 tests, no Docker needed
mvn verify -Pit                   # real container: 2 GB download, give Docker 8 GB or more

export DOCLING_API_KEY=dev-key    # PowerShell: $env:DOCLING_API_KEY = "dev-key"
docker compose up -d --wait
mvn -q compile exec:java -Dexec.args="report.pdf slides.pptx"
```

| File | What it shows |
|---|---|
| `DoclingGateway` | submit, poll, fetch, with resume, retries and a concurrency bound |
| `Outcome` | sealed result type: converted, archived, stored, failed, lost, still running |
| `DocumentReader` | reading order, provenance, table spans |
| `ConversionKey` | idempotency key |
| `compose.yaml`, `k8s.yaml` | one container; API and workers split over Redis |

---

# 1. Core concepts

## 1.1 DoclingDocument: content in arrays, structure in a tree

```text
DoclingDocument
├─ texts[] tables[] pictures[] groups[]   storage, addressed by JSON pointer: "#/texts/12"
├─ body                                   tree of pointers: this is the reading order
└─ pages{}                                page sizes
```

Each item carries a label, a content layer (`body`, `furniture`, ...) and provenance.

**Trade-off.** Markdown is smaller and any LLM reads it. JSON keeps boxes, spans and structure. Request both and store the JSON as the system of record: you can derive Markdown or new chunks from it later without paying for conversion again.

**Trap.** Do not loop over `texts[]`. On the DocLayNet paper (arXiv 2206.01062) the array holds 463 entries, but Docling's own traversal returns 128 items. The rest is mostly text found *inside* figures, plus page headers and footers. `DocumentReader` applies the same rules.

**Verify.** `DocumentReaderTest.skipsFurnitureAndTextInsidePicturesButKeepsCaptions`.

## 1.2 Reading order and page order

| | Page order (sort by y) | Reading order (Docling) |
|---|---|---|
| How | geometry only | layout model finds regions, then rules order them |
| Two columns | interleaves left and right lines | finishes a column first |
| Cost | almost none | a model run on every page |
| Fails | on every multi-column page | sometimes, on mixed layouts |

Reading order is a prediction. On page 1 of that same paper Docling puts "KEYWORDS" (right column) before "ABSTRACT" (left column). For single-column, born-digital text, a plain extractor such as Tika is much cheaper and often good enough.

**Verify.** `readingOrderIsNotTopToBottomOrder` shows both orders for the same page. Then read ten of your own pages side by side with the output.

## 1.3 Tables and spans

A `TableCell` has a start and end offset for rows and columns, so a header over three columns is one cell. Markdown can only repeat or drop it.

Real output from `docling-real-page.json`, printed by `DocumentReader.rows`:

```text
# enc-layers | # dec-layers | Language  | TEDs        | TEDs        | TEDs        | ...
# enc-layers | # dec-layers | Language  | simple      | complex     | all         | ...
6            | 6            | OTSL HTML | 0.965 0.969 | 0.934 0.927 | 0.955 0.955 | ...
```

The spans are right. The last row is **wrong**: it is two rows (OTSL and HTML) merged into one. Nothing in the response flags it.

| Setting | Gain | Cost |
|---|---|---|
| `table_mode=accurate` (default) | better structure | slower than `fast` |
| `table_cell_matching=true` | exact text from the PDF | breaks if the PDF merges text across columns |
| `do_table_structure=false` | fastest | no grid |

**Verify.** For tables that carry money, check them in code: expected column count, one number per cell, rows that add up to the total.

## 1.4 Pipelines: standard, VLM, ASR

| | Standard | VLM (GraniteDocling) | ASR |
|---|---|---|---|
| Works by | layout model, OCR where needed, TableFormer | one vision model writes the whole page | Whisper and others |
| Text comes from | the PDF itself if it is digital | the model, so it can invent or drop text | the model |
| Use for | born-digital PDFs, most scans | complex scans, formulas, odd layouts | recordings |
| Hardware | CPU is workable | GPU in practice | CPU for small models |

Start with standard. Send a document to the VLM only if standard fails your checks. A wrong digit from a VLM looks exactly like a right one.

Details that bite:

- The stock image holds only `layout tableformer picture_classifier rapidocr easyocr`. The default VLM preset, `granite_docling_v2_500m`, is **not** in it, so `pipeline=vlm` fails until you add it (section 2.5).
- OCR runs on bitmap areas only. `force_ocr=true` replaces good embedded text too. Use it only when the embedded text is garbage.
- Set `ocr_lang`. The default depends on the engine.
- Audio becomes the same document type, but items carry `TrackSource` start and end times instead of a page and box. The stock image has neither ffmpeg nor the Whisper package, so audio needs your own image. docling-java has no `asrPreset` field.

## 1.5 Provenance

Each item has page number, bounding box and character span. With `#/texts/12` it lets a RAG answer highlight its source.

- The origin is usually `BOTTOMLEFT`. To draw in a browser: `top = pageHeight - bbox.t`. Always check `coord_origin`.
- An item split over two pages has two entries.
- DOCX and HTML have no pages, so `page` is null. Cite the heading path there.
- Pointers are positions in one conversion. Reconverting can renumber them, so store `conversionKey + ref`.

## 1.6 Chunking for RAG and agents

| | Hybrid | Hierarchical | Your own, on Markdown |
|---|---|---|---|
| Splits on | structure, then token limits | one chunk per item | text |
| Provenance | yes | yes | lost |
| Needs | a tokenizer that matches your embedding model | nothing | nothing |
| Risk | wrong tokenizer means silent truncation when embedding | many tiny chunks | cuts through tables |

Default to hybrid. Set `tokenizer` to your embedding model and leave `max_tokens` empty so it comes from the tokenizer. Embed `text` (headings included). Set `include_raw_text=true` if you also want the plain text to display.

Chunking by API converts the document again each time. If you expect to tune chunking, convert once, store the JSON, and send that back as a `json_docling` source.

For agents, hand the model headings with their refs and a "read this ref" tool, instead of the whole document.

**Verify.** Assert that each chunk has a page number and `num_tokens` is at most your model's limit. `DoclingServeIT.chunksKeepPagesAndItemRefs` covers the first.

---

# 2. JVM boundary

## 2.1 Topology

| | Sidecar | Shared service | Shared service and queue |
|---|---|---|---|
| Scales with | your app, so you pay for models per pod | its own load | queue depth |
| An OOM hits | your pod | the Docling pool | one worker, and the job is failed |
| Use when | strict isolation, low volume | up to a few requests at once | anything in bulk |

Recommendation: a shared service with the Redis (RQ) engine, and your own queue in front if you already run Kafka or SQS. Avoid the sidecar: a Java pod then requests about 6 GB more memory (**estimate**) and every rollout reloads the models.

Engines inside docling-serve:

| Engine | State lives in | Consequence |
|---|---|---|
| `local` (default) | process memory | a restart loses all tasks, and a second replica answers 404 |
| `rq` | Redis | API replicas are interchangeable |
| `ray` | Redis and a Ray cluster | adds tenant fairness, PDF page slicing, extraction; most to operate |

## 2.2 Always use the async API

`POST /v1/convert/source` waits at most 120 s (`DOCLING_SERVE_MAX_SYNC_WAIT`), then returns 504. **The conversion keeps running.** If you retry the 504, you pay twice. docling-java's read timeout is 30 s by default, so it gives up even sooner.

```text
POST /v1/convert/source/async  -> task_id          store it before you poll
GET  /v1/status/poll/{id}      -> started | success | failure
GET  /v1/result/{id}           -> removed 300 s after the first read
```

- `?wait=20` long polling works only on Ray. Local and RQ ignore it and answer at once, so the client must sleep between polls. `DoclingGateway` does.
- Callbacks avoid polling, but the server will then call any URL a client supplies. Both manifests turn them off.

## 2.3 Payload transport

| Direction | Option | Use when | Cost |
|---|---|---|---|
| In | base64 in JSON | under about 20 MB (**estimate**) | a third larger, held in heap on both sides |
| In | `http` source with a pre-signed GET URL | large files | URL must outlive the queue wait |
| Out | `inbody` | small documents | docling-java reads it all into one String |
| Out | `zip` | several formats, or images | streamed to disk by the client, but built in server memory |
| Out | `presigned_url` | production bulk | needs server-side storage config, links expire |

Traps:

- **Always set `target`.** If you leave it out, the server picks `presigned_url` when artifact storage is on, otherwise `inbody`. An infrastructure change would alter your response type.
- `http` sources refuse private addresses. In-cluster MinIO needs `DOCLINGCORE_ALLOWED_PRIVATE_IPS`. Keep the range narrow, because this is your SSRF guard.
- Links signed with an IAM role die when the role's credentials do, whatever `url_expires_at` says. Use a TTL of 900 s or less and download at once.

Server config for pre-signed output:

```yaml
DOCLING_SERVE_ARTIFACT_STORAGE_ENABLED: "true"
DOCLING_SERVE_ARTIFACT_STORAGE_ENDPOINT: s3.eu-west-1.amazonaws.com
DOCLING_SERVE_ARTIFACT_STORAGE_REGION: eu-west-1
DOCLING_SERVE_ARTIFACT_STORAGE_BUCKET: docling-artifacts
DOCLING_SERVE_ARTIFACT_STORAGE_PRESIGN_TTL_SECONDS: "900"
```

## 2.4 Idempotency, retries, timeouts

docling-serve has no idempotency key. You own it:

```text
key = SHA-256(file bytes + options JSON + server version)
```

The version belongs in the key because new models give new output.

For several replicas, replace the map in `DoclingGateway` with a table:

```sql
create table conversion (
  key        char(64) primary key,
  task_id    text,
  state      text not null,          -- claimed, submitted, done, failed
  result_uri text,
  claimed_at timestamptz not null
);
-- One winner submits. The others read the row.
insert into conversion(key, state, claimed_at) values (?, 'claimed', now()) on conflict do nothing;
```

Let a row stuck in `claimed` for over a minute be taken over: its owner died before storing the id.

| Signal | Action |
|---|---|
| 429, 502, 503, 504, or no response | back off with jitter, then retry |
| 422 | never retry: the request is wrong |
| 404 on a task | submit again: the server forgot it |
| `failure.retryable = true` | submit again, at most 3 times |
| `failure.retryable = false` | dead-letter it |
| `partial_success` | not an error and not a success: decide per use case |

Set timeouts from the inside out, each longer than the last: document 10 min, worker job 30 min, client 15 min of patience followed by "still running", which keeps the task id.

**Verify.** `DoclingGatewayTest` covers every row above except 429 and 502, which share the 503 branch. By hand: in mid-conversion run `docker compose kill && docker compose up -d`. The gateway backs off, gets a 404 and submits again.

## 2.5 Air-gapped models

With `DOCLING_SERVE_ARTIFACTS_PATH` set, as in the stock image, a missing model is an error and not a download. The exception is the **hybrid chunker's tokenizer**. It reads a different variable, `DOCLING_ARTIFACTS_PATH`, and falls back to Hugging Face. Set both:

```dockerfile
FROM ghcr.io/docling-project/docling-serve-cpu:v1.43.0
RUN docling-tools models download -o "$DOCLING_SERVE_ARTIFACTS_PATH" granite_docling_v2_500m \
 && python -c "import os; from docling_core.transforms.chunker.tokenizer.huggingface import download_tokenizer as d; \
d('ibm-granite/granite-embedding-278m-multilingual', os.environ['DOCLING_SERVE_ARTIFACTS_PATH'])"
ENV DOCLING_ARTIFACTS_PATH=/opt/app-root/src/.cache/docling/models HF_HUB_OFFLINE=1
```

| | Baked into the image | Shared volume |
|---|---|---|
| Rollback | models and code move together | can drift apart |
| Pull | larger | smaller |
| Choose for | most teams, and all regulated ones | many large VLMs |

**Verify.** Run with the network off and convert from inside:

```bash
docker build -t docling-airgap . && docker run -d --name d --network none docling-airgap
docker exec d python -c "
import json, urllib.request as u
body = {'sources': [{'kind': 'file', 'filename': 'a.md', 'base64_string': 'IyBIaQoKSGVsbG8='}], 'target': {'kind': 'inbody'}}
r = u.Request('http://localhost:5001/v1/chunk/hybrid/source', json.dumps(body).encode(), {'Content-Type': 'application/json'})
print(u.urlopen(r).read().decode()[:300])"
```

---

# 3. Java 26

Choices and reasons. The code is in `src/main/java`.

| Choice | Why |
|---|---|
| JDK `HttpClient` to submit, docling-java for the rest | `convertSourceAsync` hides the task id (it only logs it), so a crash would orphan the job |
| Virtual threads and blocking code | a conversion is minutes of waiting, and the code stays readable |
| `Semaphore` | virtual threads are free, Docling workers are not: never start more than the server can run |
| Sealed `Outcome`, no `default` branch | a new outcome breaks the build instead of production |
| No `StructuredTaskScope` | still a preview API in JDK 26 |

The heart of it:

```java
return switch (response) {                                   // docling-java's sealed hierarchy
    case InBodyConvertDocumentResponse r -> ...              // parse, and keep partial_success visible
    case ZipArchiveConvertDocumentResponse r -> ...          // stream to disk, named by task id
    case PreSignedUrlConvertResponse r -> ...                // return the links
    case PreSignedUrlConvertDocumentResponse r -> ...        // counts only: you named the target
};
```

docling-java 0.8.2 gotchas:

- It needs Jackson 2 or 3 on the classpath but declares neither.
- It swallows interrupts: `InterruptedException` is wrapped and the flag is lost. The gateway restores it, or shutdown would hang.
- It forces HTTP/1.1 on `http://` URLs because the JDK's HTTP/2 upgrade fails against FastAPI. Do the same in any client you write.
- It has no types for extraction or confidence scores, and no hook for extra headers such as `X-Tenant-Id` on Ray.
- The Testcontainers module waits for `/health`, which answers before the models are loaded. `DoclingServeIT` waits for `/ready`.

**Test split.** A scripted `HttpServer` covers failures on every build in seconds. The container test proves the contract, but is slow, so run it nightly and on version bumps.

---

# 4. Failure modes and FinOps

## 4.1 Sizing

Measure first. These are starting points (**estimates**):

| | Memory | CPU | Note |
|---|---|---|---|
| API pod (RQ) | 1 to 4 Gi | 0.25 | holds results while serving them |
| CPU worker, standard pipeline | 6 Gi | 4 | one conversion at a time |
| GPU worker | 16 Gi and a GPU | 4 to 8 | raise the layout and OCR batch sizes |

The upstream sample manifests use a 4 Gi limit, which is tight for long or scanned files.

Memory multiplies in three places:

- `DOCLING_SERVE_ENG_LOC_NUM_WORKERS` defaults to 2, and each worker loads its own models.
- `DOCLING_SERVE_OPTIONS_CACHE_SIZE` defaults to 2 pipelines. Each different set of options builds another, so use a few fixed option sets.
- `images_scale` defaults to 2.0, which is four times the pixels of 1.0.

**Docker Desktop** runs in a WSL VM that gets half of your RAM by default. On a 16 GB laptop that leaves about 8 GB for everything. Raise it in `%UserProfile%\.wslconfig`, then run `wsl --shutdown`:

```ini
[wsl2]
memory=10GB
```

**Kubernetes.** Keep the memory request equal to the limit, since an OOM kill loses the job. Set no CPU limit but fix the thread counts, otherwise torch sees every core of the node. Scale workers on queue length, not CPU.

**Verify.** Run `docker stats` while converting your worst 20 documents, then set the limit to the peak plus 30 %.

## 4.2 Cold starts

| Cause | Fix |
|---|---|
| Image pull: 2 GB compressed for CPU, 4.8 GB for CUDA | pre-pull on nodes |
| Model load at boot | `startupProbe` on `/ready`, not `/health` |
| First request with other options | send one warm-up request per option set |
| First VLM call | a separate warm pool, or a vLLM server |

Scale to zero suits nightly batches. For interactive use keep one worker warm.

**Verify.** Time the first and second conversion of the same file after a restart.

## 4.3 Large PDFs

Nothing streams page by page: the source is loaded, converted and then exported.

1. Cap input. `MAX_NUM_PAGES` and `MAX_FILE_SIZE` are **unlimited** by default, and the document timeout is 7 days.
2. Pass a URL in and take pre-signed URLs out, so the JVM never holds the file.
3. Over about 200 pages (**estimate**), split with `page_range` and run the parts in parallel.

Splitting isolates failures, but refs restart at `#/texts/0` in every part, tables that cross the cut break, and headings lose their parents. Prefix refs with the part number. Ray can slice for you (`ENABLE_PDF_PAGE_SLICE_FANOUT`).

## 4.4 What it costs

```text
cost per 1,000 pages = hourly price / (pages per second * 3.6)
```

Throughput published by Docling:

| Pipeline | L40S | RTX 5090 | RTX 5070 | CPU, 16 threads |
|---|---|---|---|---|
| Standard, no OCR | 3.1 pages/s | 7.9 | 4.2 | 1.2 to 1.5 |
| Standard with OCR | | 1.6 | 1.1 | |
| VLM, GraniteDocling | 2.4 | 3.8 | 2.0 | |

How to read it:

- At $1 per hour, 3.1 pages/s is $0.09 per 1,000 pages. At 10 % utilisation it is $0.90. **Idle time is the real cost.**
- The RTX 5090 is about 5 times faster than 16 CPU threads on digital PDFs. If your GPU node costs more than 5 times the CPU node, CPU is cheaper.
- OCR cut RTX 5090 throughput from 7.9 to 1.6 pages/s, though on a different document set. Turn it off for files you know are digital.

Savings in order of effect: skip repeats with the key, skip Docling when Tika is enough, turn off OCR for digital files, keep workers busy, then buy GPUs.

## 4.5 Extraction or full conversion

| | Full conversion | Schema-driven extraction |
|---|---|---|
| Returns | the whole document | only your fields, checked against a JSON Schema |
| Use for | RAG, search, audit | invoices, forms, known fields |
| New question later | query the stored JSON | run the model again |
| Needs | CPU is enough | a vision model and the **Ray engine**; others answer 501 |
| Failure | wrong structure | a valid shape with a wrong value |

The schema checks shape, not truth: an invented total still passes.

Recommendation: convert once, store the JSON, then extract fields from it with the LLM you already run. Use Docling's extraction when layout carries the meaning, as in forms, and you already operate Ray.

docling-java has no type for it, so call it directly (1.43.0 or later):

```bash
curl -X POST localhost:5001/v1/extract/source/async \
  -H "X-Api-Key: $DOCLING_API_KEY" -H "Content-Type: application/json" -d '{
  "extraction_spec": {"json_schema": {"type": "object",
    "properties": {"bill_no": {"type": "string"}, "total": {"type": "number"}},
    "required": ["bill_no", "total"]}},
  "sources": [{"kind": "http", "url": "https://example.com/invoice.pdf"}]}'
```

**Verify.** On `compose.yaml` this returns 501, which proves the Ray requirement. In production, recompute totals from the line items.

## 4.6 Security

- There is one shared API key and no per-user rights. Put docling-serve behind your own service, never on the internet.
- Documents are untrusted input to native parsers. Run it without secrets and with egress blocked.
- Text from a document can carry prompt injection. Treat chunks as data in your prompts.

---

# Learn it in this order

1. `mvn test`, then read `DocumentReader` next to `docling-real-page.json`.
2. Start `compose.yaml` and convert ten of your own documents. List what is wrong in each.
3. Kill the container in mid-conversion and follow `DoclingGateway` through the recovery.
4. Measure peak memory and pages per second, and put your prices into 4.4.
5. Only then decide on OCR, VLM, GPUs and Ray.

`docling-real-page.json` is from the [Docling test suite](https://github.com/docling-project/docling) (MIT).

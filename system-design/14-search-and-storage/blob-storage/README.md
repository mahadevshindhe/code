# Blob Storage

> Status: DONE. Notes, runnable code and tests below.

## 1. Concept

Blob (or object) storage keeps **whole files under a key** and serves them over HTTP: Amazon S3, Azure Blob Storage, Google Cloud Storage, or self-hosted S3-compatible systems such as Ceph. You `PUT` an object, `GET` it, `DELETE` it. You cannot edit bytes in the middle; a change writes a new object.

```mermaid
flowchart LR
    subgraph bucket["Bucket: a flat, sorted key space"]
        o1["users/1/avatar.png"]
        o2["users/2/avatar.png"]
        o3["logs/2026/12/24.gz"]
    end
    subgraph obj["One object"]
        k[Key]
        d["Data (bytes)"]
        m["Metadata: content type,<br/>ETag, checksum, tags"]
        v[Version id]
    end
    o1 --> obj
```

| Storage type | Unit | Good for | Example |
|---|---|---|---|
| **Block** | Fixed-size blocks, one machine mounts the disk | Databases, boot volumes | EBS |
| **File** | Directories and files, shared by many machines | Shared folders, legacy applications | EFS, NFS |
| **Object** | Whole objects by key, over HTTP | Images, video, backups, logs, data lakes | S3 |

Terms you need: **bucket** (container with its own policy), **key** (full name; `/` is just a character), **ETag** (fingerprint of the content), **storage class** (price vs access speed), **lifecycle rule** (automatic transition or deletion).

## 2. Why It Matters for an Architect

- **Cheap and practically unlimited:** no disks to size, and S3 is designed for 99.999999999 % (11 nines) durability.
- **Durable is not backed up.** Eleven nines protect against disk failure, not against your own `delete`. That needs versioning, Object Lock or a copy in another account.
- **Bytes should bypass your services.** Presigned URLs let clients talk to the store directly, so a 2 GB upload does not occupy your application.
- **Keep files out of the database:** they bloat backups and replication. Store the file in the bucket, and its key, size, owner and status in a row.
- **Public buckets are a classic data leak.** Access design is part of the architecture.
- **The bill has three parts:** stored GB, requests, and **egress**. For popular downloads egress often dominates, so put a CDN in front.

## 3. Scenario: Flat Namespace

[`ObjectStore.list`](src/main/java/com/sysdesign/blob/ObjectStore.java): listing the root returns `readme.txt` plus the "folders" `logs/` and `users/`. They do not exist; they are key prefixes grouped at the next `/`.

Consequences: "renaming a folder" means copying and deleting every object in it, and listing is slow and paged (1,000 keys per call on S3). **Keep an index of your objects in a database** rather than listing the bucket to find things.

Good keys are unguessable and collision-free, such as `tenant-7/invoices/2026/12/<uuid>.pdf`. Never use the file name supplied by the user as the key.

## 4. Scenario: Versioning

`contract.pdf` is written, overwritten by mistake, then deleted. A normal `GET` finds nothing, yet version `v1` still returns `signed`: a delete only adds a **delete marker** on top.

```mermaid
flowchart LR
    get(["GET contract.pdf → 404"]) --> dm
    subgraph stack["Versions of contract.pdf, newest first"]
        direction LR
        dm["delete marker"] --- v2["v2: oops"] --- v1["v1: signed"]
    end
    getv(["GET contract.pdf?versionId=v1 → 200"]) --> v1
```

Old versions cost money, so pair versioning with a lifecycle rule that expires non-current versions. For ransomware protection and legal retention use **Object Lock** (write once, read many).

## 5. Scenario: Presigned URLs

[`UrlSigner`](src/main/java/com/sysdesign/blob/UrlSigner.java): the service signs *method + key + expiry* with a secret key. The store recomputes the signature, so the client needs no credentials, and changing any part breaks it. In the demo, using the `PUT` URL for a `GET`, for another user's key, or after it expired is refused each time.

```mermaid
sequenceDiagram
    participant C as Client
    participant A as Java service
    participant D as Database
    participant S as Object store
    C->>A: POST /uploads (type, size)
    A->>A: authorize, validate, generate key
    A->>D: insert file (key, PENDING)
    A-->>C: presigned PUT URL, valid 5 min
    C->>S: PUT bytes directly
    S-->>C: 200 + ETag
    S->>A: "object created" event
    A->>S: check real size and type, scan for malware
    A->>D: mark READY
    Note over A,S: files still PENDING after a day are cleaned up
```

A presigned URL is a **bearer token**: whoever has it can use it. Keep the expiry short, don't log it, and authorize the user *before* signing. A plain presigned `PUT` does not limit the upload size; sign the content length, or use a presigned `POST` policy with `content-length-range`.

## 6. Scenario: Multipart Upload

Large objects are sent in parts, in parallel and in any order. A failed part is resent alone, and the object becomes visible only on completion, all at once.

```mermaid
sequenceDiagram
    participant C as Client
    participant S as Object store
    C->>S: CreateMultipartUpload
    S-->>C: uploadId
    par in parallel
        C->>S: UploadPart 1
        S-->>C: ETag 1
    and
        C->>S: UploadPart 2 (damaged)
        S-->>C: ETag 2x
        Note over C: differs from local checksum
        C->>S: UploadPart 2 again
        S-->>C: ETag 2
    and
        C->>S: UploadPart 3
        S-->>C: ETag 3
    end
    C->>S: CompleteMultipartUpload (1..3 + ETags)
    S-->>C: object visible
```

- S3 limits: parts of 5 MiB to 5 GiB (the last may be smaller), at most 10,000 parts. A single `PUT` is limited to 5 GB.
- Choose the part size so that the file fits into 10,000 parts: with 8 MiB parts the maximum is about 78 GiB.
- **Abandoned uploads are invisible but billed.** Add an `AbortIncompleteMultipartUpload` lifecycle rule.
- A multipart ETag is *not* the MD5 of the file (hence the `-3` suffix in the demo). Use the checksum features to verify content.

Downloads have a counterpart: **range requests** (`Range: bytes=6-10`) allow resuming, parallel downloads and video seeking.

## 7. Scenario: Conditional Writes

`If-None-Match: *` creates an object only if the key is free: `worker-a` succeeds and `worker-b` gets `412 Precondition Failed`. `If-Match: <etag>` is the compare-and-swap version for updates. Lakehouse tables rely on such atomic operations for their commits (see [Data Warehouse and Lake](../data-warehouse-and-lake)).

S3 is strongly consistent for reads after writes and for listings (since December 2020). Without a condition, concurrent writers follow *last writer wins*.

## 8. Scenario: Durability and Erasure Coding

[`ErasureCoder`](src/main/java/com/sysdesign/blob/ErasureCoder.java) splits an object into 4 data fragments plus 1 parity fragment on five disks. When one is lost, XOR of the other four rebuilds it.

```mermaid
flowchart LR
    o["Object"] --> e{{encode}}
    e --> d1[("disk 0: data")]
    e --> d2[("disk 1: data")]
    e --> d3[("disk 2: data<br/>LOST")]
    e --> d4[("disk 3: data")]
    e --> p[("disk 4: parity")]
    d1 --> r{{"XOR the survivors"}}
    d2 --> r
    d4 --> r
    p --> r
    r -.->|rebuild| d3
```

| Scheme | Extra storage | Losses survived |
|---|---|---|
| 3 copies | 200 % | 2 |
| 4 + 1 XOR (the demo) | 25 % | 1 |
| 10 + 4 Reed-Solomon | 40 % | 4 |

Erasure coding costs CPU and more disk reads, especially during rebuilds. It suits large, colder objects; small hot data is usually replicated.

## 9. Storage Classes and Lifecycle

```mermaid
stateDiagram-v2
    [*] --> Standard: upload
    Standard --> InfrequentAccess: after 30 days
    InfrequentAccess --> Archive: after 90 days
    Archive --> [*]: delete after 7 years
```

| Tier (S3 name) | Access | Watch out for |
|---|---|---|
| Hot (Standard) | Milliseconds | Highest price per GB |
| Cool (Standard-IA) | Milliseconds | Retrieval fee, 30-day minimum, 128 KB minimum billed size |
| Archive (Glacier Flexible / Deep Archive) | Minutes to about 48 hours | Retrieval fee, 90/180-day minimum |
| Automatic (Intelligent-Tiering) | Moves objects by usage | Small monitoring fee per object |

Use lifecycle rules when you know the access pattern (logs, invoices) and automatic tiering when you don't.

## 10. Trade-offs

| Decision | Option A | Option B |
|---|---|---|
| Upload path | Through the service: full control, uses your bandwidth and threads | Presigned URL: scales; validation happens after the upload |
| Download path | Presigned URL per user: private, poor caching | CDN with signed URLs or cookies: fast, cheaper egress, more setup |
| File in database vs bucket | Database: one transaction, one backup | Bucket: cheap, scalable; row and file can diverge |
| Redundancy | Replication: fast reads and repair, expensive | Erasure coding: cheap, slower repair |
| Region | Single region: simpler, cheaper | Cross-region replication: survives a region loss; asynchronous, twice the storage plus transfer |
| Managed vs self-hosted | S3 / Azure / GCS: nothing to operate, egress cost | Ceph and similar: control and data residency; you own durability |

## 11. Anti-patterns

- **Streaming large files through the application** and holding them in `byte[]`.
- **Public buckets** for convenience. Turn on "Block Public Access" and serve through a CDN.
- **Deleting the row first, or the file first, and hoping for the best.** Mark the row as deleted and let a cleanup job remove the object.
- **Trusting the client's** file name, content type or size.
- **Serving user uploads from your main domain:** an uploaded HTML file becomes stored XSS. Use a separate domain and `Content-Disposition: attachment`.
- **Millions of tiny objects:** request costs dominate. Bundle them.
- **Using a bucket as a database or a queue** by listing it in a loop.

## 12. Design Checklist

- [ ] Bucket private; public access blocked; least-privilege IAM role per service
- [ ] Encryption at rest (SSE-KMS where you need key control) and TLS only
- [ ] Keys generated by the server; metadata in a database
- [ ] Short-lived presigned URLs, issued after authorization
- [ ] Multipart for large files; abandoned uploads cleaned up
- [ ] Uploads validated and scanned before they are served
- [ ] Versioning and lifecycle rules; restore tested
- [ ] CDN for popular content; egress estimated
- [ ] Orphan cleanup in both directions (rows without files, files without rows)

## 13. Code Examples

| Class | Scenario |
|---|---|
| [`ObjectStore`](src/main/java/com/sysdesign/blob/ObjectStore.java) | Prefix listing, versioning, ranges, multipart upload, conditional writes |
| [`UrlSigner`](src/main/java/com/sysdesign/blob/UrlSigner.java) | HMAC-SHA256 presigned URLs with expiry and constant-time comparison |
| [`ErasureCoder`](src/main/java/com/sysdesign/blob/ErasureCoder.java) | Data + parity fragments, rebuild after a loss |
| [`BlobDemo`](src/main/java/com/sysdesign/blob/BlobDemo.java) | Runs all six scenarios |

### Run it

From `14-search-and-storage/`:

```bash
mvn test -pl blob-storage
java -cp blob-storage/target/classes com.sysdesign.blob.BlobDemo
```

### The same with the AWS SDK for Java v2

Illustrative snippets, not compiled in this module.

```java
// Presigned upload: created by the service, used by the browser
PresignedPutObjectRequest presigned = presigner.presignPutObject(p -> p
        .signatureDuration(Duration.ofMinutes(5))
        .putObjectRequest(r -> r.bucket("photos").key(key)
                .contentType("image/png").contentLength(declaredSize)));
String url = presigned.url().toString();

// Large file: the transfer manager handles parts, parallelism and retries
try (S3TransferManager tm = S3TransferManager.create()) {
    tm.uploadFile(u -> u.source(path).putObjectRequest(r -> r.bucket("videos").key(key)))
            .completionFuture().join();
}

// Create only if absent
s3.putObject(r -> r.bucket("jobs").key("42.lock").ifNoneMatch("*"), RequestBody.fromString("worker-a"));
```

In Spring, use Spring Cloud AWS (`S3Template`). For tests, run an S3-compatible container with Testcontainers (LocalStack or MinIO).

---

## 14. Interview Questions

1. **Object, block or file storage?**
   Block for databases (low latency, in-place updates), file for shared directories, object for large amounts of immutable files over HTTP.

2. **How would you design uploads of large videos?**
   The service authorizes and creates a multipart upload with presigned part URLs. The client uploads parts in parallel straight to the bucket. An event starts scanning and transcoding, and the database row moves from PENDING to READY.

3. **How does a presigned URL work, and what are the risks?**
   It carries an HMAC signature over method, key, expiry and more, which the store recomputes. It is a bearer token, so keep it short-lived and sign only after authorizing.

4. **Where do you store file metadata?**
   In a database row: key, owner, size, checksum, status. The bucket cannot be queried by those attributes efficiently.

5. **How do you keep the database and the bucket consistent?**
   There is no shared transaction. Write a PENDING row, upload, then confirm; run a cleanup job for whatever got stuck. A leftover file is harmless, while a row pointing to nothing is a visible bug.

6. **How is 11 nines of durability possible?**
   Fragments with redundancy on many devices in several availability zones, checksums, constant background scrubbing and fast repair.

7. **Durability vs availability?**
   Durability: the data still exists. Availability: you can reach it right now. S3 Standard is designed for 11 nines of the first and 99.99 % of the second.

8. **How do you cut the storage bill?**
   Lifecycle rules to cooler tiers, expiry of old versions and abandoned uploads, compression, bundling of small objects, and a CDN against egress.

9. **Two clients write the same key at the same time. What happens?**
   Last writer wins; objects are never mixed. Use versioning to keep both, or `If-Match` / `If-None-Match` to reject one.

10. **How do you protect backups from ransomware?**
    Versioning plus Object Lock in compliance mode, replicated to a separate account with its own credentials, and regular restore tests.

---

## 15. References

- Amazon S3 User Guide: *Presigned URLs*, *Multipart upload*, *Conditional requests*, *Storage classes*, *Object Lock*
- James Bornholt et al., *Using Lightweight Formal Methods to Validate a Key-Value Storage Node in Amazon S3* (SOSP 2021)
- Cheng Huang et al., *Erasure Coding in Windows Azure Storage* (USENIX ATC 2012)
- Doug Beaver et al., *Finding a Needle in Haystack: Facebook's Photo Storage* (OSDI 2010)
- OWASP *File Upload Cheat Sheet*

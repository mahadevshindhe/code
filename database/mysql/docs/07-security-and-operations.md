# Level 7 – Security and Enterprise Operations

Topics 78–89. Goal: run MySQL as a production service: secure by default, observable, recoverable, and changeable without downtime.

---

## 78. Authentication and authorization

- **Authentication**: who are you? A MySQL account is `'user'@'host'`, so the same user name from different hosts gives different accounts.
- **Authorization**: what may you do? Privileges at the global, database, table, column and routine levels, plus roles.

**Authentication plugins:**

| Plugin | Notes |
|---|---|
| `caching_sha2_password` | **Default** since 8.0. SHA-256 with a server-side cache. Needs TLS, or RSA key exchange, for the first login |
| `mysql_native_password` | Legacy SHA-1. **Disabled by default in 8.4** and removed in 9.0 |
| `authentication_ldap_sasl` / `_simple` | Enterprise: LDAP / Active Directory |
| `authentication_kerberos` | Enterprise |
| `authentication_openid_connect` | 9.x Enterprise |
| Cloud IAM | AWS RDS IAM auth, GCP Cloud SQL IAM, Azure AD: short-lived tokens instead of passwords |
| `auth_socket` | Local OS-user login (admins on the host) |

```sql
CREATE USER 'shop_app'@'10.20.%' IDENTIFIED WITH caching_sha2_password BY 'S3cure!...'
  REQUIRE SSL
  PASSWORD EXPIRE INTERVAL 90 DAY
  FAILED_LOGIN_ATTEMPTS 5 PASSWORD_LOCK_TIME 1
  WITH MAX_USER_CONNECTIONS 200;
```

Connector/J tip: if TLS is off and you see "Public Key Retrieval is not allowed", the fix is to **enable TLS**. `allowPublicKeyRetrieval=true` is a man-in-the-middle risk outside development.

---

## 79. Users, roles and privileges

```sql
-- Roles (8.0+) group privileges
CREATE ROLE 'app_read', 'app_write', 'app_ddl';
GRANT SELECT ON shop.* TO 'app_read';
GRANT INSERT, UPDATE, DELETE ON shop.* TO 'app_write';
GRANT CREATE, ALTER, DROP, INDEX, REFERENCES ON shop.* TO 'app_ddl';

CREATE USER 'shop_app'@'10.20.%'     IDENTIFIED BY '...';
CREATE USER 'shop_migrator'@'10.20.%' IDENTIFIED BY '...';
CREATE USER 'shop_reporting'@'%'      IDENTIFIED BY '...';

GRANT 'app_read', 'app_write' TO 'shop_app'@'10.20.%';
GRANT 'app_read', 'app_write', 'app_ddl' TO 'shop_migrator'@'10.20.%';
GRANT 'app_read' TO 'shop_reporting'@'%';
SET DEFAULT ROLE ALL TO 'shop_app'@'10.20.%', 'shop_migrator'@'10.20.%', 'shop_reporting'@'%';

-- Column-level privilege (no access to email)
GRANT SELECT (id, full_name, country) ON shop.customer TO 'analyst'@'%';

SHOW GRANTS FOR 'shop_app'@'10.20.%' USING 'app_read', 'app_write';
REVOKE DELETE ON shop.* FROM 'app_write';
DROP USER 'old_user'@'%';
```

**Static vs dynamic privileges.** `SUPER` is deprecated and split into fine-grained dynamic privileges: `SYSTEM_VARIABLES_ADMIN`, `REPLICATION_SLAVE_ADMIN`, `CONNECTION_ADMIN`, `BACKUP_ADMIN`, `CLONE_ADMIN` and others.

**Partial revokes** (`partial_revokes=ON`) let you write `GRANT SELECT ON *.*` then `REVOKE SELECT ON mysql.*`.

**Row-level security.** MySQL has none built in. Emulate it with views plus `SQL SECURITY DEFINER` filtered on `CURRENT_USER()` or a session tenant variable, or enforce tenant filters in the app (Hibernate `@TenantId` / filters).

---

## 80. Least privilege principle

**Rules:**
1. **One account per application or service** (and per environment). Never share root.
2. The **runtime app account gets DML only.** DDL belongs to a separate **migration account**, used only by Flyway or Liquibase at deploy time.
3. Reporting and BI accounts are read-only, pointed at **replicas**.
4. Restrict the **host** part to app subnets: `'shop_app'@'10.20.%'`, not `'%'`.
5. No `FILE`, `PROCESS`, `SUPER`, `GRANT OPTION` or `*.*` privileges for apps.
6. Humans get personal, audited accounts, preferably time-boxed (break-glass access through Vault dynamic credentials).
7. Remove anonymous users and the test database (`mysql_secure_installation`).
8. Review grants periodically (an automated report from `information_schema.user_privileges` and `mysql.role_edges`).

```sql
-- Audit: who has dangerous global privileges?
SELECT grantee, privilege_type FROM information_schema.user_privileges
WHERE privilege_type IN ('SUPER','FILE','PROCESS','SHUTDOWN','CREATE USER','GRANT OPTION')
ORDER BY grantee;
```

---

## 81. TLS and encrypted connections

MySQL 8 generates self-signed certificates automatically at startup. For production, use **CA-signed certificates** and enforce TLS.

```ini
[mysqld]
require_secure_transport = ON          # reject non-TLS connections
tls_version = TLSv1.2,TLSv1.3
ssl_ca   = /etc/mysql/tls/ca.pem
ssl_cert = /etc/mysql/tls/server-cert.pem
ssl_key  = /etc/mysql/tls/server-key.pem
```

```sql
ALTER INSTANCE RELOAD TLS;                            -- rotate certs without restart
SHOW STATUS LIKE 'Ssl_cipher';                        -- current session encrypted?
SELECT * FROM performance_schema.status_by_thread WHERE variable_name = 'Ssl_version';
ALTER USER 'shop_app'@'10.20.%' REQUIRE SSL;          -- or REQUIRE X509 for mutual TLS
```

**Java (Connector/J):**
```
jdbc:mysql://db.prod:3306/shop?sslMode=VERIFY_IDENTITY
  &trustCertificateKeyStoreUrl=file:/etc/certs/truststore.p12
  &trustCertificateKeyStorePassword=${TRUSTSTORE_PASSWORD}
```
`sslMode`: `DISABLED` < `PREFERRED` (the default; encrypts but **does not verify**, so it is open to man-in-the-middle) < `REQUIRED` < `VERIFY_CA` < **`VERIFY_IDENTITY`** (verifies the certificate chain and the hostname: use this in production).

Also encrypt replication (`SOURCE_SSL=1`) and Group Replication traffic (`group_replication_ssl_mode`).

---

## 82. Encryption at rest

**InnoDB transparent data encryption (TDE):**
- Two-tier keys: each tablespace has its own key, encrypted with a **master key** held in a **keyring** component.
- Keyring options: `component_keyring_file` (local file; development only), `component_keyring_encrypted_file`, and Enterprise KMS integrations (Oracle Key Vault, AWS KMS, HashiCorp Vault, KMIP).

```sql
-- after configuring a keyring component
ALTER TABLE customer ENCRYPTION = 'Y';
SET PERSIST default_table_encryption = ON;        -- new tables encrypted by default
SET PERSIST innodb_redo_log_encrypt = ON;
SET PERSIST innodb_undo_log_encrypt = ON;
SET PERSIST binlog_encryption = ON;
ALTER INSTANCE ROTATE INNODB MASTER KEY;          -- fast: re-encrypts only tablespace keys
```

Also cover: backups (`xtrabackup --encrypt`, encrypted object storage), the slow and general logs, temporary files, and **disk or volume encryption** (cloud EBS/KMS, LUKS) as the baseline layer.

**Column or application-level encryption** for the most sensitive fields (national IDs, card data): encrypt in Java (AES-GCM, with keys from a KMS) before storing. The DBA cannot read the value, but you lose indexing and searching on that column (use a deterministic hash or blind index for lookups). Prefer a vault or tokenization service for PCI data.

---

## 83. Secrets management

**Never** put DB passwords in Git, container images, or plain `application.yml`.

| Option | Notes |
|---|---|
| **HashiCorp Vault database secrets engine** | **Dynamic, short-lived credentials** per app instance, auto-revoked. Spring Cloud Vault integrates directly |
| AWS Secrets Manager / Azure Key Vault / GCP Secret Manager | Managed rotation; Spring Cloud AWS/Azure/GCP integrations |
| Cloud IAM DB auth | No password at all; tokens expire in about 15 minutes |
| Kubernetes Secrets + External Secrets Operator / CSI driver | Sync from the vault; enable etcd encryption |

```yaml
# Spring Boot + Vault dynamic credentials
spring:
  cloud.vault:
    uri: https://vault:8200
    authentication: KUBERNETES
    database:
      enabled: true
      role: shop-app
      backend: database
  config.import: vault://
# spring.datasource.username/password injected; lease renewed automatically
```

**Rotation without downtime:**
- Dual-password support (8.0.14+): `ALTER USER 'shop_app' IDENTIFIED BY 'new' RETAIN CURRENT PASSWORD;` → roll out the new secret → `ALTER USER 'shop_app' DISCARD OLD PASSWORD;`
- With dynamic credentials, HikariCP's `maxLifetime` must be shorter than the credential lease, so connections are recreated with fresh credentials.

Also: keep secrets out of logs (mask JDBC URLs), and audit secret access.

---

## 84. Auditing and database activity monitoring

**What to audit:** logins (successful and failed), privilege changes, DDL, access to sensitive tables, and admin actions. Compliance frameworks (PCI-DSS, SOX, HIPAA, GDPR) require this.

| Option | Notes |
|---|---|
| **MySQL Enterprise Audit** | JSON/XML logs, filter rules per user or event, log encryption |
| **Percona Audit Log plugin / audit_log_filter** | Free alternative (Percona Server) |
| MariaDB Audit Plugin | Works with some MySQL versions |
| Cloud audit (RDS / Aurora Database Activity Streams, Cloud SQL audit) | Managed, streamed to SIEM |
| General query log | **Not for production**: logs everything, heavy |
| Proxy-level (ProxySQL, DAM tools such as Imperva, Guardium) | Out-of-band monitoring |
| Application audit tables / Hibernate Envers | Business-level "who changed what" (row history) |

```sql
-- Enterprise audit filter example: log connections + DDL + writes on customer table
SELECT audit_log_filter_set_filter('pci', '{
  "filter": { "class": [
    { "name": "connection" },
    { "name": "table_access", "event": { "name": ["insert","update","delete"] } }
  ]}}');
SELECT audit_log_filter_set_user('%', 'pci');
```

Ship audit logs to an **immutable, separate store** (a SIEM such as Splunk or Elastic, or WORM S3) that DBAs cannot modify, and alert on anomalies: off-hours admin logins, mass `SELECT` on PII, privilege grants.

---

## 85. Backup retention policies

Define retention by **business, legal and recovery needs**, not by default settings.

Example policy (GFS: grandfather-father-son):

| Backup | Frequency | Retention | Storage |
|---|---|---|---|
| Binlogs (PITR) | Continuous | 7–14 days | Same region + replicated offsite |
| Full physical | Daily | 14 days | Object storage |
| Weekly full | Weekly | 8 weeks | Object storage (infrequent tier) |
| Monthly full | Monthly | 12 months | Archive tier (Glacier) |
| Yearly / compliance | Yearly | 7+ years (regulatory) | Immutable archive (object lock, WORM) |

**Considerations:**
- **Immutability** (S3 Object Lock, Azure immutable blobs) protects against ransomware and malicious deletion.
- **GDPR "right to erasure" vs backups**: document that erased data expires from backups within the retention window, and re-apply erasures after any restore (keep an erasure log).
- Encryption key retention: if the keys are rotated or deleted, old backups become unreadable. Retain keys for as long as the backups.
- Cost: compress (zstd), use incremental physical backups, and tier storage.
- Automate expiry; manual cleanup always drifts.

---

## 86. Disaster recovery (RPO and RTO)

- **RPO (Recovery Point Objective)**: the maximum acceptable **data loss**, measured in time. "We can lose at most 5 minutes of orders."
- **RTO (Recovery Time Objective)**: the maximum acceptable **downtime**. "Orders must be back within 30 minutes."

```
          RPO                     disaster                 RTO
 ◄──────────────────────────────────┼────────────────────────────────►
 last recoverable point     data lost    │   outage    │ service restored
```

| Architecture | Typical RPO | Typical RTO | Cost |
|---|---|---|---|
| Nightly backups only | ≤ 24 h | Hours (restore time) | $ |
| Backups + binlog archiving (PITR) | Minutes | Hours | $ |
| Async replica, same region | Seconds (lag) | Minutes | $$ |
| Semi-sync / Group Replication (InnoDB Cluster) | ~0 within the region | Seconds | $$$ |
| ClusterSet / async cross-region DR replica | Seconds to minutes (lag) | Minutes (often manual) | $$$ |
| Multi-region active-active (app-level partitioning by region) | ~0 for each home region | Seconds | $$$$ |

**Architect's checklist:**
- Get RPO and RTO **from the business per service** (payments ≠ product reviews).
- Remember that HA (replication) **does not protect against logical errors**: a `DROP TABLE` replicates instantly. You still need backups, PITR, and possibly a **delayed replica** (`SOURCE_DELAY = 3600`).
- Write and **rehearse a runbook**: who declares the disaster, DNS and Router switching, app config, validation, and failback.
- Measure the actual RTO in drills; restore time grows with data size.

---

## 87. Database migration and version upgrades

**Upgrade paths.** MySQL 8.0 → **8.4 LTS** → 9.x LTS (8.0 reached end of life in April 2026). Upgrade **within a series or to the next LTS**; do not skip LTS versions. Downgrades are generally **not supported**, so the rollback plan is to fail back to the old version's replica.

**Pre-checks:**
```bash
mysqlsh -- util check-for-server-upgrade root@db:3306 --target-version=8.4.3
```
It flags removed syntax, `mysql_native_password` users (disabled by default in 8.4), reserved words, deprecated `utf8mb3`, and zero dates.

**Strategies:**

| Strategy | Downtime | Notes |
|---|---|---|
| In-place (stop, swap binaries, start) | Minutes | Simple; the rollback is a restore |
| **Replica-based (rolling)** | Seconds (switchover) | Upgrade replicas first → promote an upgraded replica → upgrade the old primary. Recommended |
| Logical dump and load | Long | Cross-platform or major jumps; also defragments |
| Blue/green (cloud managed: RDS Blue/Green) | Seconds | Managed replication and switchover |

**Test before you upgrade:** run the app test suite against the new version (Testcontainers makes this easy, topic 107), replay production queries (pt-upgrade, ProxySQL mirroring) to catch **plan regressions**, and check Connector/J compatibility.

**Platform migrations** (on-prem → RDS/Aurora, MySQL → other engines): use replication or CDC (AWS DMS, Debezium) for minimal-downtime cutover, plus row-count and checksum validation (`pt-table-checksum`).

---

## 88. Schema evolution

**Online DDL in MySQL 8:**

| Algorithm | Behaviour | Examples |
|---|---|---|
| **INSTANT** | Metadata-only, milliseconds | Add or drop a column (any position, 8.0.29+), rename a column, change a default, extend ENUM |
| **INPLACE** | Rebuilds or updates without blocking DML (brief MDL at start and end) | Add a secondary index, change row format, `OPTIMIZE` |
| **COPY** | Copies the table and blocks writes | Change a column type, change a PK, convert a charset |

```sql
SET SESSION lock_wait_timeout = 5;    -- don't queue traffic behind the MDL
ALTER TABLE orders ADD COLUMN channel VARCHAR(20) NULL, ALGORITHM=INSTANT;
ALTER TABLE orders ADD INDEX idx_channel (channel), ALGORITHM=INPLACE, LOCK=NONE;
```
Specify `ALGORITHM` explicitly: the statement **fails** instead of silently falling back to a blocking copy.

For large tables or `COPY`-class changes, use **online schema-change tools**: `gh-ost` (triggerless, binlog-based, throttles on replica lag) or `pt-online-schema-change` (trigger-based).

**Expand / contract (zero-downtime, backward-compatible changes).** Example: rename `full_name` → `display_name`.

```
1. EXPAND    add display_name (nullable)                       ← migration V5
2. DUAL-WRITE app v2 writes both columns; reads old             ← deploy
3. BACKFILL  batch-copy full_name → display_name                ← job, chunked
4. SWITCH    app v3 reads display_name, still writes both       ← deploy
5. CONTRACT  app v4 stops writing full_name; drop the column    ← migration V8 (later release)
```

**Rules:** every migration must be compatible with **both the current and the previous app version** (rolling deploys and rollbacks). Never rename or drop in one step. Make new columns nullable or give them defaults. Backfill in chunks. Version everything with Flyway or Liquibase (topic 102).

---

## 89. Production monitoring and alerting

**Golden signals for MySQL:**

| Area | Metrics | Alert example |
|---|---|---|
| Availability | `up`, can connect, `read_only` state as expected | Primary unreachable for 30 s |
| Throughput | `Questions`, `Com_select/insert/update/delete`, TPS | Drop of more than 50% vs baseline |
| Latency | p95/p99 query latency (Performance Schema digests, APM) | p99 above the SLO for 5 minutes |
| Connections | `Threads_connected` / `max_connections`, `Threads_running`, `Aborted_connects` | Above 80% of max; `Threads_running` > 2× cores |
| Errors | Deadlocks, lock wait timeouts, error 1040 (too many connections) | Spike |
| InnoDB | Buffer pool hit %, dirty pages, `Innodb_row_lock_waits`, history list length, redo usage | HLL > 1M; hit ratio < 99% |
| Replication | Lag, IO/SQL thread state, GR member state, semi-sync status | Lag > 30 s; a thread stopped; semi-sync OFF |
| Resources | CPU, memory, disk space, IOPS, disk latency | Disk > 80%; growth forecast < 14 days |
| Backups | Last successful backup age, last restore test | No successful backup in 26 h |
| Long transactions | Oldest active transaction age | > 60 s |

**Stack:**
- **Prometheus + `mysqld_exporter` + Grafana** (open source standard), or **PMM** (Percona Monitoring and Management: QAN query analytics plus dashboards), or cloud (CloudWatch / Performance Insights, Datadog DBM).
- **App side:** Micrometer metrics for HikariCP (`hikaricp_connections_active`, `_pending`, `_timeout_total`) plus traces (OpenTelemetry JDBC instrumentation) to tie slow requests to slow SQL.
- **Logs:** the error log (and deadlocks with `innodb_print_all_deadlocks`) and the slow log, shipped to ELK or Loki.

**Alerting hygiene:** alert on **symptoms** (latency, errors, lag) that need human action. Everything else goes to dashboards. Every alert links to a runbook.

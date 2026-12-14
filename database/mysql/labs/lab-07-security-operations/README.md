# Lab 07 – Security and Enterprise Operations (topics 78–89)

Docs: [07-security-and-operations.md](../../docs/07-security-and-operations.md)

Uses the main lab server (`labs/docker-compose.yml`), which already loads the `component_keyring_file` keyring for exercise 7.4.
Reference walkthrough (bash; Git Bash on Windows works):
```bash
cd labs && docker compose up -d
lab-07-security-operations/solutions.sh
```
To log in as one of the lab users yourself (TCP, like an application):
`docker compose exec mysql mysql -h127.0.0.1 -ushop_app -p`

## Exercises

**7.1 Roles and least privilege (topics 78, 79, 80).** Create the roles `app_read`, `app_write` and `app_ddl`, and these accounts:
- `shop_app`: DML only, TLS required, at most 50 connections;
- `shop_migrator`: DML + DDL;
- `shop_reporting`: may read `customer` **except `email`**, plus `orders`;
- `ops`: may connect only from `10.20.%`.

Prove each limit by logging in as each user, and note the error numbers. Then list every account that holds a dangerous global privilege.

**7.2 Brute force (topic 78).** Give a user `FAILED_LOGIN_ATTEMPTS 3 PASSWORD_LOCK_TIME 1`, fail three times, and check whether the right password still works. Unlock it as an admin.

**7.3 TLS (topic 81).** Show the TLS version and cipher of your session. Connect as a `REQUIRE SSL` user with `--ssl-mode=DISABLED`. Turn on `require_secure_transport` and try any non-TLS TCP login. Why do socket logins still work? Which Connector/J `sslMode` do you use in production, and why not the default `PREFERRED`?

**7.4 Encryption at rest (topic 82).** Insert a marker string, flush the table to disk (`FLUSH TABLES ... FOR EXPORT`), and `grep` the `.ibd` file inside the container. Encrypt the table and `grep` again. Now `grep` the current binlog: what does that tell you about the scope of table encryption?

**7.5 Secret rotation (topic 83).** Rotate `shop_app`'s password with `RETAIN CURRENT PASSWORD`, prove that both passwords work during the rollout, then `DISCARD OLD PASSWORD`. Map these steps to a Vault or Secrets Manager rotation and HikariCP `maxLifetime`.

**7.6 Auditing (topic 84).** Community Edition has no audit plugin. Capture one user's activity with a short general-log window (`log_output=TABLE`). Find the failed logins in the error log (`log_error_verbosity=3`), and per-account connection counts in `performance_schema.accounts`. What would you use in production?

**7.7 RTO and RPO (topics 85, 86).** Time a `mysqldump` of `shop` and its restore into a new schema. Using the binlog retention setting, write down this setup's achievable RPO and RTO, and a retention policy (daily, weekly, monthly, yearly) for it.

**7.8 Upgrade readiness (topic 87).** Find the accounts using legacy authentication plugins. Try to create a `mysql_native_password` user on 8.4. For a real 8.0 → 8.4 upgrade, run the checker from MySQL Shell:
`mysqlsh -- util check-for-server-upgrade root@old-host:3306 --target-version=8.4.0`.

**7.9 Schema evolution (topic 88).** On a 200k-row copy of `orders`:
- time an `INSTANT` add column and an `INPLACE, LOCK=NONE` add index;
- try changing `total`'s precision with `ALGORITHM=INSTANT`: what does the error tell you?
- carry out the expand/contract rename `full_name` → `display_name` step by step.

**7.10 Monitoring (topic 89).** Create a least-privilege user for Prometheus `mysqld_exporter`. Write one health-check query that returns: connections used %, threads running, oldest transaction age, history list length, buffer pool hit %, deadlocks, slow queries, and data size. Add an alert threshold for each.

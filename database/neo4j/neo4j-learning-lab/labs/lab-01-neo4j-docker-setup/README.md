# Lab 01: Neo4j with Docker Desktop on Windows

**Goal:** run Neo4j 5.26 Community in Docker, connect over HTTP (the Browser) and over Bolt (the drivers), and prove that data survives a restart.
**Time:** 30 minutes. **Prerequisite:** Windows 10/11 with virtualization enabled.

## 1. Install Docker Desktop

1. Download Docker Desktop for Windows from <https://www.docker.com/products/docker-desktop/>.
2. Run the installer and keep **"Use WSL 2 instead of Hyper-V"** selected. WSL 2 is faster and is the default.
3. Reboot if asked. If Docker reports that WSL is missing, run `wsl --install` in an *administrator* PowerShell, then reboot.

## 2. Start Docker Desktop

Start Docker Desktop from the Start menu and wait until the whale icon says **Engine running**. Then check:

```powershell
docker version          # must show both Client and Server sections
docker compose version  # Docker Compose v2.x
```

## 3. Clone the repository

```powershell
cd $HOME\source
git clone https://github.com/<your-account>/neo4j-learning-for-java-architects.git
cd neo4j-learning-for-java-architects
```

## 4. Configure environment variables

```powershell
Copy-Item .env.example .env
notepad .env        # set NEO4J_PASSWORD to your own value (at least 8 characters)
```

`.env` is listed in `.gitignore`, so the password is never committed. Docker Compose reads `.env` automatically. The Spring Boot app imports the same file, so the password lives in one place.

To use the password in PowerShell commands (for `cypher-shell -p`), load `.env` into the session:

```powershell
Get-Content .env | Where-Object { $_ -match '^\s*[^#].*=' } | ForEach-Object {
    $k, $v = $_ -split '=', 2; Set-Item "env:$($k.Trim())" $v.Trim() }
$env:NEO4J_PASSWORD   # prints your password, so the variables are loaded
```

## 5. Start Neo4j

```powershell
docker compose up -d
```

What happens: Compose pulls `neo4j:5.26-community` (first run only, about 600 MB), creates the named volumes `neo4j-data` and `neo4j-logs`, and starts the container `neo4j-learning`. Ports 7474 (HTTP) and 7687 (Bolt) are published.

## 6. Verify the running container

```powershell
docker compose ps                 # STATUS should become "Up ... (healthy)" after ~15-30 s
docker compose logs -f neo4j      # wait for "Started." then press Ctrl+C
```

Expected log tail:

```
neo4j-learning  | INFO  Bolt enabled on 0.0.0.0:7687.
neo4j-learning  | INFO  HTTP enabled on 0.0.0.0:7474.
neo4j-learning  | INFO  Remote interface available at http://localhost:7474/
neo4j-learning  | INFO  Started.
```

## 7. Open Neo4j Browser

Open <http://localhost:7474>. Connect URL: `neo4j://localhost:7687`, user `neo4j`, and the password from `.env`.

## 8. Connect over Bolt

Neo4j Browser already talks Bolt. To check from the command line, use `cypher-shell`, which ships inside the container:

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD "RETURN 'hello graph' AS greeting;"
```

Expected:

```
greeting
"hello graph"
```

Java applications connect to `bolt://localhost:7687` (a single server) or `neo4j://host:7687` (routing, for clusters). See [docs/02](../../docs/02-neo4j-architecture.md).

## 9. Execute the first Cypher queries

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-01-neo4j-docker-setup/verify-installation.cypher
```

The repository folders `scripts/`, `labs/`, `use-cases/` and `import/` are mounted into the container (see `docker-compose.yml`). That is why `-f /labs/...` works.

Now load the dataset that every later lab uses:

```powershell
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /scripts/01-schema.cypher
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /scripts/02-seed-data.cypher
```

Expected last output (verified):

```
label, nodes
"Address", 6
"Category", 3
"Customer", 6
"Order", 6
"Product", 6
```

## 10. Stop and restart

```powershell
docker compose stop          # stop the container, keep it
docker compose start         # start it again
docker compose restart neo4j # both in one
docker compose down          # remove the container and network; volumes (data) are KEPT
docker compose up -d         # recreate: your data is still there
```

## 11. Verify persistence

```powershell
docker compose down
docker compose up -d
docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD "MATCH (c:Customer) RETURN count(c) AS customers;"
# customers
# 6
```

### `docker compose down` vs `docker compose down -v`

| Command | Container | Network | Named volumes (`neo4j-data`, `neo4j-logs`) |
|---|---|---|---|
| `docker compose down` | removed | removed | **kept**, so your graph survives |
| `docker compose down -v` | removed | removed | **deleted**, so the database is gone for good |

Use `down -v` only when you want a clean database, for example to rerun the labs from scratch. In production, back up first ([docs/12](../../docs/12-backup-and-recovery.md)).

## 12. Troubleshooting

| Symptom | Cause | Fix |
|---|---|---|
| `failed to connect to the docker API at npipe:////./pipe/dockerDesktopLinuxEngine` | Docker Desktop is not running | Start Docker Desktop and wait for "Engine running" |
| `required variable NEO4J_PASSWORD is missing` | No `.env` file | `Copy-Item .env.example .env` |
| Container restarts; log says `Invalid value for password ... must be at least 8 characters` | Password too short | Use 8 or more characters, then `docker compose down -v; docker compose up -d` (the password is only applied to an **empty** database) |
| Login fails after you changed `NEO4J_PASSWORD` | `NEO4J_AUTH` only sets the password on first start | Either change it in Browser with `ALTER CURRENT USER SET PASSWORD FROM 'old' TO 'new'` or recreate the volume with `down -v` |
| `Bind for 0.0.0.0:7474 failed: port is already allocated` | Another Neo4j or app uses the port | Set `NEO4J_HTTP_PORT=17474` / `NEO4J_BOLT_PORT=17687` in `.env` and adjust `NEO4J_URI` |
| Log is full of `chown: ... Read-only file system` | The import folder was mounted `:ro` | Keep `./import` mounted read-write (the entrypoint changes its ownership) |
| Browser shows "WebSocket connection failure" | Wrong connect URL | Use `neo4j://localhost:7687`, not `http://` |
| `docker compose exec` says "container is restarting" | Startup failed | `docker compose logs neo4j --tail 50` and read the first ERROR |
| WSL 2 uses too much memory | Default WSL memory cap | Create `%UserProfile%\.wslconfig` with `[wsl2]` and `memory=6GB` |

## Checkpoint

- [ ] `docker compose ps` shows `healthy`
- [ ] You ran a query in Neo4j Browser **and** via `cypher-shell`
- [ ] The seed data survived `docker compose down` / `up -d`
- [ ] You can explain `down` vs `down -v`

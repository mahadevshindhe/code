// Lab 01 — verify the installation.
// Run in Neo4j Browser (http://localhost:7474) or:
//   docker compose exec neo4j cypher-shell -u neo4j -p $env:NEO4J_PASSWORD -f /labs/lab-01-neo4j-docker-setup/verify-installation.cypher

// 1. Server version and edition. Expected: name "Neo4j Kernel", edition "community", versions ["5.26.x"]
CALL dbms.components() YIELD name, versions, edition
RETURN name, versions, edition;

// 2. Which databases exist? Community has exactly one user database ("neo4j") plus "system".
SHOW DATABASES YIELD name, currentStatus, default
RETURN name, currentStatus, default;

// 3. Your first write and read.
CREATE (g:Greeting {message: 'Hello, graph!', createdAt: datetime()})
RETURN g.message AS message;

MATCH (g:Greeting) RETURN g.message AS message, g.createdAt AS createdAt;

// 4. Persistence check: run "docker compose restart neo4j", then re-run the MATCH above.
//    The node is still there because /data lives in the named volume "neo4j-data".

// 5. Clean up.
MATCH (g:Greeting) DELETE g;

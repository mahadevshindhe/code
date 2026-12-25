# Kong vs Apache APISIX

**Short answer**: both run on Nginx/OpenResty with Lua plugins and are close in core features. They differ in **configuration storage**, **governance** and the **boundary between open source and commercial**.

```mermaid
flowchart LR
  subgraph Kong["Kong OSS"]
    KF["Declarative file"] --> KN["Node, DB-less"]
    KDB[("PostgreSQL")] --> KN2["Node, traditional"]
  end
  subgraph APISIX["Apache APISIX"]
    AD["Admin API"] --> ET[("etcd")] -->|"watch"| AN["Node"]
    AF["apisix.yaml"] --> AN2["Node, standalone"]
  end
```

## Comparison

| Question | Kong OSS | Apache APISIX |
|---|---|---|
| Governance | Kong Inc. | Apache Software Foundation; API7 offers commercial products |
| Configuration | File or PostgreSQL | etcd or file |
| Propagation of changes | Reload of the file, or polling the database | Watch events from etcd |
| OIDC | 💰 Enterprise plugin | ✅ `openid-connect` |
| Rate limiting | ✅ Basic plugin · 💰 advanced | ✅ Three plugins with Redis support |
| Traffic splitting | ✅ Target weights · 💰 canary plugin | ✅ `traffic-split` |
| Plugin languages | Lua, Go, Python, JavaScript | Lua, WASM; Java, Go, Python through plugin runners |
| OSS supply | Official images up to 3.9 | Regular releases |
| Additional operation | None in DB-less mode | etcd cluster |

External plugin runners communicate over a local socket. That adds latency to each call, so measure before using a Java plugin on a critical route.

## Choose Kong when

- file-based, DB-less operation without additional storage is preferred;
- existing knowledge or an Enterprise contract is present.

## Choose APISIX when

- the full feature set must come from an open-source project;
- routes and weights change frequently at runtime;
- the team can operate etcd reliably, or standalone mode is sufficient.

## Same risks

- An openly reachable Admin API means complete takeover of the gateway.
- Lua plugins run in the request path; blocking code stops a worker.
- Default keys and examples from tutorials end up in production.

**Labs**: [Lab 05](../labs/05-kong-api-gateway/README.md), [Lab 06](../labs/06-apisix-api-gateway/README.md)

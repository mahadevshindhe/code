# kong

Kong environment settings and operational notes.

| File | Runs | Purpose |
|---|---|---|
| `start.sh` | In the container | Renders the configuration and starts Kong |
| `render.sh` | In the container | Inserts the API keys from the environment |
| `reload.sh` | On the host | Validates and activates a changed `kong.yml` |

Endpoints, configuration and acceptance criteria: [lab README](../README.md#3-implementation-plan).

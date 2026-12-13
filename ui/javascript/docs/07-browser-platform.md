# 07 — Browser platform

The browser supplies DOM, events, rendering, storage, fetch, workers, and security boundaries.

## DOM and events

The DOM is a tree representation of the document. Events typically capture down the tree, target a node, then bubble upward. Event delegation attaches one handler to a stable ancestor and inspects `event.target`.

## Fetch

`fetch()` rejects for network-level failures, not ordinary HTTP error statuses. Check `response.ok` and status explicitly.

## Browser security

- Same-origin policy restricts cross-origin reads.
- CORS is a server-controlled mechanism for allowing selected cross-origin access.
- CSP reduces the impact of content injection.
- Never insert untrusted strings with `innerHTML`; prefer `textContent` or safe templating.
- Do not store long-lived sensitive credentials in browser-accessible storage without a threat model.

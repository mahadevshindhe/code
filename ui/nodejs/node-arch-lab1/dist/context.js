import { AsyncLocalStorage } from "node:async_hooks";
const storage = new AsyncLocalStorage();
export function runWithContext(ctx, fn) {
    return storage.run(ctx, fn);
}
export function getContext() {
    return storage.getStore() ?? { traceId: "no-trace", startedAtMs: Date.now() };
}
export function logInfo(event, fields = {}) {
    const { traceId } = getContext();
    process.stdout.write(JSON.stringify({ ts: new Date().toISOString(), level: "INFO", traceId, event, ...fields }) + "\n");
}
//# sourceMappingURL=context.js.map
import { AsyncLocalStorage } from "node:async_hooks";

export interface RequestContext {
  traceId: string;
  startedAtMs: number;
}

const storage = new AsyncLocalStorage<RequestContext>();

export function runWithContext<T>(ctx: RequestContext, fn: () => T): T {
  return storage.run(ctx, fn);
}

export function getContext(): RequestContext {
  return storage.getStore() ?? { traceId: "no-trace", startedAtMs: Date.now() };
}

export function logInfo(event: string, fields: Record<string, unknown> = {}): void {
  const { traceId } = getContext();
  process.stdout.write(
    JSON.stringify({ ts: new Date().toISOString(), level: "INFO", traceId, event, ...fields }) + "\n"
  );
}
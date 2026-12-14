// Small, dependency-free async utilities (docs topics 37, 38). Production code would use
// p-limit / cockatiel; these show the mechanics.

/** Run fn over items with at most `limit` calls in flight. Results keep input order. */
export async function mapLimit<T, R>(items: readonly T[], limit: number, fn: (item: T, index: number) => Promise<R>): Promise<R[]> {
  if (!Number.isInteger(limit) || limit < 1) throw new RangeError(`limit must be a positive integer, got ${limit}`);
  const out = new Array<R>(items.length);
  let next = 0;
  const worker = async () => {
    while (next < items.length) {
      const i = next++;                       // safe: no await between read and increment
      out[i] = await fn(items[i]!, i);
    }
  };
  await Promise.all(Array.from({ length: Math.min(limit, items.length) }, worker));
  return out;
}

export class TimeoutError extends Error {
  override readonly name = "TimeoutError";
}

/** Run op with a deadline. op receives a signal that aborts on timeout or when the caller's signal aborts. */
export async function withTimeout<T>(op: (signal: AbortSignal) => Promise<T>, ms: number, signal?: AbortSignal): Promise<T> {
  const timeout = AbortSignal.timeout(ms);
  const combined = signal ? AbortSignal.any([timeout, signal]) : timeout;
  const aborted = new Promise<never>((_, reject) => {
    const onAbort = () => reject(timeout.aborted ? new TimeoutError(`timed out after ${ms} ms`) : combined.reason);
    if (combined.aborted) onAbort(); else combined.addEventListener("abort", onAbort, { once: true });
  });
  return Promise.race([op(combined), aborted]);
}

export interface RetryOptions {
  attempts: number;
  baseMs: number;
  isRetryable: (e: unknown) => boolean;
  sleep?: (ms: number) => Promise<void>;
}

/** Retry with exponential backoff and full jitter. Only for idempotent operations. */
export async function retry<T>(op: (attempt: number) => Promise<T>, opts: RetryOptions): Promise<T> {
  const sleep = opts.sleep ?? ((ms: number) => new Promise<void>(r => setTimeout(r, ms)));
  for (let attempt = 1; ; attempt++) {
    try {
      return await op(attempt);
    } catch (e) {
      if (attempt >= opts.attempts || !opts.isRetryable(e)) throw e;
      await sleep(Math.random() * opts.baseMs * 2 ** (attempt - 1));
    }
  }
}

/** Serialise async work per key, so read-await-write sequences on one key cannot interleave. */
export class KeyedMutex {
  #tails = new Map<string, Promise<unknown>>();
  async run<T>(key: string, fn: () => Promise<T>): Promise<T> {
    const prev = this.#tails.get(key) ?? Promise.resolve();
    const result = prev.then(fn, fn);
    const tail = result.catch(() => undefined);
    this.#tails.set(key, tail);
    try { return await result; }
    finally { if (this.#tails.get(key) === tail) this.#tails.delete(key); }
  }
}

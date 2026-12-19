// Semaphore + StructuredTaskScope.ShutdownOnFailure, in one function.
export async function mapBounded<T, R>(
  items: readonly T[],
  limit: number,
  fn: (item: T, signal: AbortSignal) => Promise<R>,
  parent: AbortSignal,
): Promise<R[]> {
  if (!Number.isInteger(limit) || limit < 1) throw new RangeError('limit must be an integer >= 1');
  const scope = new AbortController();
  const signal = AbortSignal.any([parent, scope.signal]);
  const results = new Array<R>(items.length);
  let next = 0; // no AtomicInteger: nothing can interleave between awaits

  const worker = async () => {
    while (next < items.length) {
      signal.throwIfAborted();
      const i = next++;
      results[i] = await fn(items[i]!, signal);
    }
  };
  const workers = Array.from({ length: Math.min(limit, items.length) }, worker);
  try {
    await Promise.all(workers);
    return results;
  } catch (err) {
    scope.abort(err);                  // cancel siblings...
    await Promise.allSettled(workers); // ...and join them, so no work outlives the call
    throw err;
  }
}

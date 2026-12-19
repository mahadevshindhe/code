// Module 5: CPU offloading & scaling. JVM map: a worker pool ~ a fixed ThreadPoolExecutor with a bounded
// queue and AbortPolicy, except each worker has its own heap and event loop, and messages are copied.
import assert from 'node:assert/strict';
import { monitorEventLoopDelay, performance } from 'node:perf_hooks';
import { setTimeout as sleep } from 'node:timers/promises';
import { isMainThread, parentPort, Worker } from 'node:worker_threads';

function isPrime(n: number): boolean {
  for (let d = 2; d * d <= n; d++) if (n % d === 0) return false;
  return true;
}
function countPrimes(max: number): number {
  let count = 0;
  for (let n = 2; n < max; n++) if (isPrime(n)) count++;
  return count;
}

type Job = { max: number; resolve: (n: number) => void; reject: (e: Error) => void };

// Shown for the mechanics. Use the piscina package in production.
class WorkerPool {
  private readonly idle: Worker[] = [];
  private readonly busy = new Map<Worker, Job>();
  private readonly queue: Job[] = [];
  private readonly maxQueue: number;
  private closed = false;

  constructor(size: number, maxQueue: number) {
    this.maxQueue = maxQueue;
    for (let i = 0; i < size; i++) this.spawn();
  }

  run(max: number): Promise<number> {
    if (this.closed) return Promise.reject(new Error('pool closed'));
    if (this.idle.length === 0 && this.queue.length >= this.maxQueue) {
      return Promise.reject(new Error('pool saturated')); // map to 503 + Retry-After
    }
    return new Promise((resolve, reject) => {
      this.queue.push({ max, resolve, reject });
      this.dispatch();
    });
  }

  async close() {
    this.closed = true;
    for (const job of this.queue.splice(0)) job.reject(new Error('pool closed'));
    await Promise.all([...this.idle, ...this.busy.keys()].map((w) => w.terminate()));
  }

  private spawn() {
    const worker = new Worker(new URL(import.meta.url));
    let cause: Error | undefined;
    worker.on('message', (result: number) => {
      const job = this.busy.get(worker)!;
      this.busy.delete(worker);
      this.idle.push(worker);
      job.resolve(result);
      this.dispatch();
    });
    worker.on('error', (err: Error) => (cause = err)); // 'exit' always follows
    worker.on('exit', () => {
      this.busy.get(worker)?.reject(cause ?? new Error('worker exited'));
      this.busy.delete(worker);
      const i = this.idle.indexOf(worker);
      if (i >= 0) this.idle.splice(i, 1);
      if (!this.closed) {
        this.spawn(); // replace it, or the pool shrinks with every crash
        this.dispatch();
      }
    });
    this.idle.push(worker);
  }

  private dispatch() {
    while (this.idle.length > 0 && this.queue.length > 0) {
      const worker = this.idle.pop()!;
      const job = this.queue.shift()!;
      this.busy.set(worker, job);
      worker.postMessage(job.max);
    }
  }
}

async function measure(label: string, work: () => Promise<unknown>) {
  const lag = monitorEventLoopDelay({ resolution: 10 });
  lag.enable();
  await sleep(30);
  const t = performance.now();
  await work();
  const ms = Math.round(performance.now() - t);
  await sleep(30);
  lag.disable();
  const max = Math.round(lag.max / 1e6);
  console.log(`${label}: ${ms}ms total, worst event-loop delay ${max}ms`);
  return max;
}

async function demo() {
  const N = 700_000;
  const expected = countPrimes(1000);
  const inline = await measure('1. 4 jobs on the event loop', async () => {
    for (let i = 0; i < 4; i++) countPrimes(N);
  });
  const pool = new WorkerPool(4, 4);
  await Promise.all(Array.from({ length: 4 }, () => pool.run(10))); // warm up: workers take time to boot
  const offloaded = await measure('2. 4 jobs on 4 workers     ', () =>
    Promise.all(Array.from({ length: 4 }, () => pool.run(N))),
  );
  assert.ok(offloaded < inline / 2);

  // 3. Saturation is an explicit answer, not a growing queue
  const burst = await Promise.allSettled(Array.from({ length: 12 }, () => pool.run(1000)));
  const ok = burst.filter((r) => r.status === 'fulfilled');
  assert.ok(ok.every((r) => r.value === expected));
  assert.equal(ok.length, 8); // 4 running + 4 queued
  console.log('3. burst of 12 on 4 workers + queue of 4: 8 done, 4 rejected immediately');

  // 4. A crashing job fails alone and the worker is replaced
  await assert.rejects(pool.run(-1), /poison job/);
  assert.equal(await pool.run(1000), expected);
  console.log('4. poison job: rejected alone, pool still serving');
  await pool.close();

  // 5. Horizontal scaling breaks state held in a process: "10 per user" becomes 10 per pod
  const limiter = (store: Map<string, number>) => (user: string) => {
    const used = (store.get(user) ?? 0) + 1;
    store.set(user, used);
    return used <= 10;
  };
  const allowed = (pods: Array<(u: string) => boolean>) =>
    Array.from({ length: 60 }, (_, i) => pods[i % pods.length]!('alice')).filter(Boolean).length;
  const local = allowed([1, 2, 3].map(() => limiter(new Map())));
  const shared = new Map<string, number>(); // stands in for Redis INCR
  const central = allowed([1, 2, 3].map(() => limiter(shared)));
  console.log(`5. limit of 10 across 3 pods: in-process state allowed ${local}, shared state allowed ${central}`);
  assert.deepEqual([local, central], [30, 10]);
}

if (isMainThread) {
  await demo();
} else {
  parentPort!.on('message', (max: number) => {
    if (max < 0) throw new Error('poison job');
    parentPort!.postMessage(countPrimes(max));
  });
}

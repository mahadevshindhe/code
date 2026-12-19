// The production-shaped service used by module 4 and the Dockerfile.
import { createHash, randomUUID } from 'node:crypto';
import { setTimeout as sleep } from 'node:timers/promises';
import Fastify from 'fastify';

type Payment = { account: string; amountCents: number };
type Receipt = { paymentId: string; amountCents: number };
type Options = {
  charge: (p: Payment) => Promise<Receipt>;
  drainDelayMs: number; // how long the load balancer needs to notice readiness = 503
  closeTimeoutMs: number;
  logger?: boolean;
};

const IDEMPOTENCY_TTL_MS = 24 * 60 * 60 * 1000;

export function buildApp({ charge, drainDelayMs, closeTimeoutMs, logger = false }: Options) {
  const app = Fastify({
    logger,
    bodyLimit: 64 * 1024,
    requestTimeout: 10_000,
    ajv: { customOptions: { coerceTypes: false, removeAdditional: false } }, // Fastify's defaults are lenient
  });
  let draining = false;

  // Liveness: is the process able to answer? Never check the database here.
  app.get('/livez', async () => ({ status: 'up' }));
  app.get('/readyz', async (_req, reply) =>
    draining ? reply.code(503).send({ status: 'draining' }) : { status: 'ready' },
  );

  // shortcut: one process only, move to a DB unique constraint or Redis SET NX before running 2+ pods.
  const seen = new Map<string, { hash: string; receipt?: Receipt }>();

  app.post<{ Body: Payment; Headers: { 'idempotency-key': string } }>(
    '/payments',
    {
      schema: {
        headers: {
          type: 'object',
          required: ['idempotency-key'],
          properties: { 'idempotency-key': { type: 'string', minLength: 8, maxLength: 128 } },
        },
        body: {
          type: 'object',
          required: ['account', 'amountCents'],
          additionalProperties: false,
          properties: {
            account: { type: 'string', minLength: 1, maxLength: 64 },
            amountCents: { type: 'integer', minimum: 1 },
          },
        },
      },
    },
    async (req, reply) => {
      const key = req.headers['idempotency-key']; // with real auth, prefix this with the caller's ID
      const hash = createHash('sha256').update(JSON.stringify([req.body.account, req.body.amountCents])).digest('hex');
      const prior = seen.get(key);
      if (prior) {
        if (prior.hash !== hash) return reply.code(422).send({ error: 'key reused with a different body' });
        if (!prior.receipt) return reply.code(409).send({ error: 'original request still in progress' });
        return reply.code(201).header('idempotent-replay', 'true').send(prior.receipt);
      }
      const entry: { hash: string; receipt?: Receipt } = { hash };
      seen.set(key, entry); // no await since get(): atomic on one event loop
      try {
        entry.receipt = await charge(req.body);
      } catch (err) {
        seen.delete(key); // assumes a failed charge had no effect; a timeout needs reconciliation instead
        throw err;
      }
      setTimeout(() => seen.delete(key), IDEMPOTENCY_TTL_MS).unref(); // without a TTL this Map is a leak
      return reply.code(201).send(entry.receipt);
    },
  );

  // server.shutdown=graceful, spelled out.
  let stopping: Promise<void> | undefined;
  const shutdown = () =>
    (stopping ??= (async () => {
      draining = true; // 1. fail readiness while still serving
      await sleep(drainDelayMs); // 2. let the load balancer stop routing here
      const closed = app.close().then(() => true); // 3. refuse new connections, finish in-flight work
      if (!(await Promise.race([closed, sleep(closeTimeoutMs, false, { ref: false })]))) {
        app.server.closeAllConnections(); // 4. hard stop before Kubernetes sends SIGKILL
        await closed;
      }
    })());

  return { app, shutdown };
}

if (import.meta.main) {
  const { app, shutdown } = buildApp({
    charge: async (p) => ({ paymentId: randomUUID(), amountCents: p.amountCents }), // stub provider
    drainDelayMs: 5_000,
    closeTimeoutMs: 15_000, // 5 + 15 stays under the default terminationGracePeriodSeconds of 30
    logger: true,
  });
  for (const signal of ['SIGTERM', 'SIGINT'] as const) process.once(signal, () => void shutdown());
  await app.listen({ host: '0.0.0.0', port: Number(process.env.PORT ?? 3000) });
}

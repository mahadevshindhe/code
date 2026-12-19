// Module 2: Streams & backpressure. JVM map: pipeline() ~ Reactive Streams request(n),
// or a blocking InputStream -> OutputStream copy loop that never buffers the whole file.
import assert from 'node:assert/strict';
import { spawnSync } from 'node:child_process';
import { once } from 'node:events';
import { createReadStream, createWriteStream } from 'node:fs';
import { mkdtemp, readFile, rm, stat } from 'node:fs/promises';
import { createServer, get, type IncomingMessage } from 'node:http';
import type { AddressInfo } from 'node:net';
import { tmpdir } from 'node:os';
import { join } from 'node:path';
import { Readable } from 'node:stream';
import { pipeline } from 'node:stream/promises';
import { setTimeout as sleep } from 'node:timers/promises';
import { fileURLToPath } from 'node:url';

type Row = { id: number; amount: number; note: string };
const ROWS = 300_000;
const MAX_LINE = 1024 * 1024;

// Chunks do not align with lines, so carry the partial tail forward.
async function* lines(chunks: AsyncIterable<string>): AsyncGenerator<string> {
  let tail = '';
  for await (const chunk of chunks) {
    const parts = (tail + chunk).split('\n');
    tail = parts.pop()!;
    if (tail.length > MAX_LINE) throw new Error('line too long'); // one endless line is an OOM too
    yield* parts;
  }
  if (tail) yield tail;
}

async function* keepLarge(source: AsyncIterable<string>): AsyncGenerator<string> {
  for await (const line of lines(source)) {
    const row = JSON.parse(line) as Row; // trusted: we wrote this file. Module 6 covers untrusted input.
    if (row.amount >= 900) yield line + '\n';
  }
}

const streaming = (input: string, output: string) =>
  pipeline(createReadStream(input, 'utf8'), keepLarge, createWriteStream(output));

async function naive(input: string) {
  const rows = (await readFile(input, 'utf8')).split('\n').filter(Boolean).map((l) => JSON.parse(l) as Row);
  return rows.filter((r) => r.amount >= 900).length;
}

async function demo() {
  const dir = await mkdtemp(join(tmpdir(), 'streams-'));
  try {
    const input = join(dir, 'in.ndjson');
    const output = join(dir, 'out.ndjson');
    await pipeline(function* () {
      for (let id = 0; id < ROWS; id++) yield JSON.stringify({ id, amount: id % 1000, note: 'x'.repeat(80) }) + '\n';
    }, createWriteStream(input));
    console.log(`1. input: ${ROWS} rows, ${Math.round((await stat(input)).size / 1e6)}MB`);

    // 2. Same job, same 48MB old generation (~ -Xmx48m): one dies, one does not care about file size
    const run = (mode: string) =>
      spawnSync(process.execPath, ['--max-old-space-size=48', fileURLToPath(import.meta.url), mode, input, output], {
        encoding: 'utf8',
      });
    const bad = run('naive');
    assert.notEqual(bad.status, 0);
    assert.match(bad.stderr, /heap out of memory/);
    console.log('2. naive readFile with a 48MB heap: crashed, heap out of memory');
    const good = run('streaming');
    assert.equal(good.status, 0, good.stderr);
    let kept = 0;
    for await (const _ of lines(createReadStream(output, 'utf8'))) kept++;
    assert.equal(kept, ROWS / 10);
    console.log(`   pipeline() with a 48MB heap: ok, kept ${kept} rows`);
  } finally {
    await rm(dir, { recursive: true, force: true });
  }

  // 3. HTTP: a slow client must slow the producer down, not fill our heap
  let produced = 0;
  let cleanedUp = false;
  async function* endlessExport() {
    try {
      while (true) yield JSON.stringify({ id: produced++, note: 'x'.repeat(1000) }) + '\n';
    } finally {
      cleanedUp = true; // close the DB cursor here
    }
  }
  const server = createServer((_req, res) => {
    res.setHeader('content-type', 'application/x-ndjson');
    pipeline(Readable.from(endlessExport()), res).catch((err: NodeJS.ErrnoException) => {
      if (err.code !== 'ERR_STREAM_PREMATURE_CLOSE') throw err; // client hung up: expected
    });
  }).listen(0, '127.0.0.1');
  await once(server, 'listening');
  const req = get({ host: '127.0.0.1', port: (server.address() as AddressInfo).port });
  req.on('error', () => {}); // we hang up on purpose below
  const [res] = (await once(req, 'response')) as [IncomingMessage]; // never read the body: a stalled client
  let before = -1;
  while (before !== produced) {
    before = produced;
    await sleep(200);
  }
  console.log(`3. stalled client: an endless producer paused itself after ${produced} rows`);

  res.destroy();
  await sleep(100);
  assert.ok(cleanedUp);
  console.log('4. client disconnected: the generator finally block ran, cursor released');
  server.close();
}

const [mode, input, output] = process.argv.slice(2);
if (mode === 'naive') console.log(await naive(input!));
else if (mode === 'streaming') await streaming(input!, output!);
else await demo();

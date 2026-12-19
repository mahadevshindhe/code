import { Readable, Transform } from "node:stream";
import { pipeline } from "node:stream/promises";
import { Writable } from "node:stream";
export async function transformNdjsonLines(lines, onLine) {
    let count = 0;
    const source = Readable.from(lines.map((l) => `${l}\n`), { objectMode: false });
    const normalizer = new Transform({
        transform(chunk, _enc, cb) {
            const text = String(chunk).trim().toUpperCase();
            if (text.length > 0)
                cb(null, `${text}\n`);
            else
                cb();
        },
    });
    const sink = new Writable({
        write(chunk, _enc, cb) {
            count++;
            onLine(String(chunk).trim());
            cb();
        },
    });
    await pipeline(source, normalizer, sink);
    return count;
}
//# sourceMappingURL=streams.js.map
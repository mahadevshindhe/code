import http from "node:http";
import { monitorEventLoopDelay } from "node:perf_hooks";
import { getContext, logInfo, runWithContext } from "./context.js";
import { ConcurrencyLimiter } from "./limiter.js";
import { runCpuHashJob } from "./worker.js";
import { transformNdjsonLines } from "./streams.js";
const PORT = Number(process.env.PORT ?? 8080);
const limiter = new ConcurrencyLimiter(8);
const loopDelay = monitorEventLoopDelay({ resolution: 20 });
loopDelay.enable();
let isDraining = false;
function sendJson(res, status, body) {
    const payload = JSON.stringify(body);
    res.writeHead(status, {
        "content-type": "application/json; charset=utf-8",
        "x-trace-id": getContext().traceId,
    });
    res.end(payload);
}
async function readJsonBody(req, maxBytes = 64_000) {
    const chunks = [];
    let total = 0;
    for await (const chunk of req) {
        const buf = Buffer.isBuffer(chunk) ? chunk : Buffer.from(chunk);
        total += buf.length;
        if (total > maxBytes)
            throw new Error("PAYLOAD_TOO_LARGE");
        chunks.push(buf);
    }
    const raw = Buffer.concat(chunks).toString("utf8");
    return raw ? JSON.parse(raw) : {};
}
const server = http.createServer((req, res) => {
    const traceId = String(req.headers["x-trace-id"] ?? crypto.randomUUID());
    runWithContext({ traceId, startedAtMs: Date.now() }, async () => {
        const method = req.method ?? "GET";
        const url = new URL(req.url ?? "/", `http://localhost:${PORT}`);
        if (isDraining) {
            return sendJson(res, 503, { error: "DRAINING" });
        }
        try {
            if (method === "GET" && url.pathname === "/healthz") {
                return sendJson(res, 200, {
                    status: "ok",
                    eventLoopP99Ms: Number((loopDelay.percentile(99) / 1e6).toFixed(2)),
                    rssMb: Math.round(process.memoryUsage().rss / 1024 / 1024),
                });
            }
            const orderMatch = /^\/orders\/([A-Za-z0-9_-]+)\/summary$/.exec(url.pathname);
            if (method === "GET" && orderMatch) {
                const orderId = orderMatch[1];
                const signal = AbortSignal.timeout(1500);
                const [order, payment] = await Promise.all([
                    limiter.run(async () => {
                        await new Promise((r) => setTimeout(r, 25));
                        if (signal.aborted)
                            throw new Error("TIMEOUT");
                        return { orderId, status: "CONFIRMED", totalCents: 12900 };
                    }),
                    limiter.run(async () => {
                        await new Promise((r) => setTimeout(r, 40));
                        return { state: "CAPTURED" };
                    }),
                ]);
                logInfo("order_summary_served", { orderId });
                return sendJson(res, 200, { order, payment });
            }
            if (method === "POST" && url.pathname === "/jobs/hash") {
                const body = (await readJsonBody(req));
                const iterations = typeof body.iterations === "number" && Number.isInteger(body.iterations)
                    ? Math.min(Math.max(body.iterations, 1), 5_000_000)
                    : 100_000;
                const result = await limiter.run(() => runCpuHashJob({ iterations }));
                logInfo("worker_job_completed", result);
                return sendJson(res, 200, result);
            }
            if (method === "POST" && url.pathname === "/streams/normalize") {
                const body = (await readJsonBody(req));
                const lines = Array.isArray(body.lines) ? body.lines.map(String) : [];
                const normalized = [];
                const count = await transformNdjsonLines(lines, (line) => normalized.push(line));
                return sendJson(res, 200, { count, normalized });
            }
            return sendJson(res, 404, { error: "NOT_FOUND" });
        }
        catch (err) {
            const message = err instanceof Error ? err.message : "INTERNAL_ERROR";
            const status = message === "PAYLOAD_TOO_LARGE" ? 413 : 500;
            logInfo("request_failed", { status, message });
            return sendJson(res, status, { error: message });
        }
    });
});
server.listen(PORT, () => {
    logInfo("server_started", { port: PORT });
});
function shutdown(signal) {
    if (isDraining)
        return;
    isDraining = true;
    logInfo("shutdown_initiated", { signal });
    server.close((err) => {
        if (err) {
            logInfo("shutdown_error", { message: err.message });
            process.exit(1);
        }
        logInfo("shutdown_complete");
        process.exit(0);
    });
    setTimeout(() => {
        logInfo("shutdown_forced_timeout");
        process.exit(1);
    }, 10_000).unref();
}
process.on("SIGTERM", () => shutdown("SIGTERM"));
process.on("SIGINT", () => shutdown("SIGINT"));
//# sourceMappingURL=server.js.map
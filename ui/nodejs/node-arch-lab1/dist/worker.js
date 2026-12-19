import { Worker, isMainThread, parentPort, workerData } from "node:worker_threads";
export function runCpuHashJob(input) {
    return new Promise((resolve, reject) => {
        const worker = new Worker(new URL(import.meta.url), {
            workerData: input,
            execArgv: process.execArgv,
        });
        worker.once("message", resolve);
        worker.once("error", reject);
        worker.once("exit", (code) => {
            if (code !== 0)
                reject(new Error(`Worker exited with code ${code}`));
        });
    });
}
if (!isMainThread) {
    const { iterations } = workerData;
    let checksum = 0;
    for (let i = 1; i <= iterations; i++) {
        checksum = (checksum + ((i * 2654435761) >>> 0)) % 1_000_000_007;
    }
    parentPort?.postMessage({ iterations, checksum });
}
//# sourceMappingURL=worker.js.map
export class ConcurrencyLimiter {
    maxConcurrent;
    active = 0;
    queue = [];
    constructor(maxConcurrent) {
        this.maxConcurrent = maxConcurrent;
        if (maxConcurrent < 1)
            throw new Error("maxConcurrent must be >= 1");
    }
    async run(task) {
        if (this.active >= this.maxConcurrent) {
            await new Promise((resolve) => this.queue.push(resolve));
        }
        this.active++;
        try {
            return await task();
        }
        finally {
            this.active--;
            const next = this.queue.shift();
            if (next)
                next();
        }
    }
}
//# sourceMappingURL=limiter.js.map
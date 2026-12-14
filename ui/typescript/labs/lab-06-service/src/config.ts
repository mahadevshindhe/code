import { z } from "zod";

// Config is a trust boundary (docs topic 39): parse once at startup, fail fast with every problem.
const Env = z.object({
  PORT: z.coerce.number().int().min(0).max(65535).default(3000),
  LOG_LEVEL: z.enum(["debug", "info", "warn", "error"]).default("info"),
  REQUEST_TIMEOUT_MS: z.coerce.number().int().positive().default(2_000),
});
export type Config = z.infer<typeof Env>;

export function loadConfig(env: NodeJS.ProcessEnv = process.env): Config {
  const r = Env.safeParse(env);
  if (!r.success) throw new Error(`invalid configuration:\n${z.prettifyError(r.error)}`);
  return r.data;
}

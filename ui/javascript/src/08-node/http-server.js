import { createServer } from "node:http";

const server = createServer((req, res) => {
  if (req.url === "/health" && req.method === "GET") {
    res.writeHead(200, { "content-type": "application/json" });
    res.end(JSON.stringify({ status: "UP" }));
    return;
  }
  res.writeHead(404, { "content-type": "application/json" });
  res.end(JSON.stringify({ error: "NOT_FOUND" }));
});

server.listen(3000, () => console.log("Listening on http://localhost:3000"));

function shutdown(signal) {
  console.log(`${signal}: shutting down`);
  server.close(error => {
    if (error) process.exitCode = 1;
  });
}
process.on("SIGINT", () => shutdown("SIGINT"));
process.on("SIGTERM", () => shutdown("SIGTERM"));

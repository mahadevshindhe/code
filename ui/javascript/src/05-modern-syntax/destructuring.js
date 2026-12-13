const request = {
  method: "GET",
  headers: { correlationId: "req-123" },
  query: { page: 2, size: 20 }
};

const {
  method,
  headers: { correlationId },
  query: { page = 1, size = 10 }
} = request;

const nextRequest = { ...request, query: { ...request.query, page: page + 1 } };
console.log({ method, correlationId, page, size, nextRequest });

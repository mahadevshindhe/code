fetch("/api/hello")
  .then((response) => response.json())
  .then((data) => (document.querySelector("#message").textContent = data.message));

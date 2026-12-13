const delay = ms => new Promise(resolve => setTimeout(resolve, ms));

async function loadCustomer(id) {
  await delay(20); // simulate I/O
  if (!id) throw new Error("customer id is required");
  return { id, name: "Asha" };
}

try {
  const customer = await loadCustomer("c-101");
  console.log(customer);
} catch (error) {
  console.error("Customer lookup failed:", error.message);
}

const results = await Promise.allSettled([
  loadCustomer("c-1"),
  loadCustomer("")
]);
console.log(results.map(result => result.status));

function calculateDiscount(amount, percentage) {
  if (!Number.isFinite(amount) || amount < 0) {
    throw new RangeError("amount must be a non-negative finite number");
  }
  if (percentage < 0 || percentage > 100) {
    throw new RangeError("percentage must be between 0 and 100");
  }
  return amount * (1 - percentage / 100);
}

try {
  console.log(calculateDiscount(1000, 10));
} catch (error) {
  console.error("Unable to calculate discount:", error.message);
}

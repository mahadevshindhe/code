export function createSequence(start = 0) {
  let current = start;
  return {
    next() { return current++; },
    reset(value = start) { current = value; }
  };
}

const sequence = createSequence(100);
console.log(sequence.next()); // 100
console.log(sequence.next()); // 101
sequence.reset();
console.log(sequence.next()); // 100

# Level 9: dynamic programming

DP applies when subproblems **overlap** and optimal solutions contain **optimal subsolutions**.
Design in this order: state, transition, base case, evaluation order, then space.

| Module | Shows |
|---|---|
| `fundamentals/dp_fundamentals.py` | One recurrence top-down, bottom-up and with rolling state |
| `classic-problems/classic_dp.py` | Knapsack, LCS, edit distance, LIS, recovering the solution |
| `optimization/dp_optimization.py` | Less space, binary-searched transitions, interval and bitmask DP |

| Problem | Time | Space |
|---|---|---|
| Coin change | O(amount x coins) | O(amount) |
| Knapsack | O(n x capacity) | O(n x capacity), or O(capacity) for the value only |
| LCS | O(n x m) | O(n x m) |
| Edit distance | O(n x m) | O(m) |
| LIS | O(n log n) | O(n) |
| Travelling salesman (Held-Karp) | O(2^n n^2) | O(2^n n) |

**Trade-offs.** Memoization visits only reachable states but is limited by recursion depth. Tables
avoid recursion but compute every state. Rolling arrays save memory and lose the ability to
rebuild the solution. Knapsack is pseudo-polynomial, so capacities in cents or bytes can explode.

**Enterprise scenario.** Database optimizers choose join order with interval or bitmask DP, then
switch to heuristics beyond a dozen or so tables because the state space is exponential.

## Exercises (`exercises/dp_solutions.py`)

1. Maximize a sum without taking adjacent items.
2. Decide whether loads split evenly across two hosts.
3. Maximize trading profit with a one-day cooldown, as a state machine.

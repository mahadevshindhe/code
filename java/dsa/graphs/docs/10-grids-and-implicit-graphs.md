# Grids and implicit graphs

Many graph problems never mention a graph. Ask two questions: **what is a vertex (a state), and what is an edge (one move)?** You then generate neighbours when you need them instead of building an adjacency list.

| Problem | Vertex | Edge |
|---|---|---|
| Grid or maze | Cell `(row, col)` | Step to a neighbouring cell |
| Combination lock | 4-digit code | Turn one wheel |
| Word ladder | Word | Change one letter |
| Maze with keys | `(row, col, keys held)` | Step, maybe picking up a key |

```
1 1 0        cell (1,1) has neighbours
1 1 0        (0,1) (2,1) (1,0) (1,2)
0 0 1
```

## Template: grid

```java
static final int[][] DIRECTIONS = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};

static int regionSize(int[][] grid, int row, int col, boolean[][] visited) {
    if (row < 0 || col < 0 || row >= grid.length || col >= grid[0].length) return 0;
    if (visited[row][col] || grid[row][col] == 0) return 0;
    visited[row][col] = true;
    int size = 1;
    for (int[] d : DIRECTIONS) size += regionSize(grid, row + d[0], col + d[1], visited);
    return size;
}
```

Time and space O(rows · cols).

## Tricks

- **Start from the border** when the question is about regions that do or do not touch it.
- **Reverse the search** when many starts share few targets. One search from the targets replaces many from the starts.
- **Add to the state** whatever affects future moves: keys, stops used, walls broken. `visited` must cover the whole state.
- **Number the cells** as `row * cols + col` to use Union-Find on a grid.

## Common mistakes

- Reading `grid[row][col]` before checking the bounds.
- Comparing with `1` when the grid holds the character `'1'`.
- Changing the input grid to mark visits when the caller still needs it.
- Using `int[]` as a key in a `HashSet`. Arrays compare by identity; use a record, a string or a number.

Lab: [Lab02Traversal](../labs/src/main/java/com/graphs/labs/Lab02Traversal.java)

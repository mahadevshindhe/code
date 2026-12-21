"""Back-of-the-envelope sizing for a vector index.

Usage:  python capacity_estimate.py 10_000_000 768
        python capacity_estimate.py 10_000_000 768 --quant int8
"""
import argparse

BYTES_PER_DIM = {"float32": 4, "float16": 2, "int8": 1, "binary": 1 / 8}
HNSW_OVERHEAD = 1.5  # graph links + allocator slack; m=16 adds ~m*2*4 bytes per vector


def estimate_gb(vectors: int, dims: int, quant: str = "float32") -> float:
    return vectors * dims * BYTES_PER_DIM[quant] * HNSW_OVERHEAD / 1e9


if __name__ == "__main__":
    assert round(estimate_gb(10_000_000, 768), 1) == 46.1  # the README's worked example

    p = argparse.ArgumentParser()
    p.add_argument("vectors", type=lambda s: int(s.replace("_", "")))
    p.add_argument("dims", type=int)
    p.add_argument("--quant", choices=BYTES_PER_DIM, default="float32")
    a = p.parse_args()

    for q in BYTES_PER_DIM:
        mark = "  <-" if q == a.quant else ""
        print(f"{q:8} {estimate_gb(a.vectors, a.dims, q):8.1f} GB{mark}")
    print("\nQuantized indexes usually keep float32 originals on disk for rescoring; RAM holds the quantized copy.")

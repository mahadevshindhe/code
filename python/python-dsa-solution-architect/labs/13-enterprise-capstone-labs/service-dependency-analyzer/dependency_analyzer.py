"""Answer architecture questions from a service dependency map.

    python scripts/labs.py \
        13-enterprise-capstone-labs/service-dependency-analyzer/dependency_analyzer.py \
        data/sample/services.json
"""

import json
import sys
from collections.abc import Mapping, Sequence
from pathlib import Path

from graph_model import Graph
from topological_sort import topological_layers
from traversal import bfs_distances, strongly_connected_components


class DependencyAnalyzer:
    """Built from ``{service: [services it depends on]}``."""

    def __init__(self, dependencies: Mapping[str, Sequence[str]]) -> None:
        self._depends_on: Graph[str] = Graph()
        for service, targets in dependencies.items():
            self._depends_on.add_node(service)
            for target in targets:
                self._depends_on.add_edge(service, target)
        self._used_by = self._depends_on.reversed()

    def cycles(self) -> list[set[str]]:
        """Groups of services that cannot be deployed or started independently."""
        return [
            group
            for group in strongly_connected_components(self._depends_on)
            if len(group) > 1 or any(s in self._depends_on.neighbors(s) for s in group)
        ]

    def startup_waves(self) -> list[list[str]]:
        """Dependencies first; each wave can start in parallel. Raises CycleError on cycles."""
        return [sorted(wave) for wave in topological_layers(self._used_by)]

    def blast_radius(self, service: str) -> dict[str, int]:
        """Services affected if this one fails, with their distance from it."""
        affected = bfs_distances(self._used_by, service)
        del affected[service]
        return affected

    def riskiest(self, k: int) -> list[tuple[str, int]]:
        """Services with the most direct and indirect dependents. O(V * (V + E))."""
        radius = [(service, len(self.blast_radius(service))) for service in self._depends_on]
        return sorted(radius, key=lambda item: (-item[1], item[0]))[:k]


if __name__ == "__main__":
    if len(sys.argv) != 2:
        sys.exit("usage: dependency_analyzer.py <services.json>")
    analyzer = DependencyAnalyzer(json.loads(Path(sys.argv[1]).read_text(encoding="utf-8")))
    if found := analyzer.cycles():
        print("cycles:", *(sorted(group) for group in found))
    else:
        for number, wave in enumerate(analyzer.startup_waves(), start=1):
            print(f"wave {number}: {', '.join(wave)}")
    for name, dependents in analyzer.riskiest(3):
        print(f"{name}: {dependents} dependents")

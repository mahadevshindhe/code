"""Run a DAG of async tasks with priorities, bounded concurrency and retries."""

import asyncio
import heapq
from collections.abc import Awaitable, Callable, Iterable
from dataclasses import dataclass
from enum import Enum

from graph_model import Graph
from topological_sort import topological_order


class Status(Enum):
    SUCCEEDED = "succeeded"
    FAILED = "failed"
    SKIPPED = "skipped"  # something upstream failed


@dataclass(frozen=True)
class Task:
    name: str
    action: Callable[[], Awaitable[object]]
    depends_on: tuple[str, ...] = ()
    priority: int = 0  # higher runs first among ready tasks
    retries: int = 0  # only for idempotent actions


class WorkflowScheduler:
    """Validates the DAG up front, then runs it.

    A failed task skips its descendants while independent branches carry on.

    shortcut: state is in memory; persist statuses to resume after a crash (Airflow, Temporal).
    """

    def __init__(self, tasks: Iterable[Task], workers: int = 4) -> None:
        if workers < 1:
            raise ValueError("workers must be at least 1")
        self._workers = workers
        self._tasks: dict[str, Task] = {}
        for task in tasks:
            if task.name in self._tasks:
                raise ValueError(f"duplicate task: {task.name}")
            self._tasks[task.name] = task
        self._graph: Graph[str] = Graph()
        for task in self._tasks.values():
            self._graph.add_node(task.name)
            for dependency in task.depends_on:
                if dependency not in self._tasks:
                    raise ValueError(f"{task.name} depends on unknown task {dependency}")
                self._graph.add_edge(dependency, task.name)
        topological_order(self._graph)  # raises CycleError

    async def run(self) -> dict[str, Status]:
        """Execute every runnable task once and return each task's final status."""
        waiting = {name: len(set(task.depends_on)) for name, task in self._tasks.items()}
        statuses: dict[str, Status] = {}
        ready = [(-self._tasks[name].priority, name) for name, n in waiting.items() if n == 0]
        heapq.heapify(ready)
        running: dict[asyncio.Task[bool], str] = {}

        def finish(name: str, status: Status) -> None:
            pending = [(name, status)]
            while pending:
                name, status = pending.pop()
                statuses[name] = status
                for child in self._graph.neighbors(name):
                    if status is not Status.SUCCEEDED:
                        if child not in statuses:
                            pending.append((child, Status.SKIPPED))
                        continue
                    waiting[child] -= 1
                    if waiting[child] == 0 and child not in statuses:
                        heapq.heappush(ready, (-self._tasks[child].priority, child))

        try:
            while ready or running:
                while ready and len(running) < self._workers:
                    _, name = heapq.heappop(ready)
                    running[asyncio.create_task(self._attempt(self._tasks[name]))] = name
                done, _ = await asyncio.wait(running, return_when=asyncio.FIRST_COMPLETED)
                for future in done:
                    name = running.pop(future)
                    finish(name, Status.SUCCEEDED if future.result() else Status.FAILED)
        finally:
            for future in running:  # only non-empty if the run itself was cancelled
                future.cancel()
        return statuses

    @staticmethod
    async def _attempt(task: Task) -> bool:
        for _ in range(task.retries + 1):
            try:
                await task.action()
                return True
            except Exception as error:
                print(f"task {task.name} failed: {error!r}")
        return False

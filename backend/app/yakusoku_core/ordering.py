"""
Copyright 2026 Yakusoku Contributors

Validates relationship integrity and performs deterministic topological ordering
on franchise graph nodes.
Cross-language parity target: tachiyomi.domain.entries.anime.model.franchise.FranchiseGraphOrdering
"""

from __future__ import annotations

import heapq
import time
from collections import deque
from typing import Collection, List, Optional, Set

from .models import FranchiseDate, FranchiseGraph, FranchiseNode, GraphIntegrity

EXCLUDED_FORMATS = {"MOVIE", "OVA", "SPECIAL", "MUSIC"}
EXCLUDED_TITLE_KEYWORDS = [
    "movie", "gekijouban", "film", "special", "spin-off", "spinoff", "recap", "digest"
]


def is_canon_format(format_str: Optional[str], title: str) -> bool:
    """Determines whether a node is eligible to be treated as a canon mainline season installment."""
    f = (format_str or "").strip().upper()
    if f in EXCLUDED_FORMATS:
        return False
    if f in {"TV", "TV_SHORT"}:
        return True
    t = title.lower()
    if any(keyword in t for keyword in EXCLUDED_TITLE_KEYWORDS):
        return False
    return True


def order_and_validate(
    nodes: Collection[FranchiseNode],
    primary_anilist_id: int,
    seed_anilist_id: Optional[int] = None,
    is_incomplete: bool = False,
    additional_notes: Optional[List[str]] = None,
    canon_candidate_ids: Optional[Set[int]] = None,
) -> FranchiseGraph:
    """Validates graph integrity and sorts canon installments into deterministic topological order."""
    seed_id = seed_anilist_id if seed_anilist_id is not None else primary_anilist_id
    notes = list(additional_notes or [])
    now = int(time.time() * 1000)

    if not nodes:
        return FranchiseGraph(
            franchise_id=f"anilist:{primary_anilist_id}",
            root_anilist_id=primary_anilist_id,
            primary_anilist_id=primary_anilist_id,
            seed_anilist_id=seed_id,
            canon_seasons=[],
            related_media=[],
            integrity=GraphIntegrity.INCOMPLETE if is_incomplete else GraphIntegrity.VALID,
            last_updated_epoch=now,
            validation_notes=notes,
        )

    node_map = {n.anilist_id: n for n in nodes}

    # Reachability traversal from seed node
    reachable: Set[int] = set()
    pending: deque[int] = deque([seed_id])
    while pending:
        curr_id = pending.popleft()
        if curr_id in reachable:
            continue
        reachable.add(curr_id)
        node = node_map.get(curr_id)
        if not node:
            continue
        neighbors = list(node.prequels) + list(node.sequels)
        for other in node_map.values():
            if curr_id in other.prequels or curr_id in other.sequels:
                neighbors.append(other.anilist_id)
        for n_id in neighbors:
            if n_id not in reachable:
                pending.append(n_id)

    missing_reference = is_incomplete
    for node in nodes:
        for p in node.prequels:
            if p not in node_map:
                missing_reference = True
                notes.append(f"Node {node.anilist_id} references uncollected prequel {p}")
        for s in node.sequels:
            if s not in node_map:
                missing_reference = True
                notes.append(f"Node {node.anilist_id} references uncollected sequel {s}")

    # Partition canon vs related
    initial_canon: List[FranchiseNode] = []
    initial_related: List[FranchiseNode] = []
    for node in node_map.values():
        if (
            node.anilist_id in reachable
            and (canon_candidate_ids is None or node.anilist_id in canon_candidate_ids)
            and is_canon_format(node.format, node.title)
        ):
            initial_canon.append(node)
        else:
            initial_related.append(node)

    if not initial_canon:
        fallback_primary = node_map.get(primary_anilist_id)
        if fallback_primary and fallback_primary.anilist_id in reachable:
            canon_nodes = [fallback_primary]
        else:
            canon_nodes = []
        related_nodes = [r for r in initial_related if r.anilist_id != primary_anilist_id]
    else:
        canon_nodes = initial_canon
        related_nodes = initial_related

    canon_ids = {n.anilist_id for n in canon_nodes}

    # 1. Contradictions
    is_conflicted = False
    for u in canon_nodes:
        if u.anilist_id in u.prequels or u.anilist_id in u.sequels:
            is_conflicted = True
            notes.append(f"Self-referencing relation detected on node {u.anilist_id}")

        overlap = set(u.prequels).intersection(set(u.sequels))
        if overlap:
            is_conflicted = True
            notes.append(f"Node {u.anilist_id} lists {overlap} as both prequel and sequel")

        for s in u.sequels:
            target = node_map.get(s)
            if target and u.anilist_id in target.sequels:
                is_conflicted = True
                notes.append(f"Reciprocal sequel contradiction between {u.anilist_id} and {target.anilist_id}")

        for p in u.prequels:
            target = node_map.get(p)
            if target and u.anilist_id in target.prequels:
                is_conflicted = True
                notes.append(f"Reciprocal prequel contradiction between {u.anilist_id} and {target.anilist_id}")

    # 2. Branching
    is_branched = False
    for u in canon_nodes:
        canon_sequels = [s for s in u.sequels if s in canon_ids]
        canon_prequels = [p for p in u.prequels if p in canon_ids]
        if len(set(canon_sequels)) > 1:
            is_branched = True
            notes.append(f"Node {u.anilist_id} branches into multiple sequels: {canon_sequels}")
        if len(set(canon_prequels)) > 1:
            is_branched = True
            notes.append(f"Node {u.anilist_id} references multiple prequels: {canon_prequels}")

    # 3. Directed edges
    adj: dict[int, Set[int]] = {u.anilist_id: set() for u in canon_nodes}
    in_degree: dict[int, int] = {u.anilist_id: 0 for u in canon_nodes}

    for u in canon_nodes:
        for v in u.sequels:
            if v in canon_ids and v != u.anilist_id:
                if v not in adj[u.anilist_id]:
                    adj[u.anilist_id].add(v)
                    in_degree[v] = in_degree.get(v, 0) + 1
        for p in u.prequels:
            if p in canon_ids and p != u.anilist_id:
                if u.anilist_id not in adj[p]:
                    adj[p].add(u.anilist_id)
                    in_degree[u.anilist_id] = in_degree.get(u.anilist_id, 0) + 1

    roots = [u for u in canon_nodes if in_degree.get(u.anilist_id, 0) == 0]
    if len(roots) > 1 and len(canon_nodes) > 1:
        is_branched = True
        notes.append(f"Multiple root nodes detected: {[r.anilist_id for r in roots]}")

    def sort_key(n: FranchiseNode):
        d = n.start_date or FranchiseDate(9999, 99, 99)
        y = n.season_year if n.season_year is not None else 9999
        return (d, y, n.anilist_id)

    # Kahn's algorithm with priority queue
    # Items in heap: (sort_key(node), node.anilist_id, node)
    ready_queue = [(sort_key(r), r.anilist_id, r) for r in roots]
    heapq.heapify(ready_queue)

    sorted_canon: List[FranchiseNode] = []
    while ready_queue:
        _, _, curr = heapq.heappop(ready_queue)
        sorted_canon.append(curr)
        for next_id in adj.get(curr.anilist_id, set()):
            deg = in_degree[next_id] - 1
            in_degree[next_id] = deg
            if deg == 0:
                next_node = node_map[next_id]
                heapq.heappush(ready_queue, (sort_key(next_node), next_node.anilist_id, next_node))

    is_cyclic = False
    if len(sorted_canon) < len(canon_nodes):
        is_cyclic = True
        unranked = len(canon_nodes) - len(sorted_canon)
        notes.append(f"Directed cycle detected among canon nodes ({unranked} unranked nodes)")
        remaining = sorted([n for n in canon_nodes if n not in sorted_canon], key=sort_key)
        sorted_canon.extend(remaining)

    sorted_related = sorted(related_nodes, key=sort_key)

    if is_conflicted:
        integrity = GraphIntegrity.CONFLICTED
    elif is_cyclic:
        integrity = GraphIntegrity.CYCLIC
    elif missing_reference:
        integrity = GraphIntegrity.INCOMPLETE
    elif is_branched:
        integrity = GraphIntegrity.BRANCHED
    else:
        integrity = GraphIntegrity.VALID

    root_id = sorted_canon[0].anilist_id if sorted_canon else primary_anilist_id
    franchise_id = f"anilist:{root_id}"

    return FranchiseGraph(
        franchise_id=franchise_id,
        root_anilist_id=root_id,
        primary_anilist_id=primary_anilist_id,
        seed_anilist_id=seed_id,
        canon_seasons=sorted_canon,
        related_media=sorted_related,
        integrity=integrity,
        last_updated_epoch=now,
        validation_notes=notes,
    )

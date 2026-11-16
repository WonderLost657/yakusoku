"""
Copyright 2026 Yakusoku Contributors

Cross-language parity tests verifying Python yakusoku_core implementation against
Kotlin domain regression suites:
- TitleBasedFranchiseRegressionTest.kt
- FranchiseGraphTraverserTest.kt
- FranchiseCandidateProvenanceTest.kt
"""

import pytest
from app.yakusoku_core import (
    FranchiseDate,
    FranchiseEdge,
    FranchiseNode,
    GraphIntegrity,
    SeasonPart,
    extract_base_franchise_title,
    is_canon_format,
    matches_franchise_title,
    normalize_title,
    order_and_validate,
    parse_season_part,
    strip_release_decorations,
)


def test_base_title_extraction_parity():
    """Exact parity with TitleBasedFranchiseRegressionTest base franchise title extraction."""
    cases = [
        ("Bleach: Thousand-Year Blood War Part 2", "Bleach"),
        ("Ace of Diamond: Act II Second Season", "Ace of Diamond"),
        ("Attack on Titan Season 3 Part 2", "Attack on Titan"),
        ("Re:Zero - Starting Life in Another World - Season 2 Part 2", "Re:Zero"),
        ("Mob Psycho 100 II", "Mob Psycho 100"),
        ("86 Part 2", "86"),
        ("Tokyo 24th Ward", "Tokyo 24th Ward"),
        ("Level 1 Demon Lord and One Room Hero", "Level 1 Demon Lord and One Room Hero"),
        ("Shingeki no Kyojin: The Final Season Part 3", "Shingeki no Kyojin"),
        ("Kimetsu no Yaiba: Yuukaku-hen", "Kimetsu no Yaiba"),
        ("Jujutsu Kaisen 2nd Season", "Jujutsu Kaisen"),
    ]
    for raw, expected in cases:
        assert extract_base_franchise_title(raw) == expected, f"Failed for {raw}"


def test_token_boundary_matching_parity():
    """Exact parity with TitleBasedFranchiseRegressionTest token-boundary title matching."""
    # Valid matches
    assert matches_franchise_title("Bleach", "Bleach")
    assert matches_franchise_title("Bleach: Thousand-Year Blood War", "Bleach")
    assert matches_franchise_title("Bleach: Thousand-Year Blood War Part 2", "Bleach")
    assert matches_franchise_title("Bleach Movie 1: Memories of Nobody", "Bleach")

    # False positives (word in middle or non-boundary prefix)
    assert not matches_franchise_title("Memories of Bleach", "Bleach")
    assert not matches_franchise_title("Bleachless", "Bleach")


def test_strip_release_decorations_parity():
    """Strips release tags such as [Dub], (Sub), (2024), uncensored."""
    assert strip_release_decorations("Solo Leveling (Dub)") == "Solo Leveling"
    assert strip_release_decorations("Solo Leveling [Sub]") == "Solo Leveling"
    assert strip_release_decorations("Chainsaw Man (2022) [Dual Audio]") == "Chainsaw Man"


def test_parse_season_part_parity():
    """Parses season and part numbers from installment names."""
    sp1 = parse_season_part("Attack on Titan Season 3 Part 2")
    assert sp1.season_number == 3
    assert sp1.part_number == 2

    sp2 = parse_season_part("Mob Psycho 100 II")
    assert sp2.season_number == 2
    assert sp2.part_number is None

    sp3 = parse_season_part("Bleach: Thousand-Year Blood War Part 2")
    assert sp3.part_number == 2

    sp4 = parse_season_part("Ace of Diamond Act II")
    assert sp4.season_number == 2


def test_is_canon_format_parity():
    """Matches FranchiseGraphOrdering.isCanonFormat exclusion rules."""
    assert is_canon_format("TV", "Attack on Titan")
    assert is_canon_format("TV_SHORT", "Teekyuu")
    assert not is_canon_format("MOVIE", "Mugen Train")
    assert not is_canon_format("OVA", "Attack on Titan OVA")
    assert not is_canon_format("SPECIAL", "Recap Episode")
    # TV format returns True directly; non-TV format checks title keywords
    assert is_canon_format("TV", "Attack on Titan: Recap Special")
    assert not is_canon_format("ONA", "Attack on Titan: Recap Special")
    assert not is_canon_format(None, "Attack on Titan Movie")


def test_graph_ordering_linear_chain():
    """Exact parity with FranchiseGraphTraverserTest traversal orders linear chain."""
    n1 = FranchiseNode(
        anilist_id=1,
        title="Season 1",
        format="TV",
        sequels=[2],
        start_date=FranchiseDate(2020, 1, 1),
    )
    n2 = FranchiseNode(
        anilist_id=2,
        title="Season 2",
        format="TV",
        prequels=[1],
        sequels=[3],
        start_date=FranchiseDate(2021, 1, 1),
    )
    n3 = FranchiseNode(
        anilist_id=3,
        title="Season 3",
        format="TV",
        prequels=[2],
        start_date=FranchiseDate(2022, 1, 1),
    )

    graph = order_and_validate([n1, n2, n3], primary_anilist_id=1, seed_anilist_id=1)
    assert graph.integrity == GraphIntegrity.VALID
    assert graph.root_anilist_id == 1
    assert [n.anilist_id for n in graph.canon_seasons] == [1, 2, 3]


def test_graph_ordering_bidirectional_from_middle():
    """Exact parity when traversal starts from middle seed node."""
    n1 = FranchiseNode(
        anilist_id=1,
        title="Season 1",
        format="TV",
        sequels=[2],
        start_date=FranchiseDate(2020, 1, 1),
    )
    n2 = FranchiseNode(
        anilist_id=2,
        title="Season 2",
        format="TV",
        prequels=[1],
        sequels=[3],
        start_date=FranchiseDate(2021, 1, 1),
    )
    n3 = FranchiseNode(
        anilist_id=3,
        title="Season 3",
        format="TV",
        prequels=[2],
        start_date=FranchiseDate(2022, 1, 1),
    )

    # Seed is middle node 2
    graph = order_and_validate([n1, n2, n3], primary_anilist_id=2, seed_anilist_id=2)
    assert graph.integrity == GraphIntegrity.VALID
    assert graph.root_anilist_id == 1
    assert [n.anilist_id for n in graph.canon_seasons] == [1, 2, 3]


def test_graph_ordering_detects_branching():
    """Detects branching when a season has multiple canon sequels."""
    n1 = FranchiseNode(anilist_id=1, title="Season 1", format="TV", sequels=[2, 3])
    n2 = FranchiseNode(anilist_id=2, title="Season 2 Branch A", format="TV", prequels=[1])
    n3 = FranchiseNode(anilist_id=3, title="Season 2 Branch B", format="TV", prequels=[1])

    graph = order_and_validate([n1, n2, n3], primary_anilist_id=1)
    assert graph.integrity == GraphIntegrity.BRANCHED


def test_graph_ordering_detects_cycle():
    """Detects cycles when cyclic relationships exist."""
    n1 = FranchiseNode(anilist_id=1, title="Season 1", format="TV", sequels=[2])
    n2 = FranchiseNode(anilist_id=2, title="Season 2", format="TV", sequels=[1])

    graph = order_and_validate([n1, n2], primary_anilist_id=1)
    # Reciprocal sequel triggers conflicted, cycle triggers cyclic
    assert graph.integrity in {GraphIntegrity.CONFLICTED, GraphIntegrity.CYCLIC}


def test_disconnected_stale_node_pruned_by_reachability():
    """Parity with FranchiseIdentityRegressionTest disconnected stale cache entry removal."""
    n1 = FranchiseNode(anilist_id=10, title="Classroom of the Elite", format="TV", sequels=[20])
    n2 = FranchiseNode(anilist_id=20, title="Classroom of the Elite II", format="TV", prequels=[10])
    # Node 99 is a stale, completely disconnected item
    n_stale = FranchiseNode(anilist_id=99, title="Unrelated Show", format="TV")

    graph = order_and_validate([n1, n2, n_stale], primary_anilist_id=10, seed_anilist_id=10)
    canon_ids = [n.anilist_id for n in graph.canon_seasons]
    assert 99 not in canon_ids
    assert canon_ids == [10, 20]

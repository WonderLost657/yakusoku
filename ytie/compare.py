"""Compile isolated JVM test variants without production hooks. Run from repo root."""

import os
import subprocess
import tempfile
from pathlib import Path

root = Path.cwd()
domain = Path("domain/src/main/java/tachiyomi/domain")
service = domain / "tasterank/service"


def original(path):
    return subprocess.check_output(["git", "show", "10b6603fc:" + str(path)], text=True)


def generate(tmp):
    # Old structured metadata parsing used the same registry with per-call regex compilation.
    registry = original(domain / "contentsense/model/ContentTaxonomy.kt")
    registry = registry[registry.index("object ContentTaxonomyRegistry") :]
    (tmp / "Registry.kt").write_text(
        "package trial.old\nimport tachiyomi.domain.contentsense.model.*\n" + registry
    )
    extractor = original(domain / "contentsense/service/SemanticFeatureExtractor.kt")
    (tmp / "Extractor.kt").write_text(
        "package trial.old\nimport tachiyomi.domain.contentsense.model.*\nimport tachiyomi.domain.contentsense.service.*\nimport kotlin.math.sqrt\n"
        + extractor[extractor.index("class SemanticFeatureExtractor") :]
    )
    for mode in ["old", "rust"]:
        files = ["TasteRankEngine", "ReadingRank"]
        if mode == "old":
            files.append("TasteRankReranker")
        for name in files:
            path = service / (name + ".kt")
            text = (
                original(path)
                if mode == "old"
                else path.read_text().replace("TasteRankReranker", "HostMmr")
            )
            text = text.replace(
                "package tachiyomi.domain.tasterank.service",
                f"package trial.{mode}\nimport tachiyomi.domain.tasterank.service.*",
            )
            if mode == "old":
                text = text.replace(
                    "import tachiyomi.domain.contentsense.service.SemanticFeatureExtractor",
                    "",
                )
            (tmp / (mode + name + ".kt")).write_text(text)
    (tmp / "HostMmr.kt").write_text(Path("ytie/HostMmr.kt").read_text())
    benchmark = Path(
        str(domain).replace("src/main", "src/test")
        + "/tasterank/VelocityBenchmarkTest.kt"
    ).read_text()
    benchmark = benchmark.replace(
        "class VelocityBenchmarkTest", "class ComparisonTest"
    ).replace(
        "import org.junit.jupiter.api.Test",
        "import org.junit.jupiter.api.Test\nimport trial.old.rankReadingCatalog as oldRank\nimport trial.rust.rankReadingCatalog as rustRank",
    )
    benchmark = (
        benchmark[: benchmark.index("        for (n in listOf")]
        + benchmark[benchmark.index("        val events =") :]
    )
    benchmark = (
        benchmark[: benchmark.index("        val sense =")]
        + """        val profile = readingProfile(events, choices, emptyMap(), now)
        val engine = TasteRankEngine()
        val old = trial.old.TasteRankEngine()
        val rust = trial.rust.TasteRankEngine()
    """
        + benchmark[benchmark.index("    for (n in listOf(100, 240") :]
    )
    benchmark = (
        benchmark[: benchmark.index("            val pool =")]
        + Path("ytie/comparison.kt.txt").read_text()
    )
    (tmp / "ComparisonTest.kt").write_text(benchmark)


if __name__ == "__main__":
    subprocess.run(
        ["cargo", "build", "--release", "--locked", "--offline", "--example", "mmr"],
        cwd="native",
        check=True,
    )
    with tempfile.TemporaryDirectory() as directory:
        tmp = Path(directory)
        generate(tmp)
        init = tmp / "init.gradle"
        init.write_text(
            "beforeProject { p -> if (p.path == ':domain') p.pluginManager.withPlugin('com.android.library') { p.android.sourceSets.test.java.srcDir('"
            + directory
            + "') } }"
        )
        subprocess.run(
            [
                "./gradlew",
                "--offline",
                "--max-workers=1",
                "--no-parallel",
                "-I",
                str(init),
                ":domain:testDebugUnitTest",
                "--tests",
                "*ComparisonTest",
                "--rerun",
            ],
            env=dict(
                os.environ,
                VELOCITY_BENCH="1",
                YTIE_MMR=str(root / "native/target/release/examples/libmmr.so"),
            ),
            check=True,
        )

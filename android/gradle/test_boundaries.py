"""Exercise the production Gradle check with throwaway, SDK-free projects."""
from pathlib import Path
import os
import subprocess
import tempfile

ANDROID = Path(__file__).resolve().parents[1]
WRAPPER = ANDROID / ("gradlew.bat" if os.name == "nt" else "gradlew")


def check(root, *messages):
    result = subprocess.run(
        [str(WRAPPER), "--offline", "--console=plain", ":check"],
        cwd=root, capture_output=True, text=True, errors="replace",
    )
    output = result.stdout + result.stderr
    if result.returncode == 0 or any(message not in output for message in messages):
        raise RuntimeError(output)
    print("Blocked as expected:", *messages)


def main():
    with tempfile.TemporaryDirectory() as folder:
        root = Path(folder)
        (root / "settings.gradle").write_text(
            "rootProject.name = 'boundaryTest'\ninclude ':feature:feed', ':feature:daily'\n"
        )
        (root / "build.gradle").write_text(
            "allprojects { apply plugin: 'java' }\n"
            f"apply from: '{(ANDROID / 'gradle/boundaries.gradle.kts').as_posix()}'\n"
        )
        feed = root / "feature/feed"
        daily = root / "feature/daily"
        (feed / "src").mkdir(parents=True)
        daily.mkdir(parents=True)
        (feed / "build.gradle").write_text("dependencies { implementation project(':feature:daily') }")
        (daily / "build.gradle").write_text("dependencies { implementation project(':feature:feed') }")
        (feed / "src/Test.kt").write_text("import io.github.curiosity.data.local.ReaderDatabase")
        check(root, "Forbidden dependency: :feature:feed -> :feature:daily",
              "Forbidden import: :feature:feed -> :data:local", "Cycle:")


if __name__ == "__main__":
    main()

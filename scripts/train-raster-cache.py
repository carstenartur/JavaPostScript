"""Train and check a local JDK 25 AOT cache for repeated EPS preview launches."""
import argparse
import filecmp
import os
from pathlib import Path
import shlex
import subprocess
import tempfile


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("jar", type=Path)
    parser.add_argument("cache", type=Path)
    parser.add_argument("--core", type=Path, default=Path(__file__).resolve().parents[2] /
                        "afp" / "document-core" / "target" / "document-core-0.1.0-SNAPSHOT.jar",
                        help="Matching document-core JAR from the sibling AFP build")
    parser.add_argument("--java", default="java")
    parser.add_argument("--sample", type=Path, default=Path(__file__).resolve().parents[1] /
                        "corpus" / "raster-operators.eps")
    args = parser.parse_args()
    cache = args.cache.absolute()
    if cache.exists() or cache.is_symlink():
        parser.error("Choose a new cache path")
    sample = args.sample.resolve(strict=True)
    launch = ["-Djava.awt.headless=true", "-Dpostscript.strokeCoverage=PREVIEW",
              "-Dpostscript.scanConversion=POLYGON", "-Dpostscript.pngProfile=FAST",
              "-cp", os.pathsep.join(str(jar.resolve(strict=True)) for jar in (args.jar, args.core)),
              "io.github.carstenartur.postscript.render.EpsRasterCli"]

    def cached(path):
        return [args.java, "-XX:AOTMode=on", f"-XX:AOTCache={path}", *launch]

    with tempfile.TemporaryDirectory(dir=cache.parent) as tmp:
        target = Path(tmp) / "preview.aot"
        original, replay = Path(tmp) / "training.png", Path(tmp) / "replay.png"
        subprocess.run([args.java, f"-XX:AOTCacheOutput={target}", *launch, sample, original],
                       check=True)
        subprocess.run([*cached(target), sample, replay], check=True)
        if not filecmp.cmp(original, replay, shallow=False):
            raise RuntimeError("Cached and training PNGs differ")
        # Publish only a verified file, without replacing an existing cache.
        cache.hardlink_to(target)
    print(shlex.join([*cached(cache), "input.eps", "output.png"]))


if __name__ == "__main__":
    main()

"""Untimed, same-engine comparison of two local substitutes on an unchanged EPS."""
from pathlib import Path
from tempfile import TemporaryDirectory

from quality import assess, raster, reference


def main():
    source = Path("target/eps-cases/visicut/import_eps_text.eps")
    with TemporaryDirectory() as work:
        expected = reference(source, Path(work))
    for engine in ("js", "wasm"):
        prefix = Path("target/eps-regression") / f"{source.name}.{engine}"
        previous = assess(expected, raster(str(prefix) + ".control.pdf"))
        current = assess(expected, raster(str(prefix) + ".pdf"))
        print(engine, "Liberation Sans", previous, "Nimbus Sans", current)
        if not current["valid"] or current["alphaError"] >= previous["alphaError"]:
            raise ValueError(f"{engine} Helvetica substitution failed fidelity check")


if __name__ == "__main__":
    main()

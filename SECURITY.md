# Security

PostScript programs can consume substantial CPU and memory. Run untrusted jobs
in disposable processes with no secrets, network or writable host directories,
and enforce an external timeout and memory ceiling. Supply a minimal virtual
file allowlist. Keep input files immutable during two-pass EPS processing.
In browsers use a dedicated worker with a termination deadline, and serve
generated SVG as an image. Application budgets alone cannot isolate a job.

## Report privately

Use [GitHub private vulnerability reporting](https://github.com/carstenartur/JavaPostScript/security/advisories/new)
when enabled. If unavailable, request a private contact from the maintainer
without publishing a reproducer or sensitive details. Include the commit,
runtime, limits and a minimal synthetic example in the private report.
Report the affected version, host runtime and reproduction steps.
Fixes target `main`. Older alpha versions have no separate maintenance branch.

## Fiji

PostScript is executable. The three trusted commands (including large import) execute in Fiji. Use them
only for programs whose origin and contents you trust. The Fiji update site
omits automatic ImageIO discovery. The separate ImageIO distribution enables it.

The [isolated command](fiji/README.md) requires a trusted local Linux Docker
installation. The host passes bytes to a container and accepts bounded raw
pixels. It never retries in Fiji. Keep the kernel and Docker patched. A user
with access to the Docker socket has powerful host privileges. Never grant
socket access just to open a file. Use a disposable VM for hostile material.

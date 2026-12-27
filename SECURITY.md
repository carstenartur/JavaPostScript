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

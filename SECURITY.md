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

## Downloaded font callbacks

Use `io.github.carstenartur.postscript.font.FontProgram` for pre-extracted,
comment-free CIDFont dictionary text (up to 65,536 characters). This opt-in API
accepts numeric CDevProc and custom OtherSubrs, plus literal and generated
Metrics2 tables. It does not evaluate the surrounding resource. It rebuilds
a restricted token stream, including numeric dictionary keys and bounded
control flow, before starting a fresh interpreter. Each callback has 2,048
steps and each table has 131,072. Invalid inputs and results raise IOException.
Discard a rejected resource and enforce aggregate job limits in the host.

For example, `FontProgram.metrics2(header, 4).entries().get(3).wx()` gives
150 for this synthetic PLRM §5.9.2 initializer.

```postscript
/Metrics2 2 dict dup begin
  2 1 3 { [1 index 50 mul -1000 300 800] def } for
end def
```

Only the restricted entry points apply these rules. Direct use of Interpreter
remains general-purpose. The process isolation advice above still applies.

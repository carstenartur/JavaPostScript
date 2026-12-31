# Type 1 program input

PLRM third edition §§5.7 and 8.2 (eexec). The fontprog.eexec probes use
small, original Type 1 payloads. Binary and hex forms compute 42. The
remaining cases check system dictionary precedence, user dictionary
persistence, stack restoration, EOF, explicit close, stop, access and operand
errors. StreamBoundaryTest and DispatchRegressionTest exercise file sources.
FontProgramsTest shares a caller between two synthetic fonts and changes
the width in the local subroutine. This checks cache isolation without
bundling fonts or third-party programs.

The executable filter belongs to the invocation. Closing it must not close
its source. On unwind the caller regains its prior input and dictionaries.
This review is limited to the supported host model. Nested eexec, PFB
unpacking and comprehensive outline fidelity remain outside this evidence.

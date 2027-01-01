# SPDX-License-Identifier: MIT
"""Run project predicates in fresh Ghostscript processes with private working directories."""
import re
import subprocess
import tempfile


def reference(case):
    profile, source = case
    marker = b"JPS-result:"
    check = "(JPS-result:) print count 1 eq { true eq } { clear false } ifelse systemdict /== get exec flush"
    stdin = b""
    if profile == "console":
        stdin = b"41 1 add 42 eq (JPS-result:) print == flush\n"
        check = "quit"
    if profile == "quit":
        # Require a clean exit before the following command is reached.
        check = "(JPS-result:continued) print flush"
    with tempfile.TemporaryDirectory() as work:
        try:
            job = subprocess.run(
                ["gs", "-q", "-dSAFER", "-dNODISPLAY", "-dBATCH", "-dNOPAUSE",
                 "-dLanguageLevel=3", "-c", source, "-c", check],
                cwd=work, input=stdin, capture_output=True, timeout=10)
        except subprocess.TimeoutExpired:
            return "timeout"
    if job.returncode:
        error = re.search(rb"Error: /([a-zA-Z]+)", job.stdout)
        return error[1].decode("ascii") if error else f"exit {job.returncode}"
    if profile == "quit":
        return "false" if marker in job.stdout else "true"
    value = job.stdout.rpartition(marker)[2].splitlines()
    if value and value[0] in (b"true", b"false"):
        return value[0].decode("ascii")
    return "no-result"

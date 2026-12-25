# Benchmarks

Java 25 and Maven required. Run:

    mvn -B -Pbenchmarks clean verify
    java -jar target/*-benchmarks.jar -prof gc -rf json -rff results.json

The opt-in profile does not add JMH to the normal runtime artifact. The benchmark workflow runs a short smoke test on relevant PRs and full measurements on manual dispatch. Smoke results are not performance evidence. Full runs use three forks, five warmup and five measurement iterations. Record CPU, OS, JDK and commit. Hosted runners are noisy; compare baseline and candidate on the same dedicated host, alternating run order and using identical parameters. Report confidence intervals and allocation rates. No measured baseline is available yet.

Fixtures are synthetic numeric loops and repeated path segments. They are not representative EPS corpus tests or Ghostscript comparisons. Future fixtures must include realistic documents and equivalent output checks. Compare parse, execution, rendering and end-to-end costs separately.

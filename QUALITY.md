# Code quality

Run all metrics with Java 25 and Maven 3.9+:

    mvn -Pquality clean verify

Reports:
- JaCoCo: target/site/jacoco/index.html and jacoco.xml (line, branch, instruction and complexity coverage).
- SpotBugs: target/spotbugsXml.xml (all reported priorities, maximum analysis effort).
- PMD CPD: target/cpd.xml (duplicate blocks of at least 50 tokens in production sources).

CI runs the identical Maven command and retains reports as artifacts. The initial profile measures findings rather than imposing arbitrary thresholds. After reviewing the first baseline, establish explicit gates for new defects, duplicate blocks and coverage regressions. For explicit defect and duplication checks use:

    mvn -Pquality verify spotbugs:check pmd:cpd-check

Do not suppress findings merely to achieve a green build. Document any justified exclusions. CPD excludes tests initially and reports token-based duplication, not semantic equivalence. Architecture dependency checks and badge generation remain future work.

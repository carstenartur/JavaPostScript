# Code quality

Run all metrics with Java 25 and Maven 3.9+:

    mvn -Pquality clean verify

Reports:
- JaCoCo: target/site/jacoco/index.html and jacoco.xml (line, branch, instruction and complexity coverage).
- SpotBugs: target/spotbugsXml.xml (all reported priorities, maximum analysis effort).
- PMD CPD: target/cpd.xml (duplicate blocks of at least 50 tokens in production sources).

The quality profile runs SpotBugs check once at verify and fails on
findings at Low priority or above. Analysis effort is Max. No exclusion
filter is configured. JaCoCo and CPD still produce reports. The local release rehearsal also fails on CPD findings. To enforce
the duplication check separately, use the following command.

    mvn -Pquality verify pmd:cpd-check

Do not suppress findings merely to achieve a green build. Document any justified exclusions. CPD excludes tests initially and reports token-based duplication, not semantic equivalence. Architecture dependency checks and badge generation remain future work.

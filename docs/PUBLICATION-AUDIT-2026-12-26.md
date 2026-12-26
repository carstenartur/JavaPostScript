# Pre-publication audit, 2026-12-26

The historical sample comprises 262 eps-corpus ZIPs, 110,873,953 bytes in
total. Their SHA-256 values matched the recorded artifact digests. Inspection
of 10,846 entries found 179 archives with both font and procedure declarations.
Examples include Computer Modern fonts, tex.pro and l3backend-dvips.pro.
Do not infer redistribution rights from the project license. Review historical
uploads before making them accessible, or confirm expiry or authorized removal.
The review did not delete artifacts. Current package checks compare actual
JAR and npm payloads with the checkout.

Run `python3 scripts/audit-publication.py --artifacts /path/to/zip-directory`
for a read-only indicator scan. To inspect reachable Git objects from a full
mirror, run `python3 /path/to/scripts/audit-publication.py --history` inside it.
Confirm ref coverage separately. Patterns cover selected credential formats,
home directories and DSC markers. They cannot establish that all secrets or
third-party content have been found. The historical review above covers
artifacts and repository metadata. The separate Git tree inspection below
covers recorded snapshots and branch tips.

FontTools and veraPDF are external tools. The project does not ship their
executables or an ICC profile. Check rights for each font instance and output
profile before distributing generated documents. The embedded font permission
flags checked by the helper are only a preliminary screen.

## Repository history and diagnostics

**Visibility decision pending. Keep the existing repository private until
historic diagnostics have been reviewed or have expired.**

- The GitHub tree walk covered 640 distinct snapshots and 923 unique file
  blobs from the recorded history and branch tips. The 336 files at the
  reviewed baseline matched the repository by Git object ID. The other
  587 historical contents matched the lengths reported by GitHub. Selected
  private-key and credential patterns produced no hits. There were no tag
  refs at review time. This is a file-content scan, with no assurance about
  deleted refs, issue attachments, logs, discussion text or author metadata.
- Every one of the 179 affected EPS specimens contained six SIL OFL 1.1 font
  notices and a LaTeX Project Public License notice. Review the
  [OFL embedding guidance](https://openfontlicense.org/ofl-faq/) and
  [LPPL](https://www.latex-project.org/lppl/lppl-1-3c/). Preserve original
  notices and check dvips prologue terms separately. Generated EPS stays
  out of release packages.
- Of 2,247 indexed Actions artifacts, a separate digest-checked sample of
  100 ZIPs included all 65 JFR archives. All 173 recordings contained events
  for initial environment variables and running processes. Review event
  categories without printing their values. These findings do not establish
  that an active credential was exposed. Check retention again before any
  visibility change. The latest recorded JFR expiry was 2027-03-25 UTC.
- Four manual profiling workflows now upload selected text reports for
  seven days. The corpus and quality jobs use test text summaries instead of
  test XML with JVM properties. Existing uploads and historical workflow
  definitions are unchanged. Review old branches before running them.
- GitHub reported main as unprotected at review time. Confirm repository
  rules, vulnerability reporting, outside-contributor permissions and the
  intended release scope with the owner. No visibility change or deletion
  was performed by this audit.

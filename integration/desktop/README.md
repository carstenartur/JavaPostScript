# Desktop plugin checks

Open a same-repository pull request with `[desktop]` in the title to
run both checks once in the Linux CI job. The scripts use Xvfb and
temporary directories. Use a disposable runner with JDK 25.

- After building the VSIX, run `bash integration/desktop/vscode.sh`.
  It installs the VSIX in a clean VS Code profile. A separate extension
  test opens a PostScript file, invokes the installed debugger command
  and checks that the webview opens beside the original editor. The
  separate Chromium suite exercises panel interactions with a simulated
  message bridge.
- After `mvn install` and `bash scripts/build-plugins.sh`, run
  `bash integration/desktop/fiji.sh`. It verifies the Fiji archive
  against its publisher's SHA-256, installs the ImageIO JAR in the
  plugins folder and starts ImageJ2 with Fiji's libraries and plugins
  on the configured JDK. It exercises the legacy import menu and checks
  pixels, page selection, stack dimensions and calibration. This tests
  Fiji on Java 25 independently of its bundled Java launcher.

No desktop distribution or workspace is included in the release.

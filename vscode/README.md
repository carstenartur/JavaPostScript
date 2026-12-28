# JavaPostScript Debugger

Open a trusted PostScript text file in VS Code. Run **PostScript: Debug and
Profile Active Editor** from the Command Palette, then choose **Run to end**
in the panel. Pick a stroke or filled area to reveal its operator in the
original editor. Use **F9** in the panel to set a breakpoint, then step or
continue. The profile tables link back to lines and report interpreter
work, logical VM units, drawings and resource use. VM units are independent
of Node's resident memory.

The panel takes a snapshot, including unsaved edits and CRLF offsets.
It never writes to the original document. After changing the original, run
the command again. Editing the panel detaches navigation while the contents
differ. The panel's **Open PS / EPS** command can also load a DOS EPS file.
It selects the program inside the envelope. Navigation for those files is
local to the panel. The text editor limit is 262,144 code units.

## Build from this checkout

Use Java 25, Maven, Node 24 and npm. From the repository root run

```sh
mvn -B -Pbrowser -DskipTests package
node browser/build.mjs --copy-only
bash demo/build.sh
npm install --prefix vscode --ignore-scripts --no-fund --no-audit
npm run build --prefix vscode
npm run package --prefix vscode
code --install-extension target/java-postscript-debugger.vsix
```

The extension uses the desktop extension host. It requires a trusted
workspace. It shares the demo's editor, inspection and profiling modules.
The JavaScript engine runs inside self-contained web workers. No server
or remote runtime is needed. The host accepts a ready notification and
bounded source offsets, with no arbitrary file or command interface.
It ignores messages for changed or closed documents.

For tests, install Playwright Chromium with the browser package and run
`node --test vscode/test-host.cjs` and `node vscode/test.mjs`. These exercise
host helpers and the packaged panel with a simulated VS Code message bridge.
For a desktop smoke test, open a local file containing
`10 10 100 100 rectfill`, run the command, inspect the square and confirm
that the editor selects `rectfill`. Modify the original, then verify the
next selection shows a stale snapshot notice.

MIT. See the bundled license and third-party notices for the portable engine.

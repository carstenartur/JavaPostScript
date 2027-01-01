# JavaPostScript Debugger

Open a trusted PostScript text file in VS Code. Run **PostScript: Debug and
Profile Active Editor** from the Command Palette, then choose **Run to end**
in the panel. Pick a stroke or filled area to reveal its operator in the
original editor. Use **F9** in the panel to set a breakpoint, then step or
continue. The profile tables link back to lines and report interpreter
work, logical VM units, drawings and resource use. VM units are independent
of Node's resident memory.

In the PostScript editor, hover over a name for an example operand stack
effect and links to the reference, review and test where available. Enable
`javaPostScript.showImplementation` to include Java links and notes. Use
**Go to Definition** on a direct source definition such as `/twice {dup add} def`.
This lookup scans the text locally. Dynamic dictionary lookup can change the
result. During debugging, open **Operator help** or press **Shift+F1** in
the panel editor to inspect a name. The paused binding takes precedence over
the text lookup there. Java details in the panel have their own checkbox.
Following a documentation or source link opens an external HTTPS destination.

The panel takes a snapshot, including unsaved edits and CRLF offsets.
It never writes to the original document. After changing the original, run
the command again. Editing the panel detaches navigation while the contents
differ. The panel's **Open PS / EPS** command can also load a DOS EPS file.
It selects the program inside the envelope. Navigation for those files is
local to the panel. The text editor limit is 262,144 code units.

## Build from this checkout

Use a Git checkout, Java 25, Maven, Node 24, npm and Python 3. From the repository root run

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

## Verification

The [desktop test](../integration/desktop/README.md) installs a packaged
VSIX in an isolated profile, opens a local PostScript file and checks that
the debugger panel opens beside the file. The [alpha.6 test run](https://github.com/carstenartur/JavaPostScript/actions/runs/52285062456/job/161694389514)
used VS Code 1.151.1 and extension version 0.1.0.

The separate `node --test vscode/test-host.cjs` and `node vscode/test.mjs`
checks exercise host helpers and panel interactions with a simulated
message bridge. The latter uses Playwright Chromium from the browser
package. The desktop smoke test does not automate every panel interaction.

MIT. See the bundled license and third-party notices for the portable engine.

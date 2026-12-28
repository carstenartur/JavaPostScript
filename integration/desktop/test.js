'use strict';
const assert = require('node:assert/strict');
const vscode = require('vscode');
const {setTimeout: delay} = require('node:timers/promises');
const {writeFile} = require('node:fs/promises');

exports.run = async () => {
  const extension = vscode.extensions.getExtension('carstenhammer.java-postscript-debugger');
  assert.ok(extension, 'The VSIX must be installed in this profile');
  assert.ok(extension.extensionPath.startsWith(process.env.PS_EXTENSIONS+'/'));
  const doc = await vscode.workspace.openTextDocument(vscode.Uri.file(process.env.PS_FIXTURE));
  await vscode.window.showTextDocument(doc);
  await vscode.commands.executeCommand('javaPostScript.debug');
  assert.ok(extension.isActive);
  const findPanel = () => vscode.window.tabGroups.all.flatMap(group => group.tabs)
    .find(tab => tab.input instanceof vscode.TabInputWebview && tab.label === 'PostScript debugger');
  for (let i=0; i<100 && !findPanel(); i++) await delay(100);
  const panel = findPanel();
  assert.ok(panel, 'Debugger webview not found');
  assert.ok(vscode.window.visibleTextEditors.some(editor => editor.document === doc));
  const result = 'PASS VS Code '+vscode.version+' installed VSIX '+extension.packageJSON.version+
    ' opened '+panel.input.viewType+' beside '+doc.fileName;
  await writeFile(process.env.PS_REPORT, result+'\n');
  await vscode.window.tabGroups.close(panel);
};

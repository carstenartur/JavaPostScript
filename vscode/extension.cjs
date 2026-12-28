'use strict';
const vscode = require('vscode');
const {readFile} = require('node:fs/promises');
const {html,selection} = require('./panel.cjs');

async function open() {
  const editor = vscode.window.activeTextEditor;
  if (!editor) return vscode.window.showInformationMessage('Open a PostScript text editor first.');
  const document = editor.document;
  const revision = document.version;
  const raw = document.getText();
  if (raw.length > 262144 || !raw.trim() || raw.includes('\0'))
    return vscode.window.showErrorMessage('Select a nonempty PostScript text document up to 256 KiB.');
  const media = vscode.Uri.joinPath(vscode.Uri.file(__dirname),'media');
  const template = await readFile(vscode.Uri.joinPath(media,'index.html').fsPath,'utf8');
  const panel = vscode.window.createWebviewPanel('javaPostScript.debug','PostScript debugger',
    vscode.ViewColumn.Beside,{enableScripts:true,localResourceRoots:[media],retainContextWhenHidden:true});
  const webview = panel.webview;
  let warned = false;
  const listener = webview.onDidReceiveMessage(message=>{
    if (message?.type === 'ready') {
      void webview.postMessage({type:'source',name:document.uri.path.split('/').pop(),raw});
      return;
    }
    if (message?.type !== 'reveal') return;
    if (document.isClosed || document.version !== revision) {
      if (!warned) void vscode.window.showInformationMessage('Document changed. Reopen the debugger to update the snapshot.');
      warned = true;
      return;
    }
    const pair = selection(raw,message.offset);
    if (!pair) return;
    const target = vscode.window.visibleTextEditors.find(item=>item.document === document);
    if (!target) return;
    const range = new vscode.Selection(document.positionAt(pair[0]), document.positionAt(pair[1]));
    target.selection = range;
    target.revealRange(range,vscode.TextEditorRevealType.InCenterIfOutsideViewport);
  });
  panel.onDidDispose(()=>listener.dispose());
  webview.html = html(template,webview.asWebviewUri(media).toString()+'/',webview.cspSource);
}

exports.activate = context => {
  context.subscriptions.push(vscode.commands.registerCommand('javaPostScript.debug',open));
};

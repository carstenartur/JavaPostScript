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

// The local hover and definition providers share the playground lexer and
// catalog. They never run a program or open a file from a PostScript name.
function inspect(document,position,token) {
  if (token.isCancellationRequested || document.offsetAt(document.lineAt(document.lineCount-1).range.end)>262144)
    return;
  const raw=document.getText();
  if (raw.includes('\0')) return;
  return require('./media/operator-hover.cjs').operatorInfo(raw,document.offsetAt(position));
}

const provider = {
  provideHover(document,position,token) {
    const item=inspect(document,position,token);
    if (!item) return;
    const java=vscode.workspace.getConfiguration('javaPostScript',document.uri).get('showImplementation',false);
    const body=new vscode.MarkdownString();
    body.appendText(item.name+' · '+item.origin);
    if (item.effect) body.appendText('\n\n'+item.effect);
    body.appendText('\n\n'+item.text);
    if (item.definition!==undefined)
      body.appendText('\n\nPossible definition on line '+(document.positionAt(item.definition).line+1));
    if (java && item.java) body.appendText('\n\nJava · '+item.java);
    for (const ref of item.references) {
      if (ref.owner) body.appendText('\n\n'+ref.owner);
      // Only repository-generated labels and HTTPS URLs enter Markdown.
      const links=java?[...ref.links,ref.java]:ref.links;
      if (links.length)
        body.appendMarkdown('\n\n'+links.map(link=>'['+link.label+']('+link.href+')').join(' · '));
    }
    return new vscode.Hover(body,new vscode.Range(document.positionAt(item.start),document.positionAt(item.end)));
  },
  provideDefinition(document,position,token) {
    const at=inspect(document,position,token)?.definition;
    if (at!==undefined) return new vscode.Location(document.uri,document.positionAt(at));
  }
};

exports.activate = context => {
  const targets=[{language:'postscript'},{scheme:'file',pattern:'**/*.{ps,eps,epsf,PS,EPS,EPSF}'}];
  context.subscriptions.push(vscode.languages.registerHoverProvider(targets,provider),
    vscode.languages.registerDefinitionProvider(targets,provider));
  context.subscriptions.push(vscode.commands.registerCommand('javaPostScript.debug',open));
};

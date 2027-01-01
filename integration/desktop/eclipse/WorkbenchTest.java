// SPDX-License-Identifier: MIT
package test;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.HashMap;
import org.eclipse.core.resources.IFile;
import org.eclipse.core.resources.IResource;
import org.eclipse.core.resources.ResourcesPlugin;
import org.eclipse.core.runtime.IPath;
import org.eclipse.debug.core.DebugPlugin;
import org.eclipse.debug.core.ILaunch;
import org.eclipse.debug.core.ILaunchManager;
import org.eclipse.debug.core.model.IThread;
import org.eclipse.jdt.core.IClasspathEntry;
import org.eclipse.jdt.core.JavaCore;
import org.eclipse.jdt.debug.core.JDIDebugModel;
import org.eclipse.jdt.debug.core.IJavaStackFrame;
import org.eclipse.jdt.launching.JavaRuntime;
import org.eclipse.ui.IStartup;
import org.eclipse.ui.PlatformUI;
import org.eclipse.ui.ide.IDE;

/** Runs only inside the disposable Eclipse SDK and workspace created by eclipse.sh. */
public final class WorkbenchTest implements IStartup {
    private static void open(IFile file){
        var workbench=PlatformUI.getWorkbench();
        workbench.getDisplay().syncExec(()->{
            try {
                var page=workbench.getWorkbenchWindows()[0].getActivePage();
                var editor=IDE.openEditor(page,file,true);
                if(editor==null || !editor.getTitle().contains("DebugConsole"))
                    throw new AssertionError("Java editor missing");
                System.out.println("Opened "+editor.getClass().getName());
            } catch(Exception e){throw new IllegalStateException(e);}
        });
    }

    private static IThread suspended(ILaunch launch) throws Exception {
        for(int i=0;i<600;i++){
            for(var target:launch.getDebugTargets()){
                for(var thread:target.getThreads()){
                    var frame=thread.isSuspended()?thread.getTopStackFrame():null;
                    if(frame instanceof IJavaStackFrame javaFrame && "onStop".equals(javaFrame.getMethodName()))return thread;
                }
            }
            Thread.sleep(100);
        }
        throw new AssertionError("JDT did not stop in onStop");
    }

    private static String run() throws Exception {
        var workspace=ResourcesPlugin.getWorkspace();
        var settings=workspace.getDescription();
        settings.setAutoBuilding(false);
        workspace.setDescription(settings);
        var project=workspace.getRoot().getProject("java-postscript-debugger-example");
        project.create(null);
        project.open(null);
        var description=project.getDescription();
        description.setNatureIds(new String[]{JavaCore.NATURE_ID});
        project.setDescription(description,null);
        var model=JavaCore.create(project);
        var base=Path.of(System.getenv("PS_EXAMPLE"));
        var source="src/main/java/example/DebugConsole.java";
        var text=Files.readString(base.resolve(source));
        var folder=project.getLocation().toFile().toPath();
        Files.createDirectories(folder.resolve(source).getParent());
        for(var file:new String[]{source,"sample.ps","DebugConsole.launch"})
            Files.copy(base.resolve(file),folder.resolve(file));
        // Use the example compiled by javac with local variable information.
        var binary=folder.resolve("bin/example/DebugConsole.class");
        Files.createDirectories(binary.getParent());
        Files.copy(Path.of(System.getenv("PS_CLASS")),binary);
        project.refreshLocal(IResource.DEPTH_INFINITE,null);
        var path=new ArrayList<IClasspathEntry>();
        path.add(JavaCore.newSourceEntry(project.getFolder("src/main/java").getFullPath()));
        path.add(JavaRuntime.getDefaultJREContainerEntry());
        for(var entry:System.getenv("PS_CP").split(":"))
            path.add(JavaCore.newLibraryEntry(IPath.fromOSString(entry),null,null));
        model.setRawClasspath(path.toArray(IClasspathEntry[]::new),project.getFullPath().append("bin"),null);
        var file=project.getFile(source);
        open(file);
        int line=(int)text.lines().takeWhile(l->!l.contains("var frame=stop.frame();")).count()+1;
        var point=JDIDebugModel.createLineBreakpoint(file,"example.DebugConsole",line,-1,-1,0,true,new HashMap<>());
        var manager=DebugPlugin.getDefault().getLaunchManager();
        var config=manager.getLaunchConfiguration(project.getFile("DebugConsole.launch"));
        var launch=config.launch(ILaunchManager.DEBUG_MODE,null,false);
        try {
            var thread=suspended(launch);
            var frame=thread.getTopStackFrame();
            boolean found=false;
            for(var variable:frame.getVariables())
                if(variable.getName().equals("stop") && variable.getValue().getReferenceTypeName().contains("DebugSession"))found=true;
            if(!found || frame.getLineNumber()!=line)throw new AssertionError("Missing stop variable at Java breakpoint");
            point.delete();
            var process=launch.getProcesses()[0];
            var streams=process.getStreamsProxy();
            thread.resume();
            streams.write("break 2:11\ncontinue\nnext\nout\n");
            for(int i=0;i<300;i++){
                var log=streams.getOutputStreamMonitor().getContents();
                if(log.contains("at 2:11 next dup") && log.contains("at 2:15 next mul [COMPATIBILITY, resumed]")
                        && log.contains("at 5:1 next /area") && log.contains("integertype 144")){
                    streams.write("quit\n");
                    return "PASS Eclipse JDT Java breakpoint, stop variable and PostScript continuation\n"+log;
                }
                Thread.sleep(100);
            }
            throw new AssertionError(streams.getOutputStreamMonitor().getContents()+streams.getErrorStreamMonitor().getContents());
        } finally {launch.terminate();}
    }

    @Override public void earlyStartup(){
        try {
            String result=run();
            Files.writeString(Path.of(System.getenv("PS_REPORT")),result);
            System.exit(0);
        } catch(Throwable failure){
            failure.printStackTrace();
            System.exit(1);
        }
    }
}

package com.jdktools.memory;

import java.net.URL;
import java.net.URLClassLoader;
import java.util.ArrayList;
import java.util.List;

/**
 * PROBLEM: classloader / metaspace leak. A "plugin reload" creates a new classloader each
 * time and keeps a reference to the loaded plugin. Every loader and all its classes stay
 * alive, so metaspace grows until {@code OutOfMemoryError: Metaspace}. The same happens with
 * hot redeploys in app servers, dynamic proxies or scripting engines that generate classes.
 *
 * DIAGNOSE:
 * <pre>
 *   jstat -gc &lt;pid&gt; 1s                 # MU (metaspace used) only grows
 *   jcmd &lt;pid&gt; VM.metaspace             # usage per loader type
 *   jcmd &lt;pid&gt; VM.classloader_stats     # thousands of URLClassLoader instances
 *   jcmd &lt;pid&gt; GC.class_histogram | grep URLClassLoader
 * </pre>
 * In a heap dump, "Path to GC roots" from a leaked loader shows who still references it.
 *
 * FIX: drop every reference to the old plugin and {@code close()} its loader. Then the
 * loader becomes unreachable and its classes are unloaded on the next GC
 * (see it with {@code -Xlog:class+unload}).
 *
 * Run: java -XX:MaxMetaspaceSize=64m -cp target/classes com.jdktools.memory.MetaspaceLeakDemo [fixed]
 */
public class MetaspaceLeakDemo {

    /** The "plugin". It uses only java.* types, so a loader with no parent can load it. */
    public static class Plugin {
        @Override
        public String toString() {
            return "plugin@" + getClass().getClassLoader();
        }
    }

    static final List<Object> LOADED_PLUGINS = new ArrayList<>();

    public static void main(String[] args) throws Exception {
        boolean fixed = args.length > 0 && args[0].equals("fixed");
        System.out.println("PID " + ProcessHandle.current().pid() + (fixed ? " (fixed)" : " (problem)"));
        URL classes = MetaspaceLeakDemo.class.getProtectionDomain().getCodeSource().getLocation();

        for (int reload = 1; ; reload++) {
            // parent = null: the class is defined again by the new loader, not shared
            URLClassLoader loader = new URLClassLoader(new URL[] {classes}, null);
            Object plugin = loader.loadClass(Plugin.class.getName()).getDeclaredConstructor().newInstance();
            if (fixed) {
                loader.close(); // and keep no reference to plugin
            } else {
                LOADED_PLUGINS.add(plugin); // plugin -> its Class -> its loader: nothing can unload
            }
            if (reload % 1_000 == 0) {
                System.out.printf("reloads=%,d retained=%,d%n", reload, LOADED_PLUGINS.size());
                Thread.sleep(100);
            }
        }
    }
}

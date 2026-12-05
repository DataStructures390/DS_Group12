package com.group12.tvsearch.evaluation;

import java.net.URLClassLoader;
import java.nio.file.*;
import java.util.*;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.*;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

/** Compile the exact standalone sources and expose their network-free checks to Maven CI. */
class EvalRunnerTest {
    @TempDir Path compiled;
    URLClassLoader loader;
    @TestFactory Collection<DynamicTest> standaloneChecks() throws Exception {
        var compiler=ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler,"請使用 JDK17 以上執行測試。");
        assertEquals(0,compiler.run(null,null,null,"--release","17","-d",compiled.toString(),
                "evaluation/EvalRunner.java","evaluation/EvalRunnerChecks.java"));
        loader=new URLClassLoader(new java.net.URL[]{compiled.toUri().toURL()},ClassLoader.getPlatformClassLoader());
        @SuppressWarnings("unchecked")
        var cases=(Map<String,Runnable>)loader.loadClass("EvalRunnerChecks").getMethod("cases").invoke(null);
        return cases.entrySet().stream().map(e->DynamicTest.dynamicTest(e.getKey(),e.getValue()::run)).toList();
    }
    @AfterEach void closeLoader() throws Exception { if(loader!=null)loader.close(); }
}

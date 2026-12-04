package com.rnc.catalogservice.application;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import javax.tools.ToolProvider;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import static org.junit.jupiter.api.Assertions.*;

class ArchitectureTests {
    @TempDir
    Path output;

    @Test
    void domainAndApplicationCompileWithOnlyTheJdk() throws Exception {
        var compiler = ToolProvider.getSystemJavaCompiler();
        assertNotNull(compiler, "Run verification with a JDK");
        var arguments = new ArrayList<String>();
        arguments.addAll(java.util.List.of("-classpath", output.toString(), "-d", output.toString(), "-proc:none"));
        for (String layer : new String[]{"domain", "application"}) {
            try (var files = Files.walk(Path.of("src/main/java/com/rnc/catalogservice", layer))) {
                files.filter(path -> path.toString().endsWith(".java"))
                        .map(Path::toString).forEach(arguments::add);
            }
        }
        assertEquals(0, compiler.run(null, null, null, arguments.toArray(String[]::new)),
                "Inner layers must compile without frameworks or adapters");
    }
}

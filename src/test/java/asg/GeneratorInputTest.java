package asg;

import asg.asts.FileGenerator;
import asg.asts.ast.Program;
import org.antlr.v4.Tool;
import org.antlr.v4.runtime.misc.ParseCancellationException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.*;

class GeneratorInputTest {
    @TempDir Path temp;

    @Test void lexicalErrorsDoNotProduceARecoveredSchema() throws Exception {
        var spec = Files.writeString(temp.resolve("ast.parseq"), """
                package test.generated
                abstract syntax:
                attributes:
                #
                """);
        var failure = assertThrows(ParseCancellationException.class,
                () -> Main.compileAstSpec(spec.toString(), temp.toString()));
        assertTrue(failure.getMessage().contains("4:0"));
    }

    @Test void companionGrammarCanBeCompiledByAntlr() throws Exception {
        var spec = Files.writeString(temp.resolve("ast.parseq.g"),
                "void root: ('a' | 'b')? 'c' EOF;");
        var output = temp.resolve("generated");
        Main.compileGrammarSpec(new FileGenerator(output.toFile()), spec.toString(), new Program("test.generated"));
        var grammar = output.resolve("generated.g4");
        assertTrue(Files.exists(grammar));
        var tool = new Tool(new String[]{"-o", temp.resolve("antlr").toString(), grammar.toString()});
        tool.processGrammarsOnCommandLine();
        assertEquals(0, tool.getNumErrors());
        assertTrue(Files.readString(grammar).contains(")?"));
    }

    @Test void regenerationPreservesUnrelatedFilesAndKeepsTheNewestGeneratedBackup() throws Exception {
        var output = Files.createDirectory(temp.resolve("generated"));
        var empty = Files.createFile(output.resolve("empty.txt"));
        var nested = Files.createDirectory(output.resolve("child"));
        var unrelated = Files.writeString(output.resolve("Manual.java.backup"), "hand written");
        var generated = FileGenerator.PARSEQ_COMMENT + "\nnew version\n";
        var stale = Files.writeString(output.resolve("Stale.java"), generated);
        var backup = Files.writeString(output.resolve("Stale.java.backup"), FileGenerator.PARSEQ_COMMENT + "\nold version\n");

        new FileGenerator(output.toFile()).removeOldFiles();

        assertTrue(Files.exists(empty));
        assertTrue(Files.isDirectory(nested));
        assertEquals("hand written", Files.readString(unrelated));
        assertFalse(Files.exists(stale));
        assertEquals(generated, Files.readString(backup));
    }
}

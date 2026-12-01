package asg;

import asg.asts.FileGenerator;
import asg.asts.Generator;
import asg.asts.ast.Program;
import asg.asts.parser.AsgAntlrParserLexer;
import asg.asts.parser.AsgAntlrParserParser;
import asg.grammars.GrammarTranslation;
import asg.grammars.ast.GrammarFile;
import asg.grammars.parser.GrammarsParserLexer;
import asg.grammars.parser.GrammarsParserParser;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;
import org.antlr.v4.runtime.misc.ParseCancellationException;

import java.io.File;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

public class Main {
    public static void main(String[] args) throws FileNotFoundException {
        if (args.length != 2) {
            System.out.println("2 parameters required.");
            System.out.println("parameter 1: input file");
            System.out.println("parameter 2: output folder");
            System.exit(2);
            return;
        }

        String inputFile = args[0];
        String outputFolder = args[1];
        try {
            Program program = compileAstSpec(inputFile, outputFolder);
            Path companion = Path.of(inputFile + ".g");
            GrammarFile grammar = Files.exists(companion) ? parseGrammarSpec(companion.toString()) : null;

            File out = new File(outputFolder, program.getPackageName().replace('.', '/'));
            FileGenerator fileGenerator = new FileGenerator(out);
            new Generator(fileGenerator, program, outputFolder).generate();
            if (grammar != null) {
                new GrammarTranslation(fileGenerator, grammar, program).translate();
            }
            fileGenerator.removeOldFiles();
        } catch (ParseCancellationException e) {
            System.err.println(e.getMessage());
            System.exit(1);
        } catch (Throwable t) {
            t.printStackTrace();
            System.out.println(t.getMessage());
            System.exit(3);
        }
    }

    public static Program compileAstSpec(String inputFile, String outputFolder) throws IOException {
        var lexer = new AsgAntlrParserLexer(CharStreams.fromPath(Path.of(inputFile)));
        var parser = new AsgAntlrParserParser(new CommonTokenStream(lexer));
        reportSyntaxErrors(inputFile, lexer, parser);
        return parser.spec().prog;
    }

    public static void compileGrammarSpec(FileGenerator fileGenerator, String grammarFile, Program program)
            throws IOException {
        new GrammarTranslation(fileGenerator, parseGrammarSpec(grammarFile), program).translate();
    }

    private static GrammarFile parseGrammarSpec(String inputFile) throws IOException {
        var lexer = new GrammarsParserLexer(CharStreams.fromPath(Path.of(inputFile)));
        var parser = new GrammarsParserParser(new CommonTokenStream(lexer));
        reportSyntaxErrors(inputFile, lexer, parser);
        return parser.grammarFile().result;
    }

    private static void reportSyntaxErrors(String file, Recognizer<?, ?>... recognizers) {
        var listener = new BaseErrorListener() {
            @Override
            public void syntaxError(Recognizer<?, ?> recognizer, Object symbol, int line, int column,
                                    String message, RecognitionException cause) {
                throw new ParseCancellationException(file + ":" + line + ":" + column + ": " + message, cause);
            }
        };
        for (var recognizer : recognizers) {
            recognizer.removeErrorListeners();
            recognizer.addErrorListener(listener);
        }
    }
}

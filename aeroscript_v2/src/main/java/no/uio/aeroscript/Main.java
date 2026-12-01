package no.uio.aeroscript;

import no.uio.aeroscript.analysis.Diagnostic;
import no.uio.aeroscript.analysis.StaticAnalyzer;
import no.uio.aeroscript.antlr.AeroScriptLexer;
import no.uio.aeroscript.antlr.AeroScriptParser;
import org.antlr.v4.runtime.BaseErrorListener;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.antlr.v4.runtime.RecognitionException;
import org.antlr.v4.runtime.Recognizer;

import java.io.IOException;
import java.util.List;

public class Main {

    // Built-in demo, used when no .aero file is provided as an argument.
    private static final String DEMO = """
            TAKEOFF
            LET a = 3 * 4
            MOVE TO POINT (a, 5) SPEED 2
            WAIT 10
            LAND
            """;

    public static void main(String[] args) throws IOException {
        var charStream = (args.length > 0)
                ? CharStreams.fromFileName(args[0])
                : CharStreams.fromString(DEMO);

        if (args.length == 0) {
            System.out.println("No .aero file given, running built-in demo.");
            System.out.println("Usage: ./gradlew run --args=\"path/to/program.aero\"\n");
        }

        var lexer  = new AeroScriptLexer(charStream);
        var tokens = new CommonTokenStream(lexer);
        var parser = new AeroScriptParser(tokens);

        var syntax = new SyntaxErrors();
        lexer.removeErrorListeners();
        parser.removeErrorListeners();
        lexer.addErrorListener(syntax);
        parser.addErrorListener(syntax);

        var program = parser.program();   // parse
        if (syntax.count > 0) {
            System.exit(1);
        }

        List<Diagnostic> diagnostics = new StaticAnalyzer().analyze(program);   // check
        diagnostics.forEach(System.out::println);
        if (StaticAnalyzer.hasErrors(diagnostics)) {
            System.out.println("\nMission not run because of the errors above.");
            System.exit(1);
        }
        if (!diagnostics.isEmpty()) System.out.println();

        new Interpreter().run(program);   // run
    }

    private static class SyntaxErrors extends BaseErrorListener {
        int count = 0;

        @Override
        public void syntaxError(Recognizer<?, ?> recognizer, Object offendingSymbol,
                                int line, int pos, String msg, RecognitionException e) {
            count++;
            System.out.println("syntax error on line " + line + ":" + pos + ": " + msg);
        }
    }
}

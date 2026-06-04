package no.uio.aeroscript;

import no.uio.aeroscript.antlr.AeroScriptLexer;
import no.uio.aeroscript.antlr.AeroScriptParser;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;

import java.io.IOException;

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
            System.out.println("No .aero file given — running built-in demo.");
            System.out.println("Usage: ./gradlew run --args=\"path/to/program.aero\"\n");
        }

        var lexer  = new AeroScriptLexer(charStream);
        var tokens = new CommonTokenStream(lexer);
        var parser = new AeroScriptParser(tokens);

        var program = parser.program();   // parse
        new Interpreter().run(program);   // run directly on the parse tree
    }
}

package no.uio.aeroscript.analysis;

import no.uio.aeroscript.antlr.AeroScriptLexer;
import no.uio.aeroscript.antlr.AeroScriptParser;
import org.antlr.v4.runtime.CharStreams;
import org.antlr.v4.runtime.CommonTokenStream;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class StaticAnalyzerTest {

    private List<Diagnostic> analyze(String src) {
        var lexer  = new AeroScriptLexer(CharStreams.fromString(src));
        var parser = new AeroScriptParser(new CommonTokenStream(lexer));
        return new StaticAnalyzer().analyze(parser.program());
    }

    private List<Diagnostic> errors(String src) {
        return analyze(src).stream().filter(Diagnostic::isError).toList();
    }

    private List<Diagnostic> warnings(String src) {
        return analyze(src).stream().filter(d -> !d.isError()).toList();
    }

    @Test
    void validMissionHasNoDiagnostics() {
        var d = analyze("""
                TAKEOFF
                LET side = 40
                MOVE TO (side, 0) SPEED 5
                MOVE TO POINT (side, side / 2) TIME 8
                WAIT 3
                LAND
                """);
        assertEquals(List.of(), d);
    }

    @Test
    void variableUsedBeforeLet() {
        var e = errors("""
                TAKEOFF
                MOVE TO (x, 1)
                LET x = 2
                LAND
                """);
        assertEquals(1, e.size());
        assertEquals(2, e.get(0).line());
        assertTrue(e.get(0).message().contains("'x'"));
    }

    @Test
    void moveBeforeTakeoff() {
        var e = errors("MOVE TO (1, 1)\nTAKEOFF\nLAND");
        assertEquals(1, e.size());
        assertTrue(e.get(0).message().contains("TAKEOFF first"));
    }

    @Test
    void moveAfterLand() {
        var e = errors("TAKEOFF\nLAND\nMOVE TO (1, 1)");
        assertEquals(1, e.size());
        assertEquals(3, e.get(0).line());
    }

    @Test
    void doubleTakeoffAndLandOnGround() {
        var e = errors("TAKEOFF\nTAKEOFF\nLAND\nLAND");
        assertEquals(2, e.size());
        assertEquals(2, e.get(0).line());
        assertEquals(4, e.get(1).line());
    }

    @Test
    void divisionByConstantZero() {
        var e = errors("""
                LET zero = 1 - 1
                TAKEOFF
                MOVE TO (10 / zero, 0)
                LAND
                """);
        assertEquals(1, e.size());
        assertTrue(e.get(0).message().contains("division by zero"));
    }

    @Test
    void divisionByRandomIsNotFlagged() {
        assertEquals(List.of(), errors("TAKEOFF\nMOVE TO (10 / RANDOM, 0)\nLAND"));
    }

    @Test
    void backwardsRandomRange() {
        var e = errors("TAKEOFF\nMOVE TO (RANDOM [5, 1], 0)\nLAND");
        assertEquals(1, e.size());
        assertTrue(e.get(0).message().contains("backwards"));
    }

    @Test
    void speedAndTimeMustBePositive() {
        var e = errors("TAKEOFF\nMOVE TO (1, 1) SPEED 0 TIME -2\nLAND");
        assertEquals(2, e.size());
        assertTrue(e.get(0).message().startsWith("SPEED"));
        assertTrue(e.get(1).message().startsWith("TIME"));
    }

    @Test
    void negativeWait() {
        var e = errors("TAKEOFF\nWAIT -1\nLAND");
        assertEquals(1, e.size());
    }

    @Test
    void pointUsedAsNumber() {
        var e = errors("TAKEOFF\nWAIT POINT (1, 2)\nLAND");
        assertEquals(1, e.size());
        assertTrue(e.get(0).message().contains("POINT"));
    }

    @Test
    void warnsWhenMissionEndsInTheAir() {
        var w = warnings("TAKEOFF\nMOVE TO (1, 1)");
        assertEquals(1, w.size());
        assertTrue(w.get(0).message().contains("still in the air"));
    }

    @Test
    void warnsAboutUnusedVariable() {
        var w = warnings("LET speed = 3\nTAKEOFF\nLAND");
        assertEquals(1, w.size());
        assertEquals(1, w.get(0).line());
    }

    @Test
    void warningsDoNotCountAsErrors() {
        var d = analyze("LET unused = 1\nTAKEOFF");
        assertEquals(2, d.size());
        assertFalse(StaticAnalyzer.hasErrors(d));
    }

    @Test
    void constantsFlowThroughVariables() {
        var e = errors("""
                LET a = 2
                LET b = a * 3 - 6
                TAKEOFF
                MOVE TO (1, 1) SPEED b
                LAND
                """);
        assertEquals(1, e.size());
        assertTrue(e.get(0).message().contains("got 0"));
    }
}

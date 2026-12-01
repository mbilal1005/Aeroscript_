package no.uio.aeroscript.analysis;

import no.uio.aeroscript.antlr.AeroScriptParser;
import no.uio.aeroscript.analysis.Diagnostic.Severity;
import org.antlr.v4.runtime.ParserRuleContext;
import org.antlr.v4.runtime.Token;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.OptionalDouble;

/**
 * Checks a parsed mission before it runs.
 *
 * Goes through the statements in order and tracks two things: which variables
 * exist (and their value, when it is known without running the program) and
 * whether the drone is on the ground or in the air.
 */
public class StaticAnalyzer {

    private final List<Diagnostic> diagnostics = new ArrayList<>();

    // variable -> constant value, or empty if it depends on RANDOM
    private final Map<String, OptionalDouble> vars = new HashMap<>();
    // variable -> line it was defined on, for the "never used" warning
    private final Map<String, Integer> unused = new LinkedHashMap<>();

    private boolean airborne = false;
    private int lastLine = 1;

    public List<Diagnostic> analyze(AeroScriptParser.ProgramContext program) {
        diagnostics.clear();
        vars.clear();
        unused.clear();
        airborne = false;

        for (var st : program.statement()) {
            lastLine = line(st);
            if (st.letStmt() != null)    checkLet(st.letStmt());
            if (st.moveStmt() != null)   checkMove(st.moveStmt());
            if (st.waitStmt() != null)   checkWait(st.waitStmt());
            if (st.actionStmt() != null) checkAction(st.actionStmt());
        }

        if (airborne) {
            warning(lastLine, "the mission ends with the drone still in the air, add LAND at the end");
        }
        unused.forEach((name, line) -> warning(line, "variable '" + name + "' is never used"));
        return List.copyOf(diagnostics);
    }

    public static boolean hasErrors(List<Diagnostic> diagnostics) {
        return diagnostics.stream().anyMatch(Diagnostic::isError);
    }

    // --- statements ---

    private void checkLet(AeroScriptParser.LetStmtContext ctx) {
        String name = ctx.ID().getText();
        OptionalDouble value = eval(ctx.expression());
        if (vars.containsKey(name)) {
            warning(line(ctx), "variable '" + name + "' is defined again, the old value is replaced");
        }
        vars.put(name, value);
        unused.put(name, line(ctx));
    }

    private void checkMove(AeroScriptParser.MoveStmtContext ctx) {
        if (!airborne) {
            error(line(ctx), "MOVE while the drone is on the ground, use TAKEOFF first");
        }
        eval(ctx.point().expression(0));
        eval(ctx.point().expression(1));
        if (ctx.optSpeed() != null) mustBePositive(ctx.optSpeed().expression(), "SPEED");
        if (ctx.optTime() != null)  mustBePositive(ctx.optTime().expression(), "TIME");
    }

    private void checkWait(AeroScriptParser.WaitStmtContext ctx) {
        OptionalDouble d = eval(ctx.expression());
        if (d.isPresent() && d.getAsDouble() < 0) {
            error(line(ctx), "WAIT cannot be negative (got " + fmt(d.getAsDouble()) + ")");
        }
        if (ctx.optTime() != null) mustBePositive(ctx.optTime().expression(), "TIME");
    }

    private void checkAction(AeroScriptParser.ActionStmtContext ctx) {
        if (ctx.TAKEOFF() != null) {
            if (airborne) error(line(ctx), "TAKEOFF while the drone is already in the air");
            airborne = true;
        } else {
            if (!airborne) error(line(ctx), "LAND while the drone is already on the ground");
            airborne = false;
        }
    }

    private void mustBePositive(AeroScriptParser.ExpressionContext e, String what) {
        OptionalDouble v = eval(e);
        if (v.isPresent() && v.getAsDouble() <= 0) {
            error(line(e), what + " must be greater than 0 (got " + fmt(v.getAsDouble()) + ")");
        }
    }

    // --- expressions ---
    // Returns the value if it can be worked out without running the program,
    // and reports problems found along the way.

    private OptionalDouble eval(AeroScriptParser.ExpressionContext ctx) {
        return evalAdd(ctx.addExpr());
    }

    private OptionalDouble evalAdd(AeroScriptParser.AddExprContext ctx) {
        OptionalDouble left = evalMul(ctx.mulExpr(0));
        for (int i = 1; i < ctx.mulExpr().size(); i++) {
            String op = ctx.getChild(2 * i - 1).getText();
            OptionalDouble right = evalMul(ctx.mulExpr(i));
            left = combine(left, right, op);
        }
        return left;
    }

    private OptionalDouble evalMul(AeroScriptParser.MulExprContext ctx) {
        OptionalDouble left = evalUnary(ctx.unaryExpr(0));
        for (int i = 1; i < ctx.unaryExpr().size(); i++) {
            String op = ctx.getChild(2 * i - 1).getText();
            OptionalDouble right = evalUnary(ctx.unaryExpr(i));
            if (op.equals("/") && right.isPresent() && right.getAsDouble() == 0) {
                error(line(ctx.unaryExpr(i)), "division by zero");
                left = OptionalDouble.empty();
                continue;
            }
            left = combine(left, right, op);
        }
        return left;
    }

    private OptionalDouble evalUnary(AeroScriptParser.UnaryExprContext ctx) {
        if (ctx instanceof AeroScriptParser.UnaryNegContext neg) {
            OptionalDouble v = evalUnary(neg.unaryExpr());
            return v.isPresent() ? OptionalDouble.of(-v.getAsDouble()) : v;
        }
        return evalPrimary(((AeroScriptParser.UnaryPrimContext) ctx).primary());
    }

    private OptionalDouble evalPrimary(AeroScriptParser.PrimaryContext ctx) {
        if (ctx.NUMBER() != null) {
            return OptionalDouble.of(Double.parseDouble(ctx.NUMBER().getText()));
        }
        if (ctx.ID() != null) {
            String name = ctx.ID().getText();
            if (!vars.containsKey(name)) {
                error(line(ctx), "variable '" + name + "' is used before it is defined with LET");
                return OptionalDouble.empty();
            }
            unused.remove(name);
            return vars.get(name);
        }
        if (ctx.expression() != null) {
            return eval(ctx.expression());
        }
        if (ctx.RANDOM() != null) {
            if (ctx.range() != null) {
                OptionalDouble lo = eval(ctx.range().expression(0));
                OptionalDouble hi = eval(ctx.range().expression(1));
                if (lo.isPresent() && hi.isPresent() && lo.getAsDouble() > hi.getAsDouble()) {
                    error(line(ctx), "RANDOM range is backwards, [" + fmt(lo.getAsDouble())
                            + ", " + fmt(hi.getAsDouble()) + "] has the low value last");
                }
            }
            return OptionalDouble.empty();
        }
        if (ctx.POINTKW() != null) {
            error(line(ctx), "POINT used where a number was expected");
            return OptionalDouble.empty();
        }
        return OptionalDouble.empty();
    }

    private static OptionalDouble combine(OptionalDouble l, OptionalDouble r, String op) {
        if (l.isEmpty() || r.isEmpty()) return OptionalDouble.empty();
        double a = l.getAsDouble(), b = r.getAsDouble();
        return OptionalDouble.of(switch (op) {
            case "+" -> a + b;
            case "-" -> a - b;
            case "*" -> a * b;
            default -> a / b;
        });
    }

    // --- helpers ---

    private void error(int line, String msg)   { diagnostics.add(new Diagnostic(Severity.ERROR, line, msg)); }
    private void warning(int line, String msg) { diagnostics.add(new Diagnostic(Severity.WARNING, line, msg)); }

    private static int line(ParserRuleContext ctx) {
        Token t = ctx.getStart();
        return t != null ? t.getLine() : 0;
    }

    private static String fmt(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.valueOf(v);
    }
}

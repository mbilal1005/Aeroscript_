package no.uio.aeroscript.analysis;

public record Diagnostic(Severity severity, int line, String message) {

    public enum Severity { ERROR, WARNING }

    public boolean isError() {
        return severity == Severity.ERROR;
    }

    @Override
    public String toString() {
        String kind = severity == Severity.ERROR ? "error" : "warning";
        return kind + " on line " + line + ": " + message;
    }
}

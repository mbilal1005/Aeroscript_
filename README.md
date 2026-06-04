# Aeroscript

A domain-specific language (DSL) for programming drone flight missions. You write a mission in a small, readable language, and Aeroscript parses and interprets it through a full language pipeline built with ANTLR.

## What it does

Aeroscript lets you describe a drone mission as a sequence of instructions — take off, move to a point, wait, land — with variables and arithmetic. The interpreter walks the parse tree and executes each instruction, printing the resulting flight steps.

## Language pipeline

```
.aero source
     ↓
  Lexer        — ANTLR-generated tokenizer
     ↓
  Parser       — builds a parse tree from the grammar
     ↓
 Interpreter   — visitor that walks the tree and executes instructions
```

The grammar lives in [`AeroScript.g4`](aeroscript_v2/src/main/antlr/AeroScript.g4); ANTLR generates the lexer, parser, and visitor base class from it.

## Language overview

```
TAKEOFF
LET a = 3 * 4
MOVE TO POINT (a, 5) SPEED 2
WAIT 10
LAND
```

**Statements**

| Statement | Description |
|-----------|-------------|
| `TAKEOFF` | Launch the drone |
| `LAND` | Land the drone |
| `MOVE TO POINT (x, y)` | Move to a coordinate. Optional `SPEED <expr>` and `TIME <expr>` |
| `WAIT <expr>` | Hold for a duration. Optional `TIME <expr>` |
| `LET <name> = <expr>` | Bind a variable |

**Expressions** support arithmetic (`+ - * /`), unary minus, parentheses, variables, numbers, and randomness:

- `RANDOM` — a random value
- `RANDOM [lo, hi]` — a random value in a range
- `POINT (x, y)` — a coordinate

Comments use `// line` or `/* block */`.

## Tech Stack

- **Java**
- **ANTLR 4** — grammar, lexer, parser, and visitor generation
- **Gradle** — build, test, and packaging (application + shadow plugins)
- **JUnit 5** — tests

## Getting Started

```bash
git clone https://github.com/mbilal1005/Aeroscript
cd Aeroscript/aeroscript_v2

# Run the built-in demo
./gradlew run

# Run your own mission file
./gradlew run --args="path/to/program.aero"

# Run the tests
./gradlew test

# Build a runnable JAR
./gradlew shadowJar
```

## Project Structure

```
aeroscript_v2/
├── src/main/antlr/AeroScript.g4          # Language grammar
├── src/main/java/no/uio/aeroscript/
│   ├── Main.java                         # Entry point
│   ├── Interpreter.java                  # Visitor-based interpreter
│   ├── ast/                              # AST node definitions
│   ├── runtime/                          # Runtime evaluation
│   └── type/                             # Point, Range, Memory types
└── src/test/java/...                     # JUnit tests
```

---

*Built as a course project in programming language design at the University of Oslo.*

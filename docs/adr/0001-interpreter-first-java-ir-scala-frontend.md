# ADR-0001: Interpreter first, IR in Java, front end in Scala

- Status: Accepted
- Date: 2026-12-18

## Context

The project runs a declared subset of COBOL on the JVM. Its output must be byte-identical
to GnuCOBOL's for every program and input inside that subset. Correctness is measured by
differential tests against GnuCOBOL, and the subset grows one construct at a time.

Three choices shape the code base from the first commit:

1. how a compiled program executes,
2. what language the intermediate representation (IR) is written in, since every module
   depends on it,
3. what language the front end (lexer, preprocessor, parser, PIC typing) is written in.

## Decision

**Execute by interpreting the IR.** `engine` walks the IR and calls `runtime` for storage,
data representation, MOVE and arithmetic. We do not generate JVM bytecode or Java source
yet. Code generation becomes a candidate only when the interpreter is correct across the
subset and a measured workload shows that interpretation is the bottleneck. A generator
would then be checked against the interpreter as well as against GnuCOBOL.

**Write the IR in Java, as records and sealed interfaces, with no logic.** `ir` is the
contract between the front end and everything after it. Records give value equality and
immutability. Sealed interfaces let the Java modules switch over IR nodes exhaustively.
Every downstream module is Java and depends on `ir` without depending on Scala.

**Write the front end in Scala 3, in its own module.** Lexing and parsing COBOL means many
small immutable data types and heavy pattern matching, which Scala expresses directly. The
front end is hand-written recursive descent with no parser generator. COBOL's reference
format (sequence area, indicator column, continuation, the column-72 margin) needs a
hand-written reader anyway. Every rejection must also name the construct and line, which a
hand-written parser controls precisely. The front end's public API stays Java-friendly: an
object method taking source bytes and returning IR, and a case class diagnostic carried by
an exception.

## Consequences

- The interpreter is slower than generated code. That is acceptable while correctness is
  the goal, and the interpreter stays the reference if a code generator is added later.
- The build compiles two languages. The Scala version is pinned to the current LTS line in
  the version catalog, and only `frontend` applies the Scala plugin.
- The Scala standard library is on the classpath of every module that depends on
  `frontend`. It is an `api` dependency, because Java callers compile against the
  diagnostic case class.
- Scala code builds IR with `asJava` conversions. IR records copy their lists, so the IR
  stays immutable whichever language built it.
- Text in the IR is a `String` holding one `char` per source byte (ISO-8859-1). This avoids
  `byte[]` fields, which break record equality, and keeps source bytes exact.

## Alternatives considered

- **Generate bytecode from the start.** Rejected: it ties semantic fixes to codegen
  changes and slows down growing the subset construct by construct.
- **IR in Scala.** Rejected: every Java module would then depend on Scala types and the
  Scala library, and Java pattern matching over Scala ADTs is awkward.
- **A parser generator (for example ANTLR).** Rejected for now: the reference format and
  the need for precise, construct-naming rejections both favour a hand-written reader and
  parser. Revisit if the grammar outgrows what recursive descent keeps readable.

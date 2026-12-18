# Semantics notes

What the pinned GnuCOBOL does, observed by running probe programs, not taken from a manual or
from memory. Each note names the corpus program that keeps it checked, where there is one.

The reference is GnuCOBOL 3.1.2 with the flags in
[ADR-0002](adr/0002-oracle-native-package-and-wsl.md).

## Output

- `DISPLAY` writes its operands with nothing between them and ends the line with a single line
  feed (`0x0A`). Trailing spaces in a literal are written. (`hello`, `several-operands`)
- `NO ADVANCING` leaves out the line feed and nothing else. (`no-advancing-mixed`)
- A line left open when the run ends stays open: no line feed is added at exit.
  (`no-advancing-at-end`)

## Numeric literals, items and moves

The tables list what was observed and the corpus program that shows it. The last column says where
a rule needs a second look:

- **surprising**: not what someone who knows COBOL would expect.
- **open**: standard COBOL forbids the case, or leaves the result to the compiler. The output is
  GnuCOBOL's own choice, and another compiler may differ. This is our reading of the standard, not
  something a probe can show.

### DISPLAY of numbers

| Rule | Corpus program | Note |
|------|----------------|------|
| A numeric literal is shown as written: leading and trailing zeros, decimal point and sign all stay. `+5` is shown with its plus. | `display-numeric-literal-forms` | |
| A negative zero is shown with a plus: `-0` gives `+0`, `-0.00` gives `+0.00`. | `display-negative-zero-literal` | surprising |

## End of the run

- `STOP RUN` ends the run with exit code 0.
- A program without `STOP RUN` ends after its last statement, also with exit code 0.
  (`no-stop-run`)
- Statements after `STOP RUN` compile and never run. (`after-stop-run`)

## Compiler messages that mean nothing

- Every successful `cobc` run prints `warning: "_FORTIFY_SOURCE" redefined`. It comes from the C
  flags Ubuntu built the package with and says nothing about the COBOL program. The exit code
  of `cobc` is what counts.

## Source text

- Trailing spaces up to column 72 are part of a literal that continues on the next line. Spaces
  from column 73 on are not. (`continuation`, `continued-trailing-spaces`)
- A continued line that ends before column 72 counts as filled up with spaces to column 72.
  `DISPLAY "AB` continued by `"CD"` displays `AB`, 50 spaces, then `CD`, although the file holds no
  trailing spaces. An editor that strips trailing spaces does not change the program.
  (`continued-short-line`)
- Text from column 73 is ignored, also when it would close a literal. `cobc` warns when a line is
  longer than 512 bytes and still reads columns 8-72 correctly. (`past-column-72`, `long-lines`)
- An empty literal is not empty: `DISPLAY ""` displays one space. `cobc` says so in a warning
  ("alphanumeric literal has zero length; a SPACE will be assumed"). Each empty literal in a list
  of operands adds its own space. (`empty-literal`)
- The continuation of a literal may start in area A, columns 8-11. `cobc` accepts it without a
  warning under `-std=default`. (`continuation-in-area-a`)
- A continuation whose opening delimiter is in column 72, with no room for text after it, does not
  compile. One in column 71 does. The front end rejects the first form too.
- The longest literal `cobc` compiles has 8191 characters, counting a doubled delimiter once. The
  front end rejects anything longer.
- A literal that is already closed can still be continued: `DISPLAY "AB"` followed by a
  continuation line with `"CD"` displays `ABCD`, with a warning about continued words. The front end
  rejects this form, and also comment or blank lines inside a continued literal, which `cobc`
  accepts.

## Program names

- The program name becomes the name of a C function, so some names do not compile although COBOL
  has nothing against them: `main`, `printf`, `int`, `class`, and in capitals `FILE` and `EOF`. Case
  matters: `MAIN` and `Printf` are fine. None of the clashes with C has a hyphen.
- A name longer than 31 characters does not compile.
- Most reserved words compile as a program name, even `IS` and `DATE`. These do not, in any
  spelling: `END-OF-PAGE`, `EOP`, `FUNCTION`, `INVALID`, `NULL`, `OVERFLOW`, `PIC`, `PICTURE`,
  `SUPPRESS`, `WHEN`.
- The front end rejects all of these. Its list was made by compiling and running one program for
  each of about 5,000 names: every reserved word, every name visible in the C code generated for
  an M0 program, every function exported by the C library, the maths library and `libcob`, the
  keywords of C and C++, and every lower-case word inside the `cobc` executable. Names that
  compiled also ran correctly. A new construct can bring in other C headers, so repeat this when
  the subset grows.

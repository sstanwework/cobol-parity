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

### What is stored

An item holds one byte per character or digit. The decimal point takes no byte. The sign of a signed
item is in its last byte: a negative item has `0x40` added to its last digit, so the digits 0 to 9
become `p` to `y`. A positive item holds plain digits. (`display-sign-byte`)

### Items and VALUE

| Rule | Corpus program | Note |
|------|----------------|------|
| An item without `VALUE` starts as spaces if it is alphanumeric, and as zero if it is numeric. | `items-without-value` | open |
| Text in an alphanumeric item starts at the left, is filled up with spaces and is cut on the right. | `value-alphanumeric` | |
| A number in a numeric item is lined up at the decimal point. Digits that do not fit are lost at either end, high-order ones included. `cobc` only warns. | `value-numeric` | open |
| The sign survives when digits are lost. When all that is left is zeros, the item shows a plus. | `value-signed` | |
| `SPACE` fills an alphanumeric item with spaces, `ZERO` with the character `0`. | `value-figurative` | |
| A whole number as the `VALUE` of an alphanumeric item: its digits start at the left, and the sign is dropped. | `value-number-in-alphanumeric-item` | open |
| Text as the `VALUE` of a numeric item is stored as it stands, from the left, with spaces after it. `PIC 9(5) VALUE "42"` holds `42` and three spaces, not `00042`. | `value-text-in-numeric-item` | surprising, open |
| A repetition count can have leading zeros, and can follow several symbols: `XX(3)` is four characters. | `picture-forms` | |

### DISPLAY

| Rule | Corpus program | Note |
|------|----------------|------|
| An alphanumeric item is shown at its full length, with its trailing spaces. | `display-alphanumeric-item` | |
| An unsigned item is shown with every digit of its picture, leading zeros included. | `display-unsigned-item` | |
| A signed item always has its sign in front, `+` included. Zero has a plus. | `display-signed-item` | open |
| The implied decimal point is shown when digits follow it. `PIC V99` shows nothing in front of it, and `PIC 9V` shows no point. | `display-decimal-item` | open |
| A numeric literal is shown as written: leading and trailing zeros, decimal point and sign all stay. `+5` is shown with its plus. | `display-numeric-literal-forms` | |
| A negative zero is shown with a plus: `-0` gives `+0`, `-0.00` gives `+0.00`. | `display-negative-zero-literal` | surprising |
| A byte that is not a digit is shown as it is, but a capital `B` is shown as a space. | `display-bad-digits` | surprising, open |
| After the decimal point only digits and `+`, `-`, `,`, `/`, `B` are treated that way. Every other byte, a space included, is shown as `0`. | `display-bad-fraction` | surprising, open |
| When the last byte of a signed item is neither a digit, `p` to `y`, nor a space, it counts as `0`. | `display-bad-sign-byte` | surprising, open |
| A negative item shows a plus only if every byte is the digit zero. Two spaces and a negative zero show as `-  0`. | `display-bad-zero` | surprising, open |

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

## Data names

- GnuCOBOL refuses 594 words as data names. The front end refuses the same ones, and takes every other
  word. The list was made by compiling one program for each of the 1,146 words that `cobc` lists as
  reserved words, intrinsic functions, mnemonic names and system names, with the word as an item that
  is declared, displayed and moved. Words that compiled also ran correctly. `CONSOLE`, `PRINTER` and
  `MAX` are among the words that can be used. (`data-names`)
- A name can have 63 characters, start with a digit, contain two hyphens in a row, and be the same as
  the program name. Case does not matter. (`data-names`)
- Two items can have the same name if no statement uses it. The front end rejects this.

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
  the subset grows. For data items and `MOVE` the generated code brought in eight new names, and none
  of them clashes.

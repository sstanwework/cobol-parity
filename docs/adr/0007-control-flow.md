# ADR-0007: A program runs as a flat list of steps

- Status: Accepted
- Date: 2026-12-20

## Context

Paragraphs, `PERFORM` and `GO TO` let a run leave a statement and come back to it much later, or never. The
interpreter of [ADR-0001](0001-interpreter-first-java-ir-scala-frontend.md) walked nested lists of statements, and
that cannot express it. These questions came up:

- How does a `PERFORM` return when ranges overlap, when `GO TO` leaves a range, or when a paragraph performs itself?
- What exactly do the loops read, and when?
- What happens to a program that never ends, or that opens more and more `PERFORM`s?

The answers were found with probe programs and in the C code that GnuCOBOL 3.1.2 generates, and written down as small
models before any of it was implemented. The models were compared with GnuCOBOL on random cases: 1,608 programs with
every kind of range, jump and loop, and 25,000 numbers with random bytes as a count or behind `DEPENDING ON`. There was
no difference.

## Decision

### The engine goes through a list of steps

Before a run, the engine turns the program into one list. Each step does one thing: it runs a simple statement,
calculates, tests a condition, counts, jumps, opens a `PERFORM`, or marks the end of a paragraph or section. A run is a
position in this list, the frames of the open `PERFORM`s, and the counters of the loops with `TIMES`. GnuCOBOL's C code
has the same shape, with labels and `goto`.

The intermediate representation keeps its sections, paragraphs and nested statements. It says what the program says,
and only the engine needs to know where a statement ends in the list.

### Only the newest PERFORM returns

Every `PERFORM` of a paragraph or section opens a frame with two things: where its range ends, and where to go on
afterwards. At the end of each paragraph and section, GnuCOBOL compares that end with the newest frame, and with no
other. If it is the one, the frame is closed and the run goes back. If not, the run goes on with what follows in the
source. Everything else is a result of this rule:

| Situation | What happens |
|-----------|--------------|
| `GO TO` leaves a range | The frame stays open. When the run reaches the end of the range later, it returns even then |
| A range ends inside a range that is performed from within it | The inner end closes the inner frame only |
| A range performs one that goes further than its own end | The run passes its own end, because that belongs to an older frame |
| `PERFORM B THRU A`, where A stands first | The run goes on from B until it gets to the end of A, or the program ends |
| A paragraph performs itself | Works like any other `PERFORM` |
| The program ends with frames open | It ends normally |

`EXIT PARAGRAPH` goes to the end of the paragraph, in front of this comparison. `EXIT SECTION` goes to the end of the
section, behind the comparison for its last paragraph. So `PERFORM A THRU B` does not return when B is the last
paragraph of a section and leaves it by `EXIT SECTION`.

### Loops

- The count of `n TIMES` is read once, as a number of 64 bits. It counts down to zero, so zero and negative numbers run
  nothing. The counter belongs to the statement and not to the frame. When a paragraph performs itself inside of such a
  loop, both runs use the same counter.
- `VARYING` starts its item with a `MOVE` and steps it with an `ADD`, and GnuCOBOL generates the same code for them as
  for these statements. The intermediate representation holds a `Move` and an `Update`, so overflow, cut decimal places
  and lost signs follow the rules of [ADR-0005](0005-exact-decimal-arithmetic.md). `BY` is read again at every step.
- `AFTER` is a loop inside a loop. The inner item is set when the outer loop starts, and again after each outer step,
  *before* the outer condition is tested. So it has its start value again when the whole statement is done.
- `TEST AFTER` tests behind the statements and in front of the step. So the item keeps the value that ended the loop.
- `EXIT PERFORM` leaves the whole statement with all its levels. `EXIT PERFORM CYCLE` goes to the end of the innermost
  one.

### More than 254 open PERFORMs stop the run

GnuCOBOL keeps the frames in an array of 255 and uses the first one for the program itself. It does not check for the
end of the array. A program that opens more overwrites other memory: at 256 the output still looked right, and at 1,000
the program crashed. Recursion gets there, and so does an ordinary loop that leaves a performed paragraph by `GO TO`
again and again. How deep a run gets is not known before the run.

There is no result to match. The engine stops the run with a diagnostic where the 255th frame would be opened.

From the 255th open `PERFORM` on, nothing is compared. What GnuCOBOL does there depends on whatever lies behind the
array, and that can change with the program, its data items, the C compiler and the C library. Output that looks right
is luck, not a rule: in probes, 255, 256 and 300 open frames still gave the expected output, and 1,000 crashed. Matching
it would copy one accident, and a test that passed on it could fail on the next machine. So the stop is a failure
everywhere and never a pass: `run` and `diff` return 2, and the fuzzer reports such a program as a finding of its own
kind. The corpus shows both sides of the line. `corpus/m5/accepted/perform-254-open.cbl` is compared like any other
program. `corpus/m5/stopped/perform-255-open.cbl` is only checked for the diagnostic, and no test gives it to GnuCOBOL.

### A step limit stops runs that do not end

The engine counts its steps and stops the run with a diagnostic at a limit. The diagnostic names the line of the last
statement. For `run` and `diff` the limit is 100 million steps, and `--max-steps` changes it. For generated programs it
is one million, and the generator stays far below it.

### A stopped run is never a pass

- `run` writes the output up to that point and returns exit code 2. `diff` compares nothing and returns 2 too.
- For generated programs our side runs first. A run that the engine stops is a finding of its own kind, and the program
  is not given to GnuCOBOL, where it might not end either.
- A program that ends on our side and not on GnuCOBOL's within its time limit is another kind of finding. GnuCOBOL's
  output has a limit on its size as well.
- The shrinker drops a candidate that is stopped, unless it reduces a finding of that kind.

The generator writes programs that end because of how they are built, not because of a trial run. `PERFORM` and `GO TO`
only lead to paragraphs further down. Then each frame goes back to a later place than the one before it, so there cannot
be more frames than the program has steps. Take these places from the oldest frame to the newest, followed by the
current position. Every step makes this sequence larger, in the order of a dictionary where the end of a word comes
behind all letters. So the run ends, however the ranges overlap. Loops have a fixed bound, and the few jumps back are
behind a counter that is never set again.

## Consequences

- A statement can run many times. The rule coverage can no longer work out what is left of a program from the text. It
  resumes a run at a step instead, with other bytes in storage or at another step.
- A run can be stopped and resumed at every step. Checkpoints can build on that.
- The list costs one pass over the program before the run.

## Alternatives considered

- **Walking the tree, with an exception or a signal for `GO TO`.** Rejected: a frame that was left open returns into the
  middle of a statement that the walk has already left.
- **One return address per paragraph, as some compilers have it.** Rejected: recursion and overlapping ranges give other
  results than GnuCOBOL.
- **Rejecting recursion and jumps out of a range.** Rejected: up to 254 frames the result is certain, and programs rely
  on it.
- **No step limit for `run`.** Rejected: a batch job that never ends and says nothing is worse than a message. Whoever
  needs more steps can ask for them.

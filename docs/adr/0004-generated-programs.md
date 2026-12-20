# ADR-0004: Generated programs, and how a failing one is reduced

- Status: Accepted
- Date: 2026-12-19

## Context

The corpus holds the cases someone thought of. Programs made at random found others, among them a
memory error in GnuCOBOL. For that to be a tool and not a one-off script:

- a seed must give the same program on every machine
- a difference between the two sides must be reduced to something a person can read
- the reduced program must still be one the project promises to run correctly

## Decision

### A seed and a size give one program

The generator is our own code over `SplittableRandom`. It uses only `nextLong` and `split` and
derives bounded numbers itself, because the JDK does not promise that `nextInt(bound)` keeps its
sequence between releases.

The generator has a version number. A test pins the hash of the source for a few seeds. A change to
what the generator produces changes a hash, so it cannot go unnoticed, and it takes a new version
number in the same commit. A seed means something only together with a version.

### Valid by construction

The generator knows the rules of the subset itself. It does not ask the front end whether a program is
fine, and nothing filters out a program that either side refuses. Such a refusal is a finding: either
the generator, the front end or our idea of GnuCOBOL is wrong.

### Passages for rules that chance does not reach

*Added with generator version 6.*

Some rules matter only when several statements fit together: a quotient that is rounded where that changes
the remainder, or a literal that is used in a sum and later in a division. Statements drawn one by one
get there in one of a hundred programs. So a program also gets a few short passages made for such rules,
with random values, items and wording. A passage is written as COBOL text and read into the model. It
does not know what GnuCOBOL does with it. All families of passages come once before one comes again.

### The generator builds a model, and a printer writes it down

A program is a model of items, statements and layout. Layout means gaps, line breaks, comments, columns,
letter case and text past column 72. It is data in the model. The printer makes no random choices, so
removing one statement leaves the rest of the source as it was.

### Every program is built twice by GnuCOBOL

- The program as generated gives standard output and the exit code.
- The same program with a `REDEFINES` behind each item, and a `DISPLAY` of them at the end, gives the
  bytes the items hold.

One build with the additions would be cheaper. It would also compare a program that is not the generated
one, with other things in memory around its items, and that can hide an error.

### What counts as a finding

| Finding | Meaning |
|---------|---------|
| Rejected by the front end, or an exception on our side | Our error, or the generator's |
| Not compiled by GnuCOBOL | The front end accepts too much |
| Warning from the C compiler | GnuCOBOL generated doubtful C code |
| The two GnuCOBOL builds differ from each other | The result depends on what is in memory |
| Exit code, standard output or stored bytes differ | Our error, or an accident in GnuCOBOL |

The third and fourth count even when the output is equal. A `VALUE` that runs over the end of its item is
one example: mostly nothing shows, and then one program ends with a wrong exit code. Such a form has no
result to match, so someone has to decide what to do with it.

### Reducing a program stays inside the subset

The shrinker changes the model, not the text. Every candidate is therefore a program the generator could
have built. A candidate counts only if:

- the front end accepts it. The front end is what defines the subset. If its rejection is the finding, the
  same rejection must come back instead
- it fails in the same way as the original program. Otherwise the search can wander off to a different
  error

A candidate that fails in another way is reported as a finding of its own.

The result does not depend on timing. Candidates have a fixed order and are tried in groups of a fixed
size. The first one in that order that still fails is taken, whichever finished first.

It always ends, because every candidate is smaller than the program it came from by one fixed measure. It
always ends with a failing program, because the current program is only ever replaced by one that was seen
to fail.

### Coverage is counted by rule

Each rule in [the semantics notes](../semantics-notes.md) has an id, and code that recognises a run in
which it matters. A test requires that this code fires for the corpus program the notes name for the rule.

*Changed with generator version 6:* a rule matters if the run would end with another output, exit code or
stored bytes without it. Before, it was enough that the rule applied. A rounded quotient that another
statement overwrites proves nothing, because a mistake in it would not show.

*Changed with generator version 7:* "without it" means that the other rules apply, and not that something
simpler happens. Two items with equal pictures are compared byte by byte. Without this rule the one for
other whole items would apply, and for spaces it gives the same answer. Breaking rules in the code one at a
time shows whether a check is right: the programs that fail are those in which the rule counts.

The report says how many programs of a seed range exercise each rule, and names the rules without any.

## Consequences

- Two builds per program halve the throughput.
- A new rule in the notes needs an id and a check, or the tests fail.
- Changing the generator makes old seeds useless. A failure worth keeping is therefore kept as a corpus
  program, not as a seed.

## Alternatives considered

- **A property-based testing library.** Rejected: seeds and shrinking would depend on the library's
  version, and the shrinking would have to be written anyway to stay inside the subset.
- **Shrinking the text line by line.** Rejected: most candidates would not be valid programs, and the
  subset's rules would be enforced by luck.
- **Comparing only output.** Rejected: `DISPLAY` does not show every byte as it is stored.

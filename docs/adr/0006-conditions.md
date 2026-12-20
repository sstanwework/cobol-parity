# ADR-0006: Conditions are read and compared as GnuCOBOL does it

- Status: Accepted
- Date: 2026-12-20

## Context

`IF` and `EVALUATE` need conditions. Three questions come up, and neither the COBOL standard nor common sense
answers them for GnuCOBOL 3.1.2:

- What does a condition mean when parts of it are left out, as in `A > B AND NOT C`?
- What is compared with what when a number meets a text, or when the bytes of a number are not digits?
- What happens when an expression in a condition divides by zero?

The answers here were found with probe programs, and written down as small models before any of it was
implemented. The models were compared with GnuCOBOL on random cases: 80,200 for comparisons of items and literals,
18,000 for class and sign conditions, 9,600 for expressions, and 22,700 for how a condition is read. There was no
difference in what a condition means. GnuCOBOL accepts 22 of those conditions that the model refuses.

## Decision

### Conditions are read with a stack

A grammar for conditions would be the usual way, and it would be wrong. GnuCOBOL puts the parts of a condition
on a stack and combines them by rank: arithmetic first, then comparisons, `NOT`, `AND` and `OR`. While it does
so it remembers the last subject and the last operator, and these fill in what is left out. So the meaning of a
part depends on the order in which the parts before it were combined:

| Condition | Meaning |
|-----------|---------|
| `A = 5 OR 6` | `A = 5 OR A = 6` |
| `A NOT = 5 OR 6` | `A NOT = 5 OR A NOT = 6` |
| `NOT A = 5 OR 6` | `(NOT A = 5) OR A = 6` |
| `A = 5 OR NOT 6` | `A = 5 OR NOT (A = 6)` |
| `A = (B OR C)` | `A = B OR A = C` |
| `A = (B OR C = D)` | `C = B OR C = D` |
| `A = (B = C)` | `B = C` |
| `A = B OR (C AND D > E)` | `A = B OR (D > C AND D > E)` |

The front end does the same with the same stack. The result has every subject and operator in its place, so
nothing behind the front end knows that something was left out.

Some combinations make no sense and still compile with GnuCOBOL, such as `A = B AND > NOT C`. The front end
rejects what its stack cannot put together.

### There is one statement for decisions

`IF` and `EVALUATE` both become a `Choice`: branches that are tried in order, each with a condition, and the
statements to run when none applies. GnuCOBOL translates `EVALUATE` in the same way. Each `WHEN` compares the
subjects anew, and that can be seen, because reading an item can repair its sign and a literal can get more
decimal places ([ADR-0005](0005-exact-decimal-arithmetic.md)).

Condition names, sign conditions, `SPACE` and `ZERO` disappear in the front end too. A condition name is a list of
comparisons joined by "or", `A IS POSITIVE` is `A > 0`, and `SET N TO TRUE` is a `MOVE` of the first value of `N`.

Evaluation goes from left to right and stops as soon as the result is certain. That is what the generated C code
does, and a comparison that is not reached repairs nothing.

### Which numbers are compared depends on sizes, scales and sides

With digits in storage every way gives the same result: numbers are compared by their value. Other bytes make
the difference, and there are four ways to read them:

| Comparison | How the bytes count |
|------------|---------------------|
| Two unsigned items with the same digits and decimal places | As they are, byte by byte |
| The right side, when it is a whole item of up to 18 digits | Every byte counts as its distance from `0`, in 64 bits. The sign is repaired in storage |
| The left side, when it is such an item too, or such an item beside a whole literal of up to 64 bits | In the same way, but a last byte that can be no digit counts as 0 and stays in storage |
| Everything else | As in arithmetic ([ADR-0005](0005-exact-decimal-arithmetic.md)) |

`runtime` has these in one class, and the engine does not know about them.

### What the compiler settles is settled in the front end

GnuCOBOL's compiler compares the number of digits of a literal with the picture of the item beside it. When the
literal has more digits in front of the point, the result is certain, and the compiler writes it down instead of a
comparison. It forgets the sign while doing so: for `N PIC S9(3)` the condition `N > -1000` is always false. The
front end puts a constant in the same places. Nothing is read then, so nothing is repaired.

The compiler does not find an item in parentheses, so `(N) > -1000` is left to the program and is true. It finds a
number in parentheses, but not how long a text is. In `EVALUATE` the parentheses are gone before it looks. So the
front end remembers which values had parentheses around them.

### A division by zero can still be compared

In arithmetic a division by zero leaves the receivers alone. A condition has no receiver. GnuCOBOL marks the result
with a scale that no number has, -32768, keeps the digits of the dividend, and then compares the two sides like
any others. So the result counts as the dividend with thousands of zeros behind it: larger than any number, or
smaller if it is negative, and equal to itself. An operation on such a result keeps the digits of its left side.

This is predictable, so the engine does it too. Rejecting it is not possible, because only the run shows whether a
divisor is zero.

### What is rejected

- **A comparison that reads an item of 20 or more digits as a number, when the item can hold a byte GnuCOBOL cannot
  read.** The result depends on what an earlier statement calculated. The front end finds these in the same way as
  for arithmetic. Comparing such an item as text, with an item of the same unsigned picture, or in a class
  condition is fine.
- **Comparing two literals.** GnuCOBOL settles some of these while compiling, in ways that differ from what it does
  at run time.
- **Comparing an expression with a text.** GnuCOBOL turns the text into a number, and `A + 1 = "AB"` is true when
  `A` is 11.
- **An item in front of -9223372036854775808.** GnuCOBOL generates C code for it that the C compiler warns about. The
  answer is right with the compiler of the oracle. But a warning means that nobody promises it, so it is not matched.
- **A class condition for anything but an item.** With parentheses around the item the compiled program crashes.

## Consequences

- The reader of conditions looks unusual. Its tests are lists of conditions with the meaning GnuCOBOL gives them.
- `EVALUATE` costs nothing in the engine, and a condition in the intermediate representation can be tested on its
  own.
- Another usage, such as `COMP-3`, needs its own rows in the table of comparisons.

## Alternatives considered

- **A grammar with rules for abbreviated conditions.** Rejected: it would give the meaning the standard gives them,
  and `A = (B OR C = D)` would be an error.
- **A statement of its own for `EVALUATE`.** Rejected: the engine would compare a subject once and keep the result,
  or repeat what `Choice` does.
- **Keeping condition names in the intermediate representation.** Rejected: nothing behind the front end needs the
  name.
- **Stopping the run at a division by zero in a condition.** Rejected: GnuCOBOL goes on.

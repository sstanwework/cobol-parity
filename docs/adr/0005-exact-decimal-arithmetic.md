# ADR-0005: Arithmetic on exact decimals

- Status: Accepted
- Date: 2026-12-19

## Context

`ADD`, `SUBTRACT`, `MULTIPLY`, `DIVIDE` and `COMPUTE` work on numbers that storage does not hold. An
item is digit bytes with a picture ([ADR-0003](0003-storage-is-bytes.md)), and a result can have more
digits than any item. COBOL leaves it to the compiler how precise such a result is. So the question is
which numbers GnuCOBOL calculates with, and how ours can be the same down to the last digit.

The rules here were found with probe programs. Before any of it was written, a small model of them was
compared with GnuCOBOL on 16,200 random statements, and every one agreed. That was not enough. Those
statements hardly ever showed the last places of a quotient. Formulas that multiply a quotient by a large
power of ten do, and they brought up two more rules, about literals: which results of the compiler are used
again, and that a literal can get more decimal places during a run.

## Decision

### A result is an exact decimal: an integer and a scale

In Java that is a `BigDecimal`. An operand has the scale of its picture or literal, trailing zeros
included: `2.50` has scale 2.

| Operation | Digits | Scale |
|-----------|--------|-------|
| `+` and `-` | exact | the larger of the two |
| `*` | exact | the sum of the two |
| `/` | cut towards zero, not rounded | 38, plus what the dividend's scale has more than the divisor's |
| zero divided by something | 0 | 0 |

There is no limit to the digits in front of the point. The only place where a calculation loses anything
is a division, and how much it loses depends on the scales. That is why `(A / B) * C` and `A * C / B` can
differ, and why a scale has to be kept even when it does not change the number.

### A literal can get more decimal places during a run

GnuCOBOL keeps every literal that stands behind an operator in a register. To add or subtract, it gives both
sides the same scale, and the register keeps the larger one for the rest of the run. The value is the same,
but a later division by this literal, or of a number it went into, keeps other places. So the result of a
statement can depend on the statements that ran before it.

This is predictable, and the engine does the same: `LiteralRegisters` remembers the largest scale of each
literal. Rejecting the programs in which it matters would take away ordinary ones, such as any that adds 3 to
something and divides by 3 later.

### No binary floating point

Nothing uses binary floating point. A test looks through the sources of `runtime` for it.

### A division by zero has no result

Expressions work on an `Optional<BigDecimal>`, and an operation on nothing gives nothing. The other
operands are still read, because reading an item can repair its sign byte. A receiver keeps its bytes when
there is no result.

### Storing goes through MOVE

Storing has two steps of its own. It rounds or cuts the result to the decimal places of the receiver, and
it checks whether the digits fit. Then the result becomes a numeric field, and `Move` stores it like any
other number. So there is one set of rules for how digits and signs get into storage.

### Constants are folded in the front end

GnuCOBOL's compiler calculates an operation on two literals itself, and removes zeros at the end of the
result's decimal places. `0.5 + 0.5` becomes `1` with scale 0, where the sum at run time would have scale 1.
A later division then keeps one digit less. The front end folds the same operations in the same way, so the
intermediate representation has the constant that GnuCOBOL has. A division is folded only when it comes out
even with the decimal places of the dividend: `1.00 / 0.8` is folded and `1.0 / 0.8` is not. A result with
fewer digits than decimal places, such as that of `0.2 * 0.2`, is not folded again. So a literal in the
intermediate representation has the digits that GnuCOBOL has for it, without zeros in front of a result.

### What is rejected

Two forms compile with GnuCOBOL and still have no result that is worth matching:

- **Arithmetic on an item of 20 or more digits that can hold certain bytes**, such as `-`, `.` or `z`.
  GnuCOBOL cannot read the number then, and goes on with the one that an earlier calculation left behind. The
  same `COMPUTE B = A` gave 0, 777 or 1, depending on the statements before it. The front end follows which
  numeric items such a byte can get into: through `VALUE` or `MOVE` with a text literal, and through `MOVE`
  from another such item. It rejects a statement that calculates with one of them. Storing a result into one
  is fine.
- **An operation on two literals where an operand or the result has more than 18 digits.** GnuCOBOL's compiler
  calculates it in 64 bits, and an overflow goes unnoticed:
  `31305776662060386206016153292468486272 * 4` becomes -4.

The intermediate representation has three statements, named after what they do and not after how they are
spelled:

- `Compute` stores one result in every receiver: `COMPUTE`, and every `GIVING` without `REMAINDER`.
- `Update` calculates with each receiver's own value: `ADD TO`, `SUBTRACT FROM`, `MULTIPLY BY`, `DIVIDE INTO`.
- `DivideWithRemainder` stores a quotient and a remainder.

## Consequences

- A result has the same digits on every machine, and the precision rule is one line of code.
- Adding two numbers of a few digits creates several objects. If that gets too slow, short numbers can take a
  faster way to the same result later.
- The check for bytes that cannot be read looks at the whole program and not at the order of its statements.
  It can reject a program in which the byte would be gone by the time of the calculation.
- Other usages, such as `COMP-3`, need their own way of reading and storing. The calculation in between stays.

## Alternatives considered

- **Java's `MathContext` with a fixed number of digits.** Rejected: GnuCOBOL keeps a number of decimal places,
  not a number of digits, and has no limit in front of the point.
- **A fraction, which would lose nothing in a division.** Rejected: it would be more precise than GnuCOBOL, and
  so give different digits.
- **`long` with a scale.** Rejected as the only form: 38 digits do not fit.
- **Reproducing the two rejected forms.** The first would mean copying how GnuCOBOL assigns its registers. The
  second could be done, but a program would get a wrong constant without a word.
- **Stopping at run time when an unreadable byte turns up.** Rejected: what is unsupported is rejected when the
  program is compiled, so that a program that starts is one that can finish.

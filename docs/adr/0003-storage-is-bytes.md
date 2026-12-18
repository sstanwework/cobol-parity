# ADR-0003: Storage is bytes

- Status: Accepted
- Date: 2026-12-19

## Context

A COBOL data item is a run of bytes with a picture that says how to read them. Programs can see
those bytes: a group item covers several items at once, `REDEFINES` gives one area two pictures,
and a file record is written as it stands in storage. The same is true of data that does not fit
its picture. In GnuCOBOL a numeric item can hold `ABC`, and what `DISPLAY` and `MOVE` then do
depends on each byte.

The output must match GnuCOBOL's byte for byte, so the question is what a data item is in
`runtime`.

## Decision

**WORKING-STORAGE is one byte array.** An item is a `Field`: a view with an offset and a data type.
The type is alphanumeric with a length, or numeric with a number of digits, a scale and a flag for
the sign. A field holds no value of its own. Reading it reads the array, and storing into it writes
the array.

**The bytes are the ones GnuCOBOL stores:**

- Alphanumeric items hold their characters, filled up with spaces on the right.
- Numeric items hold one ASCII digit per digit position, with no byte for the decimal point.
- The sign of a signed item is in its last byte. A negative item has `0x40` added to the last
  digit, so `-12` in `S9(3)` is `01r`. A positive item holds plain digits.

**MOVE and DISPLAY work on those bytes.** A numeric `MOVE` lines the two items up at the decimal
point and copies digit bytes one by one. It never converts them to a Java number, so leading digits
that do not fit fall off, and bytes that are not digits travel as they do in GnuCOBOL.

**Literals are fields too**, over a small array of their own. `-5` is the signed field `u`. One set
of rules then serves items and literals. Where GnuCOBOL treats a literal differently from an item
with the same content, `Move` has a separate method for literals, and
[the semantics notes](../semantics-notes.md) say where.

**Reading can write.** When GnuCOBOL reads the sign of a signed item whose last byte is neither a
digit, a space nor a negative digit, it replaces that byte with `0` in storage. Later statements see
the change, so `runtime` does the same.

`runtime` holds these rules and knows nothing about statements. `engine` walks the statements and
calls `runtime`.

## Consequences

- Group items and `REDEFINES` are more views over the same array. They need no new storage.
- Tests can compare storage itself with GnuCOBOL's, not only displayed text.
- Invalid data needs no special type or flag. It is bytes like any other.
- Arithmetic, when it comes, must decode digits first and encode the result afterwards. That costs
  time on every operation. It can be made faster later without changing what is stored.
- The encoding is the one GnuCOBOL uses on an ASCII machine. Data written by an EBCDIC system needs a
  conversion at the edge, never inside storage.

## Alternatives considered

- **A Java value per item, `BigDecimal` or `String`.** Rejected: invalid data has no value, and
  digits that fall off, negative zero and the side effect of reading a sign would each need a
  special case. Groups and `REDEFINES` would need bytes anyway, and then two copies of every item
  would have to agree.
- **One byte array per item.** Rejected: a group or a redefinition would have to cut across arrays.
- **Values in memory and bytes only at the edges, for files and groups.** Rejected for the same
  reason: every conversion is a place where the two forms can differ.

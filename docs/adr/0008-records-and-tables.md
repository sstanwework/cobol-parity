# ADR-0008: Records are byte arrays, and a reference is found at run time

- Status: Accepted
- Date: 2026-12-24

## Context

Until now every data item stood on its own at level 01 or 77, and a name was enough to find its bytes. Groups, `FILLER`,
`REDEFINES`, tables with `OCCURS`, subscripts, reference modification and `INITIALIZE` change that:

- Items lie inside other items, and several items can share the same bytes.
- Where a reference points is known only when the statement runs, and it can point past the item it names.
- A group is neither text nor a number, and moves its bytes without converting them.

[ADR-0002](0002-oracle-native-package-and-wsl.md) left open what to do when a reference leaves its item, because
GnuCOBOL runs without its checks. The answers below come from probe programs on the pinned GnuCOBOL 3.1.2. The programs
of the corpus in `corpus/m6` show each of them.

## Decision

### One byte array per record

A record is an item at level 01 or 77, together with the items at that level that redefine it. Its size is that of the
largest of them. Every record has a byte array of its own. Items inside it have an offset that the front end works out
and that never changes.

GnuCOBOL places its records in one block of memory, with gaps of zero bytes or more between them. One byte past a record
can be the next record, padding, or memory that belongs to something else. That is not known from the program, so the
engine never lets a reference leave its record.

At the start of a run, a record holds binary zeros. Then the item that is not a redefinition gets its start values:

- An elementary item with `VALUE` gets it, as before. One without gets spaces or zeros, a `FILLER` too.
- A group with `VALUE` is filled with it as text, padded with spaces. `ZERO` and `SPACE` fill all of it. Its items keep
  no `VALUE` of their own.
- A `VALUE` inside a table applies to every occurrence.
- Redefinitions get nothing. GnuCOBOL ignores their `VALUE` without a warning, and so does the engine.

So a redefinition at level 01 that is larger than its original has binary zeros behind it. Programs can read them, move
them elsewhere, and compare them, and the rules for bytes that are not digits apply to them. `DISPLAY` of a numeric
item leaves them out in front of the decimal point, and shows them as `0` behind it. One rule is their own: arithmetic
reads a number whose first byte is a binary zero as minus ten to the power of its length, without reading its sign.

### A reference is found when it is used

A reference names one item, with a qualification by `OF` or `IN` if the name is not unique. It can have subscripts and a
reference modification. The front end resolves the name, and the engine works out the place each time the reference is
used: the record, the first byte, the length, and the kind of item.

A subscript, a start or a length is one of these:

- a whole literal, checked at compile time
- an item, read as a plain item
- an item plus or minus a literal, or a length that is a plain item. These are read like the number behind
  `GO TO ... DEPENDING ON`
- a table element, which is itself a reference

GnuCOBOL reads them in three ways. A plain item as subscript or as start counts each byte as its distance from the
character `0`, in 64 bits, and keeps the lower 32 bits. Everything else counts a byte that is not a digit as zero, in an
unsigned item with up to nine digits. In other items it counts the distance as well. So ` 13` in a `PIC 9(3)` is -1587 as
a plain subscript, and 13 behind a `+ 0`. ` 3` is -157 as a plain subscript in any item, and behind a `+ 0` only in a
signed one. A signed item is always read with its distances, and reading it can repair its last byte, as in
[ADR-0003](0003-storage-is-bytes.md).

A table element on its own, as a subscript or a start, is read in a third way: as a signed item, also when it has no
sign. Its last byte is a digit, a digit with a minus sign, or a space; any other last byte becomes `0`, in the element
too. So `1)` in an element `PIC 99` is 10, where it is 3 in a plain item.

### Inside the record GnuCOBOL's arithmetic holds, outside the run stops

Without its checks GnuCOBOL takes the first byte of a reference, adds the subscripts times the size of an occurrence, and
adds the start of the reference modification. It checks none of them. The engine does the same arithmetic:

- While every byte that a reference touches lies in its record, the result is what GnuCOBOL does. In a table of 2 by 3,
  `C(1 4)` is `C(2 1)`. `T(0)` is the occurrence in front of the first one, and `X(5:3)` of a `PIC X(6)` takes a byte of
  the item behind it.
- A length of zero is matched: `DISPLAY` shows nothing, a `MOVE` to it changes nothing, and as a sender it counts as
  spaces. It touches no byte, so it never stops the run, wherever it starts. The one exception is a literal that is not
  blank, moved to an item of one byte: GnuCOBOL's compiler stores it without looking at the length, so it takes the
  byte at the start, as with length 1.
- If one byte lies outside the record, the engine stops the run. The diagnostic names the item and the line, and `run`
  and `diff` return 2. What GnuCOBOL does there depends on memory that it does not own.
- A negative length stops the run too. GnuCOBOL reads far outside the record with it and can crash.
- GnuCOBOL does the arithmetic with 32-bit integers of C, where an overflow is undefined. A subscript or a start whose
  part of the sum does not fit in 32 bits lies far outside any record, so the engine stops there too, even where the
  sum would come back inside.
- A literal moved into a reference modification longer than its item stops the run as well. GnuCOBOL makes the literal
  as long as the item, padded or cut, and moves the length of the part from it, so the bytes past the item come from
  whatever follows that literal in its memory. A part no longer than its item is matched wherever it starts, and so is
  an item, `SPACE` or `ZERO` as the sender. A literal length past the item does not compile.

Such a stop is a failure everywhere, like the 255th open `PERFORM` in [ADR-0007](0007-control-flow.md). The generator
never writes a program that gets there. `corpus/m6/stopped` shows each stop.

### Three kinds of item

| Kind | What it is | `MOVE` from or to it |
|------|------------|----------------------|
| Group | An item with items below it, at every level | Copies the bytes, pads with spaces or cuts on the right. A number goes in as it is stored, a numeric literal as its digits, with its sign only in a group at least 16 bytes longer than the digits. A group sent to a numeric item does not convert either: `12` gives `12` and three spaces in a `PIC 9(5)` |
| Text | `PIC X`, and every reference modification, also of a group or a number | The rules of the elementary `MOVE` |
| Number | `PIC 9` with `S` and `V` | The rules of the elementary `MOVE` |

Otherwise a group counts as text: `DISPLAY` shows its bytes, it is compared as text, also with a number, and `NUMERIC`
asks whether all its bytes are digits. It is never an operand of arithmetic. Neither is a reference modification.

### When the places are found

GnuCOBOL works out a place where the generated code uses it, and the engine does it at the same moment:

- `MOVE` finds its sender once and reads its bytes again for each receiver. Each receiver is found after the one in front
  of it has been stored, so `MOVE 5 TO N T(N)` stores into `T(5)`.
- With several receivers, `MOVE` copies a sender that has subscripts or a reference modification before the first
  receiver, and each receiver gets the copy. A receiver that shares bytes with the sender then changes nothing for the
  next one, a sign is repaired in the copy, and the copy goes into a number of the same picture as into one of another
  picture.
- `ADD`, `SUBTRACT`, `MULTIPLY` and `DIVIDE` with one operand and without `GIVING` find and read the operand again for each
  receiver. With several operands, with `GIVING` and in `COMPUTE`, the result is worked out once. The receivers are found
  one after the other, as in a `MOVE`.
- `DIVIDE ... REMAINDER` works out the remainder from the operands as they were before the quotient was stored.
- `INITIALIZE` with several items does them one after the other.

### A MOVE that overlaps itself

When the sender and the receiver of a `MOVE` share bytes:

- Text to text, with groups and reference modifications, gives the expected result, as if the sender were copied first.
  The engine does that.
- If either side is a number, GnuCOBOL clears the receiver and then reads the sender, which it has just overwritten. A
  `PIC 9(5)` at offset 1 holding 23456, moved to a `PIC 9(8)` over the same bytes, gives 00000000. The front end rejects
  such a `MOVE` when both places are known at compile time. Otherwise the engine stops the run before it, also where
  the sender is copied first and GnuCOBOL's result would be certain.
- An item moved to itself keeps its bytes, as before. That holds for any two references with the same first byte and the
  same picture, so `MOVE T(I) TO T(J)` is fine when I equals J. The same bytes with another picture are an overlap.

Arithmetic reads all its operands before it stores, so overlapping operands and receivers give the expected result.

### INITIALIZE

`INITIALIZE` without a phrase sets text to spaces and numbers to zeros. In a group it goes through every item below it
and every occurrence. It leaves out elementary `FILLER` items, but not the items of a `FILLER` group, and it leaves out
every redefinition below the item, with all its items. An item named in the statement is done even if it is a
redefinition. A reference modification is filled with spaces.

In a table, `INITIALIZE` sets the first occurrence and copies it over the others, with the bytes of its `FILLER` items.
A table in which nothing is set keeps its bytes.

### What is rejected

The front end rejects, with the construct and its line:

| Construct | Why |
|-----------|-----|
| `OCCURS` at level 01 or 77 | GnuCOBOL gives a start value to the first element only, and one byte more |
| `OCCURS 0` | A table without elements. Any use would be outside it, and GnuCOBOL's start value already writes one byte behind the record |
| A `REDEFINES` of an item with `OCCURS` | GnuCOBOL warns that the original should not have one |
| A `REDEFINES` behind another clause | GnuCOBOL warns. The standard wants it directly behind the name |
| `FILLER` at level 01 or 77 | Nothing can use it, and the end of a run could not show its bytes by name |
| A condition name for a `FILLER` item | GnuCOBOL allows it. A reader would not expect a name for what has none |
| Two items with the same name and the same groups around them, `FILLER` not counted | GnuCOBOL allows it while the name is not used. One name, one item keeps every reference clear |
| A `VALUE` on an item inside a group with `VALUE` | The group's value wins, which a reader would not expect |
| A numeric literal as `VALUE` of a group, or one longer than the group | GnuCOBOL warns, and the second is cut |
| A subscript, start or length of another form, or an item with decimal places as start or length | Outside the subset. GnuCOBOL takes any arithmetic and cuts the decimal places |
| A space in front of the parenthesis of subscripts or a reference modification, as in `T (2)` | GnuCOBOL takes it. Without the space the lexer can tell a subscript from a parenthesis of an expression |
| A numeric literal compared with a reference modification whose length is an item | GnuCOBOL compares it otherwise than with a part of a fixed length: `X(I:L) = -12` is false where `X(I:2) = -12` is true |
| `=` or `NOT =` of a reference modification whose start is a literal and whose length is an item, with a text longer than the rest of the item | GnuCOBOL's compiler takes the part to end with its item and settles the comparison: `B(10:D) = "AB"` is false for a `PIC X(10)` even when the part holds `AB` |
| A `MOVE` with a number on one side, whose sender and receiver overlap at fixed places | See above |
| `OCCURS DEPENDING ON`, `INDEXED BY`, `KEY`, `SEARCH`, `SET` of an index, `MOVE CORRESPONDING`, `INITIALIZE` with any phrase, levels 66 and 78, every `USAGE` but `DISPLAY`, `JUSTIFIED`, `SYNCHRONIZED`, `BLANK WHEN ZERO`, `EXTERNAL`, `GLOBAL` | Outside the subset |

Everything that GnuCOBOL refuses is rejected too, for example a literal subscript outside the table, a literal start or
length outside the item, a level that has no item to belong to, or a larger redefinition inside a group.

## Consequences

- The intermediate representation keeps the tree of items with their offsets, and a reference carries its subscripts and
  its reference modification. The engine resolves a reference with every use.
- What the engine stores at the end of a run is the records, one after the other. The comparison of stored bytes shows
  GnuCOBOL's records in the same way.
- The rule coverage copies records, not items, when it tries what a run would do without a rule.
- The front end can no longer follow a number from item to item by name alone. The check for numbers that GnuCOBOL
  cannot read (`UnreadableNumbers`) looks at whole records: a record that a group move, a redefinition, a reference
  modification or a subscript can write into may hold anything.

## Alternatives considered

- **One byte array for all records, as before.** Rejected: one byte past a record would be our next record, where
  GnuCOBOL can have a gap. The result would look matched and be luck.
- **Stopping at every reference outside its item.** Rejected: inside the record the result is certain, and programs rely
  on it, for example with a table that is read one element past its end.
- **Clamping subscripts and lengths to the item.** Rejected: GnuCOBOL does not clamp, so the output would differ.
- **Matching numeric moves that overlap.** Rejected: the result depends on the order in which GnuCOBOL clears and
  copies, which is not a rule of the language and changes with the pictures.

# Semantics notes

What the pinned GnuCOBOL does, observed by running probe programs, not taken from a manual or
from memory. Each note names the corpus program that keeps it checked, where there is one.

The reference is GnuCOBOL 3.1.2 with the flags in
[ADR-0002](adr/0002-oracle-native-package-and-wsl.md).

Every rule has an id. `cobol-parity coverage` counts by id how many generated programs exercise a rule.
A program does that if it would end with another output, exit code or stored bytes without the rule. One that
would not end at all without it counts too. The count looks only at the first three times each statement runs,
so it can miss a rule, but never counts one too many. Rules about names, about the columns of a line and
about spelling have nothing to take their place, so they count when a program uses them.

Two kinds of notes have no id, because no accepted program can show them:

- **rejected** notes are about programs the front end refuses.
- **background** notes are about GnuCOBOL itself, not about what a program does.

## Output

- **`output-line`** `DISPLAY` writes its operands with nothing between them and ends the line with a
  single line feed (`0x0A`). Trailing spaces in a literal are written. (`hello`, `several-operands`)
- **`output-no-advancing`** `NO ADVANCING` leaves out the line feed and nothing else.
  (`no-advancing-mixed`)
- **`output-open-line`** A line left open when the run ends stays open: no line feed is added at
  exit. (`no-advancing-at-end`)

## Numeric literals, items and moves

The tables list what was observed and the corpus program that shows it. The last column says where
a rule needs a second look:

- **surprising**: not what someone who knows COBOL would expect.
- **open**: standard COBOL forbids the case, or leaves the result to the compiler. The output is
  GnuCOBOL's own choice, and another compiler may differ. This is our reading of the standard, not
  something a probe can show.

### What is stored

An item holds one byte per character or digit. The decimal point takes no byte.

- **`stored-sign`** The sign of a signed item is in its last byte: a negative item has `0x40` added
  to its last digit, so the digits 0 to 9 become `p` to `y`. A positive item holds plain digits.
  (`display-sign-byte`)

Two rules change bytes that only the group around an item shows. `StoredBytesTest` in `oracle` also
compares the bytes with GnuCOBOL at the end of every corpus program:

- **`stored-sign-repair`** A signed item whose last byte can be no digit gets a `0` there as soon as
  its sign is read, by `DISPLAY` or as the sender of a `MOVE` to a different picture. Displaying an
  item can change it. (surprising, open) (`stored-sign-repair`)
- **`stored-negative-zero`** `MOVE -0` stores plain zeros when the literal has as many decimal
  places as the receiver, and a negative zero (`p` in the last byte) when it has not. Both are shown
  as `+0`. (surprising) (`stored-negative-zero`)

### Items and VALUE

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `value-none` | An item without `VALUE` starts as spaces if it is alphanumeric, and as zero if it is numeric. | `items-without-value` | open |
| `value-text` | Text in an alphanumeric item starts at the left, is filled up with spaces and is cut on the right. | `value-alphanumeric` | |
| `value-number` | A number in a numeric item is lined up at the decimal point. Digits that do not fit are lost at either end, high-order ones included. `cobc` only warns. | `value-numeric` | open |
| `value-sign` | The sign survives when digits are lost. When all that is left is zeros, the item shows a plus. | `value-signed` | |
| `value-figurative` | `SPACE` fills an alphanumeric item with spaces, `ZERO` with the character `0`. | `value-figurative` | |
| `value-number-in-text` | A whole number as the `VALUE` of an alphanumeric item: its digits start at the left, and the sign is dropped. | `value-number-in-alphanumeric-item` | open |
| `value-text-in-number` | Text as the `VALUE` of a numeric item is stored as it stands, from the left, with spaces after it. `PIC 9(5) VALUE "42"` holds `42` and three spaces, not `00042`. | `value-text-in-numeric-item` | surprising, open |
| `picture-count` | A repetition count can have leading zeros, and can follow several symbols: `XX(3)` is four characters. | `picture-forms` | |

**rejected** One form of `VALUE` has no result to match. When a text is longer than its item and
consists of one repeated character, `cobc` writes the whole text and so runs over the end of the
item. For `PIC X(2)` with a `VALUE` of twelve spaces the C code has `memset (b_8, 32, 12)`. The
result depends on what the C compiler has put behind the item, and that changes with the statements
in the program. `corpus/m1/rejected/value-overrun.cbl` moves something to the item and ends with
exit code 32, because a space has landed in `RETURN-CODE`. With only a `DISPLAY` of the item it ends
with 0. The front end rejects the form. Other texts that are too long are cut, and `MOVE` does not
have the problem. (surprising)

### DISPLAY

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `display-text` | An alphanumeric item is shown at its full length, with its trailing spaces. | `display-alphanumeric-item` | |
| `display-unsigned` | An unsigned item is shown with every digit of its picture, leading zeros included. | `display-unsigned-item` | |
| `display-signed` | A signed item always has its sign in front, `+` included. Zero has a plus. | `display-signed-item` | open |
| `display-point` | The implied decimal point is shown when digits follow it. `PIC V99` shows nothing in front of it, and `PIC 9V` shows no point. | `display-decimal-item` | open |
| `display-number-literal` | A numeric literal is shown as written: leading and trailing zeros, decimal point and sign all stay. `+5` is shown with its plus. | `display-numeric-literal-forms` | |
| `display-negative-zero` | A negative zero is shown with a plus: `-0` gives `+0`, `-0.00` gives `+0.00`. | `display-negative-zero-literal` | surprising |
| `display-bad-byte` | A byte that is not a digit is shown as it is, but a capital `B` is shown as a space. | `display-bad-digits` | surprising, open |
| `display-bad-fraction` | After the decimal point only digits and `+`, `-`, `,`, `/`, `B` are treated that way. Every other byte, a space included, is shown as `0`. | `display-bad-fraction` | surprising, open |
| `display-bad-sign` | When the last byte of a signed item is neither a digit, `p` to `y`, nor a space, it counts as `0`. | `display-bad-sign-byte` | surprising, open |
| `display-bad-zero` | A negative item shows a plus only if every byte is the digit zero. Two spaces and a negative zero show as `-  0`. | `display-bad-zero` | surprising, open |

### MOVE from an item

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `move-text-to-text` | Alphanumeric to alphanumeric starts at the left, fills up with spaces and cuts on the right. | `move-alphanumeric-to-alphanumeric` | |
| `move-high-digits-lost` | Between numeric items the decimal points line up. High-order digits that do not fit are lost without a message. | `move-unsigned-to-numeric` | |
| `move-decimals-cut` | Decimal places that do not fit are cut off, not rounded. | `move-decimal-to-numeric` | |
| `move-sign-along` | Between signed items the sign moves along. It also stays when decimal places are cut off. | `move-signed-to-signed`, `move-signed-decimal-to-signed` | |
| `move-sign-dropped` | An unsigned receiver gets the digits of a negative number without the sign. | `move-signed-to-unsigned` | |
| `move-negative-to-zero` | When only zeros of a negative number fit, the result shows a plus. | `move-negative-cut-to-zero` | |
| `move-number-to-text` | Numeric to alphanumeric moves every digit of the picture, from the left. | `move-unsigned-to-alphanumeric` | |
| `move-signed-to-text` | A signed number moves to an alphanumeric item without its sign: `-123` arrives as `123`. | `move-signed-to-alphanumeric` | surprising |
| `move-digits-in-text` | Digits in an alphanumeric item move to a numeric one as a whole number. | `move-alphanumeric-to-numeric` | |
| `move-spelled-number` | Text is read as a number: leading spaces, one sign in front, one decimal point, and spaces and commas in between are understood. `" -1.5"` moves as -1.5, and `"1 2"` as 12. | `move-text-that-spells-a-number` | surprising, open |
| `move-no-number` | Text with any other character moves as zero, without a sign. | `move-text-that-is-no-number` | open |
| `move-until-full` | Reading stops when the receiver is full. `"12A"` moves to `PIC 9(2)` as 12, and to `PIC 9(4)V99` as zero. Characters that stand between lost high-order digits are not looked at either. | `move-text-read-until-full` | surprising, open |
| `move-equal-pictures` | Between items with equal pictures the bytes are copied without a look at them, whatever they are. | `move-bad-digits-unsigned`, `move-bad-digits-signed` | open |
| `move-bad-digit` | Between different numeric pictures a space or a binary zero becomes `0`, and any other byte that is not a digit moves unchanged. | `move-bad-digits-unsigned`, `move-binary-zeros` | surprising, open |
| `move-bad-sign` | A last byte of a signed sender that can be no digit moves as `0`. | `move-bad-digits-signed` | open |
| `move-sign-bit` | Storing a minus sign sets the bit `0x40` in the last byte, also when it is not a digit: `-` becomes `m`, which is then shown as `0` with a plus. | `move-sign-on-bad-digit` | surprising, open |

### MOVE from a literal or figurative constant

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `literal-number` | A numeric literal moves like a numeric item. | `move-number-literal-to-numeric`, `move-zero-number-literal` | |
| `literal-number-to-text` | A whole number moves to an alphanumeric item digit by digit as written, leading zeros included, without its sign. | `move-number-literal-to-alphanumeric` | |
| `literal-text-to-text` | Text moves to an alphanumeric item like an item does. | `move-text-literal-to-alphanumeric` | |
| `literal-text-to-whole` | Text moved to a numeric item **without** decimal places is not read as a number. Its characters are copied to the right end, with `0` in front: `MOVE "-12"` to `PIC S9(5)` stores `00-12`. | `move-text-literal-to-whole-number` | surprising, open |
| `literal-text-to-decimal` | Text moved to a numeric item **with** decimal places is read as a number, like the content of an item. | `move-text-literal-to-decimal` | open |
| `literal-or-item` | So the same text can give different results: `"ABC"` moved to `PIC 9(5)` stores `00ABC` from a literal and `00000` from an item. | `move-text-literal-and-item` | surprising, open |
| `literal-blank` | A literal of nothing but spaces fills a numeric item with spaces, although `MOVE SPACE` to the same item does not compile. | `move-blank-literal` | surprising, open |
| `move-figurative` | `SPACE` and `ZERO` fill the whole receiver. | `move-figurative` | |

### MOVE in general

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `move-several` | Several receivers are stored from left to right, each from the sender itself. | `move-several-receivers` | |
| `move-to-itself` | The sender can be among the receivers, and keeps its bytes. | `move-to-itself` | |
| `move-chain` | What a narrow item has lost does not come back later. | `move-chain` | |

**rejected** GnuCOBOL does not compile `MOVE SPACE` to a numeric item, nor a number with decimal
places, literal or item, to an alphanumeric item. `1.0` counts as having decimal places, and `PIC
9V` does not. The front end rejects the same pairings.

## Arithmetic

[ADR-0005](adr/0005-exact-decimal-arithmetic.md) says how results are calculated. The tables and marks are
the same as in the section above.

### Results and receivers

| Id | Rule | Program | Note |
|----|------|---------|------|
| `receiver-as-operand` | `ADD A TO B`, `SUBTRACT A FROM B`, `MULTIPLY A BY B` and `DIVIDE A INTO B` change `B`. With several receivers, each one is calculated with its own old value | `add-to`, `subtract-from`, `multiply-by`, `divide-into` | |
| `giving` | With `GIVING`, the receivers only get the result, and the operands keep their values. `ADD A GIVING B` works with one operand | `add-giving`, `subtract-giving`, `multiply-giving`, `divide-giving` | |
| `result-cut` | Decimal places that do not fit into the receiver are cut off, towards zero | `result-cut` | |
| `result-rounded` | `ROUNDED` goes to the nearest value that fits, and an exact half goes away from zero. Each receiver has its own `ROUNDED` | `result-rounded` | |
| `result-too-large` | A result with too many digits loses the high-order ones. Rounding can make a result too large: 99.5 rounded into `PIC 9(2)` stores `00` | `result-too-large` | open |
| `result-negative-zero` | A negative result that loses digits keeps its sign, also when only zeros are left. -99 minus 1 in `PIC S9(2)` stores a negative zero | `result-negative-zero` | surprising, open |
| `result-unsigned` | An unsigned receiver gets a negative result without its sign. This is not a size error | `result-to-unsigned-item` | |
| `operand-read-again` | A single operand is read again for each receiver. `ADD A TO A B` adds the new value of `A` to `B`. Several operands are added up once, before the first receiver changes | `operand-read-again` | surprising |

### ADD and SUBTRACT

| Id | Rule | Program | Note |
|----|------|---------|------|
| `add-zero` | Adding or subtracting a whole zero, literal or item, does nothing at all: a negative zero and bytes that are not digits stay as they are. Adding `0.0` goes through a calculation and stores a clean number | `add-zero` | surprising |
| `subtract-lowest-integer` | `SUBTRACT -2147483648 FROM A` adds -2147483648. GnuCOBOL turns the number around in 32 bits, and this one has no opposite there. With `ROUNDED` or a `SIZE ERROR` phrase the result is right | `subtract-lowest-integer` | surprising |
| `subtract-one-by-one` | `SUBTRACT A B FROM C GIVING D` subtracts one operand after the other. Without `GIVING`, the operands are added up first. The difference shows when `cobc` works out an operation on two literals: with `GIVING` that is the literal after `FROM` minus the operand that comes first | `subtract-one-by-one` | |

### MULTIPLY and DIVIDE

| Id | Rule | Program | Note |
|----|------|---------|------|
| `division-places` | A division keeps 38 decimal places, plus as many as the dividend has more than the divisor. The rest is cut and not rounded. `DIVIDE 2 BY 3` with a `ROUNDED` receiver of 38 decimal places ends in 6, and `DIVIDE 2.0 BY 3` ends in 7 | `divide-precision` | surprising, open |
| `division-by-zero` | A division by zero changes nothing, with or without a phrase. With one it is a size error | `divide-by-zero` | open |
| `remainder` | `REMAINDER` is the dividend minus the divisor times the quotient, with the quotient cut to the decimal places of its receiver. So 7 / 2 leaves 1 for `PIC 9` and 0 for `PIC 9V9`, and the remainder has the sign of the dividend | `remainder-signs`, `remainder-decimals` | |
| `remainder-of-rounded` | When the quotient is `ROUNDED`, the remainder still belongs to the quotient that is cut | `remainder-rounded` | |
| `remainder-of-too-large` | When the quotient is too large for its receiver, the remainder is stored all the same, and belongs to the whole quotient. It is stored last | `remainder-too-large` | |
| `remainder-not-rounded` | `ROUNDED` behind the remainder compiles and does nothing | `remainder-not-rounded` | surprising |

### COMPUTE

| Id | Rule | Program | Note |
|----|------|---------|------|
| `compute-order` | `*` and `/` come before `+` and `-`, and operations of the same rank go from left to right. A sign in front counts for the next operand alone. Several receivers get the same result | `compute` | |
| `compute-spacing` | Operators need no spaces around them, except that a hyphen directly behind a name or number belongs to it. A sign with a digit behind it always is part of the number, so `A +5` does not compile and `A + 5` does | `compute-spacing` | surprising |
| `compute-precision` | Only divisions lose digits on the way. So `(10 / 3) * 3` in `PIC 9(5)` gives 9 and `10 * 3 / 3` gives 10. A dividend of zero gives a zero without decimal places, and that can take places away from a later division | `compute-precision` | surprising, open |
| `compute-constants` | `cobc` works out an operation on two literals itself, and drops zeros at the end of the decimal places. So `(0.7 + 1.3) / 3` can have a last digit that differs from the same calculation with items. A zero keeps its decimal places. A division is left to the program if it does not come out even with the decimal places of the dividend (`1.00 / 0.8` does, `1.0 / 0.8` does not), or if it divides a zero and either literal has decimal places. A result with fewer digits than decimal places, like that of `0.2 * 0.2`, is not used for working out more, although the literal `.04` is. A minus sign in front of a literal that has a space behind it is left as well | `compute-constants`, `compute-constant-zero`, `compute-constant-division`, `compute-constant-short` | surprising |
| `literal-keeps-places` | A literal behind `+` or `-` gets the decimal places of the number in front of it, if that has more, and keeps them for the rest of the run. So after `ADD B 3 GIVING N` the result of `A / 3` can have another last digit, in any later statement. This concerns `COMPUTE`, `GIVING` and lists of operands. Two literals are the same one if their signs, digits and decimal places are | `literal-keeps-places` | surprising |
| `compute-size-error` | A division by zero anywhere in the formula leaves all receivers as they are, and is one size error | `compute-size-error` | |
| `compute-bad-bytes` | `COMPUTE` never takes the shortcut of `ADD` for small whole numbers, and neither does a statement with `GIVING`. With bytes that are not digits, `ADD A TO R` and `COMPUTE R = R + A` can differ | `compute-bad-bytes` | surprising |

### SIZE ERROR

| Id | Rule | Program | Note |
|----|------|---------|------|
| `size-error-keeps-bytes` | With `ON SIZE ERROR` or `NOT ON SIZE ERROR`, a receiver keeps its bytes when the result has too many digits for it. Either phrase is enough. The digits are counted after rounding | `size-error-keeps-bytes` | |
| `size-error-phrases` | `ON SIZE ERROR` runs after a size error and `NOT ON SIZE ERROR` when there was none. They can come in either order, and `ON` can be left out | `size-error` | |
| `size-error-several-receivers` | With several receivers each one is judged on its own, and the others get their results. The phrase runs once, after the last receiver | `size-error-several-receivers` | |
| `size-error-nested` | A phrase or an `END-` word belongs to the last statement that can still take it. Without an `END-` word the statements of a phrase go on to the period | `size-error-nested` | |
| `size-error-stop-run` | `STOP RUN` in a phrase ends the run | `size-error-stop-run` | |
| `size-error-without-shortcut` | A statement with a phrase does not take the shortcut for small whole numbers. So `ADD 0 TO A` cleans up bytes that are not digits, and `SUBTRACT -2147483648` gives the right result | `size-error-without-shortcut` | surprising |

### Operands with bytes that are not digits

Standard COBOL leaves all of these open. GnuCOBOL reads numbers in three ways.

| Id | Rule | Program | Note |
|----|------|---------|------|
| `operand-bad-bytes` | In general a byte counts as its distance from the character `0`: `A` is 17 and a space is -16. Spaces, zeros and other bytes with a lower half of zero are skipped in front. A number below zero wraps around in 64 bits | `operand-bad-bytes` | surprising, open |
| `operand-bad-bytes-long` | When 20 or more digits are left after that, only the lower half of each byte counts: `A` is 1, and a space is 0 | `operand-bad-bytes-long` | surprising, open |
| `operand-bad-bytes-shortcut` | `ADD` and `SUBTRACT` read a whole item of up to 9 digits in a third way, when it is the only operand, the receiver is not `ROUNDED` and the statement has no `GIVING` and no `SIZE ERROR` phrase. In an unsigned item a byte that is not a digit counts as 0. In a signed one it counts as its distance from `0`, also in front, in 32 bits | `operand-bad-bytes-shortcut` | surprising, open |
| `operand-sign-repair` | Reading a signed item repairs a last byte that can be no digit, as `DISPLAY` does | `operand-sign-repair` | open |

### Arithmetic that is rejected

- **rejected** In the second way of reading, a byte whose lower half is more than 9 makes GnuCOBOL give up,
  for example `-`, `.` or `z`. It goes on with the number that an earlier calculation left behind.
  `corpus/m3/rejected/unreadable-number.cbl` displays 777 because it used that number before. The front end
  rejects a calculation with an item of 20 or more digits that can hold such a byte. (surprising)
- **rejected** An operation on two literals is worked out by `cobc`, in 64 bits. An overflow goes unnoticed:
  `corpus/m3/rejected/constants-too-long.cbl` adds 1 to a literal of twenty nines and displays
  `-09223372036854775808`, `corpus/m3/rejected/constants-too-long-subtracted.cbl` ends a difference in 5
  where it should be 7, and `corpus/m3/rejected/constants-too-long-divided.cbl` ends a product in 1 where it
  should be 0. The front end rejects operations on two literals that take more than 18 digits. (surprising)
- **rejected** GnuCOBOL can hold 31 intermediate results at once. `A + (A + (A + ...` with more items than that
  does not compile. The front end counts in the same way. (`compute-nested` needs all 31.)

## Conditions

[ADR-0006](adr/0006-conditions.md) says how conditions are read and compared. The marks are the same as in the
tables above.

### Comparing

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `compare-numbers` | Two numbers are compared by their value, whatever their sizes and decimal places are. A negative zero equals zero. | `compare-numbers` | |
| `compare-operators` | Every operator has a spelling in words. `IS`, `TO` and `THAN` can be left out, and `NOT` in front of an operator turns it around. `A > OR = B` compiles and `A > = B` does not. Behind `NOT`, `cobc` takes `GREATER THAN OR EQUAL TO` but not `GREATER THAN OR =`. `A EQUAL TO(6)` compiles and `A GREATER THAN(6)` does not: where words of an operator belong together, a space has to follow. | `compare-operators` | |
| `compare-number-with-text` | Beside a text, a number is its digits: sign and decimal point do not count. So a `PIC 9(3)` that holds 5 equals `"005"` and not `"5"`. While the two are compared, the sign is out of the last byte of the number in storage, and a bad sign has become `0`, so a text that holds that byte, as a part of the number or a group around it does, holds the digit then: a group that holds only a `PIC S9` with -5 equals it. | `compare-number-with-text`, `compare-with-own-sign` | surprising |
| `compare-texts` | Two texts are compared character by character, by their codes. The shorter one counts as filled up with spaces. | `compare-texts` | |
| `compare-text-with-number` | A numeric literal beside an alphanumeric item counts as a text: its digits without the decimal point, behind its sign. If it has as many digits as the item has characters, the sign pushes the last digit out, so `"-12"` in a `PIC X(3)` equals -125. An item of one character and -5 behind it are compared without the sign, and with -5 in front only the sign is left. | `compare-text-with-number` | surprising, open |
| `compare-figurative` | `ZERO` is the number 0 beside a number, and a text of zeros in the length of the item beside an alphanumeric one. `SPACE` is a text of spaces, also beside a number. | `compare-figurative` | |
| `compare-literal-too-long` | `cobc` settles a comparison with a literal that has more digits in front of the decimal point than the item. It does not look at the sign, so nothing is greater than -1000 for a `PIC S9(3)`. A text of digits counts as such a literal too. A literal with more decimal places than the item is never equal to it. Parentheses around the item leave the comparison to the program, and so do parentheses around a text of digits. In `EVALUATE` they do not count. | `compare-literal-too-long`, `compare-literal-in-parentheses` | surprising |
| `compare-expression` | If one side is an expression, both sides are calculated, and an item on the other side is read as in `COMPUTE`. | `compare-expression` | |
| `compare-division-by-zero` | A division by zero in a condition is no error. The result counts as larger than any number, or smaller if the dividend is negative. It keeps the digits of the dividend, so `A / 0 = A / 0` is true, and so are `0 / 0 = 0` and `1.5 / 0 = 15 / 0`. What is calculated from it has the digits of the left side. | `compare-division-by-zero` | surprising, open |
| `compare-literal-places` | A literal behind `+` or `-` in a condition gets decimal places, and keeps them for the rest of the run, as in `COMPUTE`. | `compare-literal-places` | surprising |

### Comparing bytes that are not digits

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `compare-equal-pictures` | Two unsigned items with the same digits and decimal places are compared byte by byte. | `compare-equal-pictures` | open |
| `compare-bad-bytes` | Otherwise a byte counts as its distance from the character `0`. For a whole item of up to 18 digits this is so for every byte, if a whole item of that size or a whole literal of up to 64 bits is on the other side. Everything else is read as in arithmetic, where spaces in front do not count and a number below zero wraps around. So three spaces are less than a `PIC 9` with 0 in it, and greater than a `PIC 9V9` with 0. | `compare-bad-bytes` | surprising, open |
| `compare-bad-sign` | Reading a signed item repairs a last byte that can be no digit. A whole item in front of another one, or of a whole literal of up to 64 bits, keeps that byte, but the byte counts as 0 all the same. A space stays in any case. It counts as 0 on the left and as -16 on the right, so `A = A` can be false. A comparison that the compiler has settled reads nothing, so it repairs nothing. | `compare-bad-sign`, `compare-literal-not-read`, `compare-literal-64-bits` | surprising, open |

### Class and sign conditions

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `class-numeric` | `NUMERIC` is true when every character is a digit. The last digit of a signed item can carry its sign. Spaces are not numeric. | `class-numeric` | |
| `class-alphabetic` | `ALPHABETIC` is true for letters and spaces, and can be asked of a numeric item too. `ALPHABETIC-LOWER` and `ALPHABETIC-UPPER` take letters of one case, and spaces. | `class-alphabetic` | |
| `sign-condition` | `POSITIVE`, `NEGATIVE` and `ZERO` compare with zero. An alphanumeric item is compared with a text of zeros, so `"0"` in a `PIC X(3)` is negative. | `sign-condition` | surprising |

### Conditions of several parts

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `condition-order` | `NOT` is carried out first, then `AND`, then `OR`. Parentheses change that. | `condition-order` | |
| `condition-short-circuit` | `AND` stops at the first part that is false, and `OR` at the first one that is true. This can be seen, because a comparison that is not reached does not repair the sign of its item. | `condition-short-circuit` | |
| `condition-abbreviated` | Behind `AND` and `OR` the left side can be left out, and the operator too. The last comparison has them: `A = 1 OR B = 2 OR 3` asks whether `B = 3`. Class and sign conditions do not count as a comparison here. | `condition-abbreviated` | |
| `condition-abbreviated-not` | `NOT` beside an operator belongs to it and is carried on: `A NOT = 5 OR 6` is true for every `A`. Any other `NOT` is for one part only: `NOT A = 5 OR 6` means `(NOT A = 5) OR A = 6`. | `condition-abbreviated-not` | surprising |
| `condition-abbreviated-parentheses` | With parentheses the last comparison is not always the one in front. `A = (B OR C = D)` means `C = B OR C = D`, `A = (B = C)` means `B = C`, and the `C` in `A = B OR (C AND D > E)` means `D > C`. | `condition-abbreviated-parentheses` | surprising |

`cobc` does not compile `A IS ZERO AND B = 7`, although it compiles `B = 7 AND A IS ZERO`. It also refuses a `NOT` in
front of a comparison with a `NOT` of its own, as in `NOT A NOT = 1`. The front end does the same.

### Condition names

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `condition-name` | A condition name asks whether its item has one of the values, or one between two of them. Each value is compared as if it stood in a condition of its own, behind the item. A range whose ends are the wrong way round has no values. | `condition-name`, `condition-name-bad-values` | |
| `set-true` | `SET ... TO TRUE` moves the first value, or the lower end of the first range, with the rules of `MOVE`. So the condition can still be false: `VALUE -5` puts 005 into an unsigned item. Several names are set from left to right. | `set-true` | surprising |
| `set-false` | `SET ... TO FALSE` moves the value behind `FALSE`. Nothing checks that it makes the condition false. | `set-false` | |

A condition name does not change the subject for what is left out behind it: `A = 1 OR N OR 2` asks for `A = 2`. `cobc`
does not compile `A = N`, but compiles `A = (N)` and takes it for `N`.

### IF

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `if-else` | `IF` runs the statements behind the condition when it is true, and those behind `ELSE` when it is not. `THEN`, `ELSE` and `END-IF` can be left out. | `if-else` | |
| `if-nearest-else` | `ELSE` belongs to the last `IF` that has none yet. | `if-nearest-else` | |
| `if-period` | A period ends every `IF` that is still open. | `if-period` | |
| `if-in-size-error` | A `SIZE ERROR` phrase in a branch ends at `ELSE` or `END-IF`. An `IF` in a phrase ends where the other phrase starts. | `if-in-size-error` | |
| `if-stop-run` | `STOP RUN` in a branch ends the run. | `if-stop-run` | |
| `continue` | `CONTINUE` does nothing. It still counts as a statement: with `ON SIZE ERROR CONTINUE` a receiver keeps its bytes when the result is too large. | `continue` | |

### EVALUATE

`cobc` makes a chain of ifs from an `EVALUATE`. So the rules for conditions apply, and this is what it compares:

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `evaluate-first-match` | The first `WHEN` that matches wins. If none does, `WHEN OTHER` runs. | `evaluate-first-match` | |
| `evaluate-stacked-when` | `WHEN`s without statements between them share the statements behind the last one. | `evaluate-stacked-when` | |
| `evaluate-object` | The subject stands in front of the object and is compared with it as in an `IF`, so a `PIC 9(3)` with 5 matches `"005"` and not `"5"`. | `evaluate-object` | |
| `evaluate-range` | `1 THRU 5` asks for `1 <= A AND A <= 5`. | `evaluate-range` | |
| `evaluate-not` | `NOT` in front of a range is for the whole range. | `evaluate-not` | |
| `evaluate-also` | With several subjects every object has to match its subject. `ANY` matches everything. | `evaluate-also` | |
| `evaluate-true` | With `TRUE` as the subject a condition matches when it is true, and with `FALSE` when it is false. | `evaluate-true` | |
| `evaluate-condition` | With a condition as the subject, `TRUE` and `FALSE` are the objects. | `evaluate-condition` | |
| `evaluate-reads-again` | Each `WHEN` reads the subjects again. This can be seen, because the lower end of a range stands in front of the subject, and the subject gets its sign repaired. | `evaluate-reads-again` | surprising |
| `evaluate-nested` | A `WHEN` belongs to the last `EVALUATE` that can still have one. That ends with `END-EVALUATE` and with `WHEN OTHER`. An `IF` in a branch ends at the next `WHEN`. | `evaluate-nested` | |
| `evaluate-exit` | Behind a `WHEN` that ends with `EXIT` alone, the next `WHEN` is tested. `WHEN OTHER` runs too, although one has matched. | `evaluate-exit` | surprising |
| `evaluate-go-to-depending` | The same happens behind a `WHEN` that ends with `GO TO ... DEPENDING ON` if there is no paragraph with that number. | `evaluate-go-to-depending` | surprising |

`cobc` writes a jump to the end of the `EVALUATE` behind the statements of a `WHEN`, but not if the last one is an
`EXIT` alone or a `GO TO`. This makes the last two rules of the table. A `CONTINUE` behind such a statement helps, and
so does an `IF` around it.

`cobc` compiles 31 nested `EVALUATE`s and 31 subjects, and no more.

### Conditions that are rejected

- **rejected** The number in an item of 20 or more digits cannot be compared if the item can hold a byte that GnuCOBOL
  cannot read. `corpus/m4/rejected/unreadable-number-compared.cbl` has the same `IF` twice, and displays `NOT EQUAL`
  and then `EQUAL`, because the number of an earlier calculation is compared. The item can be compared with a text or
  with an item of the same unsigned picture, and tested for `NUMERIC`. (`compare-long-item`) (surprising)
- **rejected** In front of `-9223372036854775808`, the smallest number of 64 bits, an item gets the right answer.
  But GnuCOBOL writes `-9223372036854775808LL` into its C code, and the C compiler warns that this is too large. It
  does not happen if the number is in front, has decimal places or is compared with an expression, and neither
  with an item so short that `cobc` settles the comparison. (`compare-smallest-long`) (surprising)
- **rejected** `IF (A) IS NUMERIC` compiles, and the program crashes when it gets there.
- **rejected** Beside an expression, GnuCOBOL makes a number of a text: `A + 1 = X` is true for 187 and `"AB"`.
- **rejected** `cobc` takes `A = B AND > NOT C` for `A = B AND NOT A = C`. The `>` is lost.
- **rejected** `cobc` ignores the second half of `WHEN A = 4 THRU A = 5`.
- **rejected** GnuCOBOL can hold 30 intermediate results for each side of a comparison, one fewer than in `COMPUTE`.

## Paragraphs, sections and jumps

[ADR-0007](adr/0007-control-flow.md) says how a program runs. The marks are the same as in the tables above.

### Headers and names

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `procedure-fall-through` | A run goes on from the end of a paragraph or section with whatever comes next, and ends behind the last one. Empty paragraphs and sections, and a program that consists of them, are fine. | `fall-through` | |
| `procedure-name-longest` | A name can have 63 characters. | `procedure-names` | |
| `procedure-name-digits` | A name can start with a digit, and does not need a letter. Then `7` and `07` are not the same. | `procedure-names`, `procedure-names-of-digits` | |
| `procedure-name-case` | Case does not matter. | `procedure-names` | |
| `procedure-name-in-section` | A name means the paragraph of the own section, if there is one. The paragraphs in front of the first section count as a section without a name. Otherwise the name must be there once in the whole program. | `procedure-names-in-sections` | |
| `procedure-name-qualified` | `OF` and `IN` name the section. A name that is there twice is an error only when a statement uses it and can mean both. | `procedure-names-in-sections`, `procedure-names-of-digits` | |
| `procedure-areas` | Headers can start in area B, and statements in area A. | `procedure-areas` | |

`cobc` refuses the name of a section for anything else, and also the name of a data item or condition for a paragraph.
A header must start a sentence. Nothing but a section can qualify a name: `P OF P` and `S OF S` are not defined. A name
of digits only can be qualified by a section with such a name and by no other, so `7 OF 42` and `P OF S` compile, and
`7 OF S` and `P OF 42` do not.

`CONSOLE` and ten other names of devices, such as `SYSOUT`, can name a data item and no paragraph. On the other hand,
37 words that no data item can have, such as `BOX` and `TITLE`, work for a paragraph. The front end refuses both.

The two directives among the names differ too. `INCLUDE.` is a paragraph, and `PERFORM INCLUDE` runs it, although
`INCLUDE` cannot name a data item: with a word behind it, it copies a file. `PROCESS` names nothing, because `cobc` skips
it and the rest of its line, with a warning. A header `PROCESS.` disappears, so the paragraph in front of it goes on, and
`PERFORM PROCESS` does not compile. The front end refuses both: `paragraph-name-include` and `paragraph-name-process` in
`corpus/m5/rejected`.

### PERFORM of a range

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `perform` | `PERFORM` goes back when the run gets to the end of the last paragraph of its range. Without a `PERFORM` the run goes on from there. | `perform` | |
| `perform-section` | A range can be a section with all its paragraphs. | `perform-section` | |
| `perform-thru` | A range can be everything from one paragraph or section to the end of another one. | `perform-thru`, `perform-inside-perform` | |
| `perform-thru-backwards` | The end of the range can stand in front of its start. The run then goes on until it gets there, or ends with the program. | `perform-thru-backwards` | |
| `perform-newest-only` | Only the `PERFORM` that started last can end. The end of a range that belongs to an earlier one is passed. | `perform-overlapping` | |
| `perform-left-open` | A `GO TO` out of a range leaves the `PERFORM` open. If the run gets to the end of the range later, even as the ordinary next paragraph, it goes back. | `perform-go-to-out`, `perform-jumps-out-of-loop` | surprising |
| `perform-recursive` | A paragraph can perform itself, or one that is being performed. Each `PERFORM` has its own way back. | `perform-recursive` | |
| `perform-exit-section` | `EXIT SECTION` jumps past the end of the last paragraph in the section. A `PERFORM` that ends with this paragraph therefore does not go back, and the next section runs. `PERFORM` of the section does. | `perform-exit-section` | surprising |
| `perform-open-at-end` | A program can end while a `PERFORM` is open. | `perform-open-at-end` | |

- **background** There is no check for more than 254 open `PERFORM`s. The next one writes past the end of a table, so
  what happens then depends on memory. The engine stops such a run. `perform-254-open` opens as many as there can be,
  and `corpus/m5/stopped/perform-255-open.cbl` one more.

### Loops

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `times-once` | The count of `TIMES` is read once. | `perform-times` | |
| `times-none` | A count of zero or less runs nothing. | `perform-times` | |
| `times-bad-bytes` | Each byte of the count is read as its distance from the character `0`, so `B` is 18 and `!` is -15. The last byte of a signed item becomes zero if it is neither a digit, a digit with a sign, nor a space. | `perform-times-bad-bytes` | surprising |
| `times-64-bits` | The count is kept in 64 bits. An item with 20 digits can hold a larger one, and then the number wraps around: 18446744073709551618 is 2. | `perform-times-long` | surprising |
| `times-shared` | The passes that are left belong to the statement, not to one run of it. If the statement runs again before its loop is done, both use the same counter. | `perform-times-recursive` | surprising |
| `loop-test-before` | `UNTIL` tests before each pass. So there may be none. | `perform-until`, `perform-varying` | |
| `loop-test-after` | With `TEST AFTER`, `UNTIL` tests behind each pass. | `perform-until-test-after` | |
| `varying-step` | `VARYING` starts with a `MOVE` and steps with an `ADD` that has no `SIZE ERROR` phrase. So a step drops digits that do not fit, and everything else that the tables above say about `MOVE` and `ADD` holds as well, also for bad bytes. `cobc` generates the same C code for them. | `perform-varying-overflow`, `perform-varying-from` | |
| `varying-step-again` | The start is read once, and the step again at each `ADD`. | `perform-varying-changed` | |
| `varying-test-after` | With `TEST AFTER`, the item does not step behind the last pass. | `perform-varying-test-after`, `perform-after-test-after` | |
| `after-order` | The item of the last `AFTER` moves fastest. | `perform-varying-after`, `perform-varying-after-three`, `perform-after-same-item` | |
| `after-restart` | When an inner loop is done, the item around it steps, then the inner item starts again, and only then the outer condition is tested. So at the end the inner items have their first values. With `TEST AFTER` they keep their last ones. | `perform-varying-after`, `perform-varying-after-three` | surprising |
| `perform-inline` | An inline `PERFORM` runs its own statements, and without a loop it runs them once. | `perform-inline`, `perform-inline-nested` | |
| `exit-perform` | `EXIT PERFORM` leaves an inline `PERFORM`. | `exit-perform` | |
| `exit-perform-after` | It leaves all levels of `AFTER` at once. | `exit-perform` | |
| `exit-perform-innermost` | It leaves only the innermost inline `PERFORM`. | `exit-perform` | |
| `exit-perform-cycle` | `EXIT PERFORM CYCLE` goes to the end of the pass, and the loop goes on. | `exit-perform-cycle` | |
| `exit-perform-on-two-lines` | `EXIT` directly in front of a `PERFORM` is read as `EXIT PERFORM`, also when the `PERFORM` stands on the next line. A period or a `CONTINUE` between them helps. | `exit-perform-on-two-lines` | surprising |

The condition of `UNTIL` ends in front of a `NOT SIZE ERROR` phrase (`perform-until-size-error`). The start and the step
of `VARYING` can have decimal places (`perform-varying-decimals`), and a count cannot. `cobc` also refuses a negative
literal as a count, `BY` with a literal that is zero, and a period in front of `END-PERFORM`. It takes `VARYING` without
`BY` for `BY 1`, and allows more than three `AFTER`, `UNTIL EXIT`, `FOREVER`, and an inline `PERFORM` without
statements. The front end rejects all of this.

### GO TO

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `go-to` | Nothing behind `GO TO` in the same sentence runs. `TO` can be left out. | `go-to` | |
| `go-to-depending` | `DEPENDING ON` takes the paragraph with that number, starting from 1. | `go-to-depending` | |
| `go-to-depending-none` | Without such a paragraph the run goes on behind the statement. | `go-to-depending` | |
| `go-to-depending-decimals` | Decimal places are cut off. | `go-to-depending-decimals` | |
| `go-to-depending-32-bits` | The number is read in 32 bits, so 4294967298 counts as 2. | `go-to-depending-long` | surprising |
| `go-to-depending-bad-bytes` | In an unsigned item with one to nine digits in front of its decimal point, a byte that is no digit counts as zero. In any other item it counts as its distance from the character `0`, and the last byte of a signed item becomes zero if it is neither a digit nor a space. | `go-to-depending-bad-bytes` | surprising, open |

`GO TO A B` without `DEPENDING ON` does not compile, and neither does a literal as the number. `GO TO.` compiles,
because an `ALTER` could give it a paragraph. The front end rejects it.

### EXIT

| Id | Rule | Corpus program | Note |
|----|------|----------------|------|
| `exit` | `EXIT` alone does nothing. Other statements can stand in front of it and behind it. At the end of a `WHEN` it keeps the run in the `EVALUATE`. | `exit`, `exit-before-perform` | |
| `exit-paragraph` | `EXIT PARAGRAPH` goes to the end of the paragraph. | `exit-paragraph`, `perform-exit-paragraph` | |
| `exit-paragraph-in-front` | In front of the first paragraph of the program or of a section, it goes on with that one. | `exit-paragraph` | |
| `exit-section` | `EXIT SECTION` goes to the end of the section. | `exit-section` | |
| `exit-section-in-front` | In front of the first section, that is the start of this section. | `exit-section` | |

`EXIT PROGRAM` does nothing in a program that no other one calls. The front end rejects it.

## Records and tables

[ADR-0008](adr/0008-records-and-tables.md) says how records are kept and what is rejected. The paragraphs without an
id say what can be written, or follow from a rule with one, and the rule coverage does not count them.

### Groups

- **`group-compare`** A group item is text as long as its items. `DISPLAY` shows its bytes, and a comparison compares
  them as text: a number on the other side counts as its digits, without a sign, so a group holding `000` is not `= 0`,
  which stands for `0` and spaces. A sign condition compares with zeros as text, so a group holding `04u` is `POSITIVE`.
  (`group-compare`, `group-conditions`)

- **`group-move`** A `MOVE` to a group stores the sender's bytes as they are and fills up with spaces. Nothing is
  converted: -7 from an `S9(5)` gives `0000w`, and a literal goes in as its digits. A `MOVE` from a group treats it as
  an alphanumeric item, also when the receiver is numeric. (`group-move`)

- **`move-literal-to-long-group`** The sign of a numeric literal depends on the length of the group. GnuCOBOL's compiler
  stores the digits itself, without the sign, unless the group is at least 16 bytes longer than the digits, leading
  zeros counted. Then the literal is moved when the program runs, as written: `MOVE -4` gives `4` and spaces in a group
  of 16 bytes, and `-4` in one of 17. `+4` gives `+4` there, and `4` stays `4`. An element of a table counts by its own
  length, a part of a group never gets the sign, and `SET ... TO TRUE` with a condition name on a group moves its
  literal the same way. (`move-literal-to-long-group`)

- **`group-start-values`** A `VALUE` for a group is stored like a `MOVE` of the text, and `SPACE` and `ZERO` fill the
  group. A `VALUE` inside a table goes into every element: `05 U OCCURS 2 VALUE "AB"` with two items of one character
  gives `ABAB`. (`group-start-values`)

FILLER and items without a name take bytes and start like any other item. (`levels-and-filler`)

A signed item inside a group shows the repair of its last byte through the group: see `stored-sign-repair` under
[What is stored](#what-is-stored).

### Redefinitions

- **`redefines`** A redefinition shares the bytes of its item. Its `VALUE` is ignored without a warning. (`redefines`)

- **`redefines-larger`** A redefinition at level 01 can be larger than its item. The bytes behind the item are binary
  zeros, and every rule for bytes that are not digits holds for them. `DISPLAY` of a numeric item leaves them out in
  front of the decimal point, and shows `0` behind it. `S9(4)` holding `12` and two zeros shows `+120`, because the sign
  repair puts a `0` into the last byte. They come before a space, so the item is less than `12` followed by spaces, and
  it is neither `NUMERIC` nor `ALPHABETIC`. A `MOVE` to text or to an item with the same picture copies them, and
  between other numeric pictures each becomes `0`, like a space (`move-binary-zeros`). `ADD` of a `9(4)` holding `12`
  and two zeros adds 1200. (`redefines-larger`)

- **`binary-zeros-in-calculations`** Arithmetic reads a number whose first byte is a binary zero as minus ten to the
  power of its length, at its own scale, whatever the other bytes are: `S9(4)` is -10000 and `S9V9(4)` is -10.0000. It
  does not read the sign then, so nothing is repaired. GnuCOBOL takes such a number for the lowest value it can hold,
  and a first byte of `0xFF` for the highest, which no program can store here because the front end rejects bytes
  outside ASCII. This holds for `COMPUTE`, `MULTIPLY`, `DIVIDE`, `ADD` and `SUBTRACT` with `ROUNDED`, `GIVING` or
  several operands, the receiver of every calculation, a calculated side of a condition, and a comparison that reads its
  items as arithmetic does, because of decimal places or 19 or more digits. The shortcut of `ADD` and `SUBTRACT` reads
  its operand byte by byte instead, each byte as its distance from `0`, and repairs the sign. A comparison of whole
  items reads byte by byte too, as `compare-bad-bytes` says. (`binary-zeros-in-calculations`)

- **`move-overlap-text`** A `MOVE` between items that share bytes, with text or groups on both sides, gives what a copy
  of the sender would give. An item moved to itself keeps its bytes, also a numeric one. (`move-overlap-text`)

### Tables and subscripts

- **`subscripts`** An item in a table takes one subscript for each table around it, the outermost first. A subscript is
  not checked against the `OCCURS` count: GnuCOBOL adds the element's length for each step past the first. In a table of
  three groups that each hold two `C` and one `D`, `C(1 3)` is the `D` of the first group, and `D(0)` lies one group in
  front of `D(1)`, in the item in front of the table. While every byte stays in the record, the engine does the same. A
  record is as large as its largest redefinition. (`subscripts`)

- **`subscript-bytes`** A subscript is a whole literal, an item, an item with `+` or `-` and a whole literal behind it,
  or an element of a table. A subscript read from an item counts each byte as its distance from `0`, as `GO TO ...
  DEPENDING ON` does, so `1;` is 21. Behind `+ 0`, and as the length of a reference modification, an unsigned item of up
  to nine digits counts such a byte as 0 instead, so `1;` is 10 and ` 3` is 3. Of a number that does not fit in 32 bits
  only the lower 32 bits count, so 4294967298 is 2. (`subscript-bytes`)

- **`element-subscript`** An element of a table on its own, as a subscript or a start, is read in a third way: as if it
  had a sign, also when it has none. Its last byte counts as a digit, as a digit with a minus sign from `p` to `y`, or
  as a space, which is -16. Any other last byte becomes `0`, in the element too. The bytes in front of it count as their
  distance from `0`, and of the number only the lower 32 bits count. So an element `PIC 99` holding `1)` is 10 and holds
  `10` afterwards, `1q` is -11, and `)1` is -69. Behind `+` or `-`, as a length, as the count of `TIMES` and in `GO TO
  ... DEPENDING ON`, an element is read as any other item is. (`element-subscript`)

- **`receivers-in-order`** A statement with several receivers finds each one after the one in front of it has been
  stored, so `MOVE 5 TO I T(I)` stores into `T(5)`. With one operand and without `GIVING`, an arithmetic statement reads
  the operand again for each receiver. (`receivers-in-order`)

- **`move-element-to-several`** A `MOVE` with several receivers copies a sender that has subscripts or a reference
  modification before the first receiver, and each receiver gets the copy. So `MOVE T(2) TO TG(2:3) B` gives `B` what
  `T(2)` held before `TG(2:3)` was stored. Reading the sign repairs the copy and leaves the element as it is, and the
  copy goes into a number of the same picture as into one of another picture: a binary zero arrives as `0`, where a
  `MOVE` from the element to one receiver of its picture copies the byte. A sender without subscripts or reference
  modification is read again for each receiver. (`move-element-to-several`)

A condition name of an item in a table takes the subscripts of its item, behind its own name or behind its
qualifiers: `ONE(2)`, `ONE OF U(I)`, and `SET ONE(I) TO TRUE`. (`condition-names-in-tables`)

Of several subscripts, the last one is read first, and the start and the length of a reference modification come
after them. That shows where reading a signed item repairs a byte that another subscript reads: with `S PIC S9` and
`U PIC 9` sharing a byte that holds `A`, `CELL(U S)` reads `S` first, which makes the byte `0`, so `U` is 0 too, and
`CELL(S U)` reads `U` as 17. (`subscript-order`)

The count of `PERFORM ... TIMES` can be qualified and can have subscripts. `TIMES` stands behind the whole name, so
`PERFORM N OF G TIMES` does not name a paragraph `N` of a section `G`. (`perform-count-in-a-group`)

- **background** GnuCOBOL checks neither subscripts nor reference modifications while the program runs. An element or
  a part with a byte outside its record reads or writes memory that GnuCOBOL does not own, and so does a negative
  length: one probe read about 2 KB past the item and ended with a segmentation fault. The engine stops such a run with
  exit code 2 and names the item and the line. It does the same when the place lies further from its record than
  GnuCOBOL can count in 32 bits. (`corpus/m6/stopped/subscript-past-record.cbl`, `subscript-before-record`,
  `part-past-record`, `negative-length`, `subscript-past-32-bits`)
- **rejected** GnuCOBOL refuses a literal subscript outside 1 to the `OCCURS` count of its table, a literal start or
  length outside the item, a literal length of 0, and a literal length that does not fit behind any start. It refuses
  an alphanumeric item, a group or a part as a subscript, and a part of a table without subscripts. `T(I+1)` is two
  subscripts to it, and `T(I-1)` names an item `I-1`. The front end refuses the same.
- **rejected** GnuCOBOL takes a space in front of the parenthesis, as in `T (2)`, any arithmetic in a subscript, start
  or length, as in `T(I + I)`, and an item with decimal places as a start or a length. The front end rejects them, and
  a literal behind `+` or `-` above 2147483647, which GnuCOBOL rejects too.
  (`corpus/m6/rejected/subscript-after-space.cbl`, `subscript-arithmetic`)

### Reference modification

- **`reference-modification`** A part of an item, `X(start:length)` or `X(start:)`, is text, also for a numeric item or
  a group: it can be moved to, compared and tested like an alphanumeric item of its length. For an `S9V9` holding -1.5,
  `V(1:2)` is `1u`, the stored bytes, and `MOVE "7" TO V(1:1)` makes it -7.5. A number moved to a part goes in from the
  left, padded with spaces, so with `N` holding `123`, `MOVE 5 TO N(2:2)` makes it `15 `. (`part-of-number`)

A start and a length take the same forms as a subscript, and an element of a table can have both.
(`reference-modification-forms`, `reference-modification`)

A numeric literal compared with a part of a fixed length is compared as with an alphanumeric item of that length, see
`compare-text-with-number`: `X(3:2) = -12` is true when the part holds `-1`. `ZERO` beside a part whose length is an
item is a text of zeros in the length the part has when the program runs. (`compare-part-of-item`,
`reference-modification-forms`)

- **`length-zero`** A part of length 0 takes no byte. `DISPLAY` shows nothing, a `MOVE` to it changes nothing, and as a
  sender it counts as text of no characters, so a numeric receiver gets zeros. In a comparison it is padded with spaces:
  it equals `SPACE` and `"  "`, and it is less than `"A"`. It equals `ZERO` too, it is neither `POSITIVE` nor
  `NEGATIVE`, and it is `NUMERIC` and `ALPHABETIC` at once. (`length-zero`)

- **`length-zero-one-byte`** GnuCOBOL's compiler stores a literal into an item of one byte itself, without looking at
  the length of the part. So a literal that is not blank, moved to a part of length 0 of a `PIC X`, a `PIC 9` or a group
  of one byte, puts the byte there that it puts with length 1, at the start of the part, also when that lies behind the
  item. A blank literal, `SPACE`, `ZERO` and an item put nothing there, and a part of length 0 of a longer item takes no
  byte at all. (`length-zero-one-byte`)

- **`move-overlap-parts`** A `MOVE` between parts of text that share bytes gives what a copy of the sender would give,
  in both directions. A number moved to itself through the same subscript keeps its bytes. (`move-overlap-parts`)

- **rejected** A numeric literal compared with a part whose length is an item is compared otherwise:
  `X(I:2) = -12` is true and `X(I:L) = -12` is false for the same part, and `X(I:L) = -5` is false for a part holding
  `5`. The front end rejects the comparison. (`corpus/m6/rejected/compare-part-of-unknown-length.cbl`)
- **rejected** `cobc` takes a part whose start is a literal and whose length is an item to end with its item at the
  latest. It warns that a text longer than that, without its spaces at the end, is longer than the reference
  modification, and settles `=` as false and `NOT =` as true. For a `PIC X(10)`, `B(10:D) = "AB"` is false when `D` is
  6 and the part holds `AB`. It settles a table element the same way, from its own length, and does so in an
  abbreviated condition and in `EVALUATE`, with or without parentheses there. Parentheses in an `IF` leave the
  comparison to the program, and so do an item as the start and the comparisons for order, such as `<`. The front
  end rejects the comparisons it settles. Found with seed 23010837 at size 200.
  (`corpus/m6/rejected/compare-part-with-longer-text.cbl`)
- **rejected** GnuCOBOL refuses a number with decimal places, or a literal with them, moved to a part, a part as the
  count of `TIMES`, and a part of a condition name. The front end refuses them too, and also a part as an operand of a
  calculation, as GnuCOBOL does.
- **background** A `MOVE` of a number to a part of the same record, or from one, that shares bytes with it has a result
  that depends on the order in which GnuCOBOL moves the digits. The front end rejects it when both places are fixed,
  and the engine stops the run otherwise. (`corpus/m6/rejected/move-overlap-number.cbl`,
  `corpus/m6/stopped/move-overlap-number.cbl`)
- **background** A literal moved to a part longer than its item: GnuCOBOL makes the literal as long as the item, padded
  with spaces or cut, and moves the length of the part from that. The bytes behind the item come from whatever follows
  the literal in its memory, such as a binary zero or another constant. A part no longer than its item is fine wherever
  it starts, and so are an item, `SPACE` and `ZERO` as the sender. A literal length past the item does not compile, and
  the engine stops the run when the start or the length is an item. (`corpus/m6/stopped/literal-into-long-part.cbl`)

### INITIALIZE

- **`initialize`** `INITIALIZE` without a phrase sets text to spaces and numbers to zeros, every element of a table
  included. A part of an item gets spaces. In a group it leaves out elementary `FILLER` items and every redefinition
  below the item it names, but not an item it names itself. The operands are set one after another, and a subscript is
  read when its operand's turn comes. (`initialize`)

- **`initialize-table-with-filler`** In a table, `INITIALIZE` sets the first occurrence and copies it over the others,
  so the bytes of each `FILLER` item in the table become those of the first occurrence. A table in which nothing is set,
  because it holds only `FILLER` items, keeps its bytes. (`initialize-table-with-filler`)

- **rejected** `INITIALIZE` with `WITH FILLER`, `ALL TO VALUE`, `THEN TO DEFAULT` or `REPLACING`. GnuCOBOL refuses a
  table without subscripts and a literal as operands. (`corpus/m6/rejected/initialize-replacing.cbl`)

### Names

- **`qualified-names`** A name is qualified with `OF` or `IN` and the groups around it, from the nearest outward. Groups
  can be left out, but not swapped: `A OF R` is the `A` somewhere in `R`, `A OF R OF G` is not the `A` in `G` in `R`.
  The qualified name must then fit exactly one item or condition name. GnuCOBOL does not prefer the item with fewer
  groups around it, so `A` is ambiguous when one `A` is a record and another lies in a group. A `FILLER` group is passed
  over: an `A` inside it is `A OF` the group around the `FILLER`. (`qualified-names`)

A condition name is qualified by its item and the groups around that. (`condition-name-qualified`,
`condition-names-in-groups`)

- **rejected** Two items with the same name and the same groups around them compile as long as no statement uses the
  name. That holds when one of them lies in a `FILLER` group as well. The front end rejects both.
  (`corpus/m6/rejected/duplicate-name-through-filler`)
- **rejected** GnuCOBOL compiles `OCCURS 0`, and the C code it makes writes one byte behind the record, for which the C
  compiler warns. (`corpus/m6/rejected/occurs-zero`)
- **rejected** GnuCOBOL compiles a condition name for a `FILLER` item, a `REDEFINES` behind another clause and a
  `REDEFINES` of an item with `OCCURS`, the last two with a warning. A `VALUE` for a group that has a `VALUE` inside
  it is ignored in favour of the group's. A numeric `VALUE` for a group is stored as text, with a warning, and a text
  longer than the group is cut, with a warning too. The front end rejects all of them.
- **background** `cobc` crashes with a segmentation fault when it compiles a group compared with an expression, as in
  `IF G = N + 1`. The front end rejects it.

## End of the run

- **`end-stop-run`** `STOP RUN` ends the run with exit code 0.
- **`end-no-stop-run`** A program without `STOP RUN` ends after its last statement, also with exit
  code 0. (`no-stop-run`)
- **`end-after-stop-run`** Statements after `STOP RUN` compile and never run. (`after-stop-run`)

## Compiler messages that mean nothing

- **background** Every successful `cobc` run prints `warning: "_FORTIFY_SOURCE" redefined`. It comes
  from the C flags Ubuntu built the package with and says nothing about the COBOL program. The exit
  code of `cobc` is what counts.

## Source text

- **`source-trailing-spaces`** Trailing spaces up to column 72 are part of a literal that continues
  on the next line. Spaces from column 73 on are not. (`continuation`, `continued-trailing-spaces`)
- **`source-short-line`** A continued line that ends before column 72 counts as filled up with
  spaces to column 72. `DISPLAY "AB` continued by `"CD"` displays `AB`, 50 spaces, then `CD`,
  although the file holds no trailing spaces. An editor that strips trailing spaces does not change
  the program. (`continued-short-line`)
- **`source-past-72`** Text from column 73 is ignored, also when it would close a literal.
  (`past-column-72`)
- **`source-long-line`** `cobc` warns when a line is longer than 512 bytes and still reads columns
  8-72 correctly. (`long-lines`)
- **`source-empty-literal`** An empty literal is not empty: `DISPLAY ""` displays one space. `cobc`
  says so in a warning ("alphanumeric literal has zero length; a SPACE will be assumed"). Each empty
  literal in a list of operands adds its own space. (`empty-literal`)
- **`source-area-a`** The continuation of a literal may start in area A, columns 8-11. `cobc`
  accepts it without a warning under `-std=default`. (`continuation-in-area-a`)
- **`source-column-71`** A continuation can open in column 71, with one character per line.
  (`continuation-in-column-71`)
- **rejected** A continuation whose opening delimiter is in column 72, with no room for text after
  it, does not compile. The front end rejects it too.
- **`source-longest-literal`** The longest literal `cobc` compiles has 8191 characters, counting a
  doubled delimiter once. The front end rejects anything longer.
- **rejected** A literal that is already closed can still be continued: `DISPLAY "AB"` followed by a
  continuation line with `"CD"` displays `ABCD`, with a warning about continued words. The front end
  rejects this form, and also comment or blank lines inside a continued literal, which `cobc`
  accepts.

## Data names

- **rejected** GnuCOBOL refuses 594 words as data names. The front end refuses the same ones, and
  takes every other word. The list was made by compiling one program for each of the 1,146 words
  that `cobc` lists as reserved words, intrinsic functions, mnemonic names and system names, with
  the word as an item that is declared, displayed and moved. Words that compiled also ran correctly.
- **rejected** Two more words do not work as a data name, although `cobc` does not list them: `PROCESS`
  and `INCLUDE`. They are directives. `cobc` skips the rest of a line behind `PROCESS` with a warning,
  and looks for a file behind `INCLUDE`. They are the only ones among the 2,300 other words in capitals
  that occur inside of `cobc` and its library. The front end refuses both, and `PROCESS` as the name of
  the program too. The programs are in `corpus/m5/rejected`: `data-name-process`, `data-name-include` and
  `program-name-process`. As the name of a paragraph they differ again: see
  [Headers and names](#headers-and-names).
- **`name-free-word`** `CONSOLE`, `PRINTER` and `MAX` are among the words that can be used.
  (`data-names`)
- **`name-longest`** A name can have 63 characters. (`data-names`)
- **`name-digit-first`** It can start with a digit. (`data-names`)
- **`name-two-hyphens`** It can contain two hyphens in a row. (`data-names`)
- **`name-of-program`** It can be the same as the program name. (`data-names`)
- **`name-case`** Case does not matter: `Mixed-Case` and `MIXED-CASE` are the same item.
  (`data-names`)
- **rejected** Two items can have the same name if no statement uses it. The front end rejects this.

## Program names

- **rejected** The program name becomes the name of a C function, so some names do not compile
  although COBOL has nothing against them: `main`, `printf`, `int`, `class`, and in capitals `FILE`
  and `EOF`. Case matters: `MAIN` and `Printf` are fine. None of the clashes with C has a hyphen.
- **rejected** A name longer than 31 characters does not compile.
- **rejected** Most reserved words compile as a program name, even `IS` and `DATE`. These do not, in
  any spelling: `END-OF-PAGE`, `EOP`, `FUNCTION`, `INVALID`, `NULL`, `OVERFLOW`, `PIC`, `PICTURE`,
  `PROCESS`, `SUPPRESS`, `WHEN`.
- **rejected** The front end rejects all of these. Its list was made by compiling and running one
  program for each of about 5,000 names: every reserved word, every name visible in the C code
  generated for an M0 program, every function exported by the C library, the maths library and
  `libcob`, the keywords of C and C++, and every lower-case word inside the `cobc` executable. Names
  that compiled also ran correctly. A new construct can bring in other C headers, so repeat this
  when the subset grows. For data items and `MOVE` the generated code brought in eight new names,
  and none of them clashes. Arithmetic brings in the header of the number library GMP. Of the 535
  names that are new with it, only keywords of C fail, and the list already had those. Conditions
  bring in 24 more names that a program could have. Only `WHEN` fails, which the list has too. Paragraphs and
  `PERFORM` bring in 57. `OVERFLOW` and three keywords of C fail, and the list has all four.

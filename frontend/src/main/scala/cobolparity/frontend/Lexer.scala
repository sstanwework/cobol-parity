package cobolparity.frontend

import cobolparity.ir.NumericLiteral
import cobolparity.ir.NumericLiteral.Sign

import java.nio.charset.StandardCharsets.ISO_8859_1

/**
 * Reads fixed-format reference source and hands out tokens one at a time.
 *
 * Tokens are produced on demand, so the first construct outside the subset is the one
 * reported, in source order.
 *
 * Layout of a physical line, in 1-based columns:
 *   - 1-6: sequence area, ignored
 *   - 7: indicator. Space is a code line, `*` or `/` a comment line, `-` a continuation line
 *   - 8-72: program text. Area A is 8-11, area B is 12-72. A line that ends before column 72
 *     counts as filled up with spaces, so a literal left open on it holds those spaces
 *   - 73 on: ignored
 *
 * Lines end at LF. Source bytes map one-to-one onto chars (ISO-8859-1), so a literal's
 * chars are exactly its source bytes.
 */
private[frontend] final class Lexer(source: Array[Byte]):
  import Lexer.*

  private val lines: IndexedSeq[String] = splitLines(new String(source, ISO_8859_1))

  /** Index into `lines` of the current line, or -1 before the first. */
  private var lineIndex = -1
  /** Program text (columns 8-72) of the current line. */
  private var text = ""
  /** Index in `text` of the next character to read. */
  private var pos = 0
  /** True after PIC or PICTURE, and still after an IS that follows it: a picture string comes next. */
  private var pictureExpected = false
  /** True once that IS has been read. */
  private var isAfterIs = false

  /**
   * Whether operators and parentheses are tokens, as they are in COMPUTE and in conditions. A literal can then
   * stand directly beside them. Everywhere else they are rejected, except those of subscripts and reference
   * modifications.
   */
  var readsFormula = false

  /**
   * How many parentheses of subscripts or reference modifications are open. One opens directly behind a name, or
   * directly behind the parenthesis that closes the subscripts in front of a reference modification. Inside, the
   * source is read as in a formula, and a colon is a token too.
   */
  private var referenceDepth = 0

  private def readsOperators: Boolean = readsFormula || referenceDepth > 0

  def next(): Token =
    skipSpaces()
    while pos >= text.length do
      if !advanceToCodeLine() then return Token.End(lines.length.max(1))
      skipSpaces()
    val line = lineIndex + 1
    if pictureExpected then return picture(line)
    val c = text.charAt(pos)
    if c == '"' || c == '\'' then literal(c, line)
    else if startsNumber then number(line)
    else if c == '.' then period(line)
    else if isWordStart(c) then word(line)
    else symbol(c, line)

  private def skipSpaces(): Unit =
    while pos < text.length && text.charAt(pos) == ' ' do pos += 1

  /** Moves to the next code line, skipping blank and comment lines. False at end of source. */
  private def advanceToCodeLine(): Boolean =
    while lineIndex + 1 < lines.length do
      lineIndex += 1
      kindOf(lineIndex) match
        case Kind.Blank | Kind.Comment => ()
        case Kind.Continuation =>
          unsupported("continuation line that does not continue an alphanumeric literal", lineIndex + 1)
        case Kind.Code =>
          text = programText(lines(lineIndex))
          pos = 0
          return true
    false

  private def kindOf(index: Int): Kind =
    val raw = lines(index)
    val line = index + 1
    checkCharacters(raw, line)
    if raw.length < 7 then Kind.Blank
    else
      raw.charAt(6) match
        case ' '       => if programText(raw).forall(_ == ' ') then Kind.Blank else Kind.Code
        case '*' | '/' => Kind.Comment
        case '-'       => Kind.Continuation
        case 'D' | 'd' => unsupported("debugging line (D in column 7)", line)
        case other     => unsupported(s"indicator '$other' in column 7", line)

  /**
   * Reads an alphanumeric literal that opens with `quote` at `pos`. A doubled delimiter
   * stands for one delimiter. A literal still open at column 72 continues on the next line,
   * which must be a continuation line whose first non-blank character, in area A or B, is
   * the same delimiter.
   */
  private def literal(quote: Char, startLine: Int): Token =
    val value = new StringBuilder
    pos += 1
    var closed = false
    while !closed do
      if pos >= text.length then continueLiteral(quote, startLine)
      else
        val c = text.charAt(pos)
        if c != quote then
          value += c
          pos += 1
        else if pos + 1 < text.length && text.charAt(pos + 1) == quote then
          value += quote
          pos += 2
        else
          pos += 1
          closed = true
    // A comma or semicolon here is a separator; the next token names it.
    if !(if readsOperators then " .,;=<>):" else " .,;").contains(charAt(pos)) then
      unsupported("alphanumeric literal not followed by a space or period", lineIndex + 1)
    if value.length > MaxLiteralLength then
      unsupported(s"alphanumeric literal longer than $MaxLiteralLength characters", startLine)
    // GnuCOBOL reads a literal with nothing between its delimiters as one space.
    Token.Literal(if value.isEmpty then " " else value.toString, startLine)

  /** Moves from a line that ends inside a literal to the continuation line that carries it on. */
  private def continueLiteral(quote: Char, startLine: Int): Unit =
    val nextIndex = lineIndex + 1
    if nextIndex >= lines.length || kindOf(nextIndex) != Kind.Continuation then
      unsupported("unterminated alphanumeric literal", startLine)
    lineIndex = nextIndex
    text = programText(lines(lineIndex))
    val line = lineIndex + 1
    val first = text.indexWhere(_ != ' ')
    if first < 0 then unsupported("continuation line with no continued literal", line)
    if text.charAt(first) != quote then unsupported(s"continuation line not starting with $quote", line)
    if first == ProgramTextLength - 1 then unsupported("literal continuation starting in column 72", line)
    pos = first + 1

  private def period(line: Int): Token =
    pos += 1
    if pos < text.length && text.charAt(pos) != ' ' then unsupported("period not followed by a space", line)
    Token.Period(line)

  /**
   * Whether a numeric literal starts at `pos`. Digits that run on into letters or a hyphen, as in
   * `1ST-ITEM`, are a word. A literal that opens with its sign or decimal point needs a space in front. In a
   * formula a decimal point can also follow an operator or a parenthesis, and a sign with a digit behind it
   * always opens a literal.
   */
  private def startsNumber: Boolean =
    val before = if pos == 0 then ' ' else text.charAt(pos - 1)
    val afterSpace = before == ' '
    def numberFollows = digitAt(pos + 1) || (charAt(pos + 1) == '.' && digitAt(pos + 2))
    text.charAt(pos) match
      case '+' | '-' => (afterSpace || readsOperators) && numberFollows
      case '.'       => (afterSpace || (readsOperators && "(*/=<>:".contains(before))) && digitAt(pos + 1)
      case _         => digitAt(pos) && !isWordPart(charAt(endOfDigits(pos)))

  private def number(line: Int): Token =
    val sign = text.charAt(pos) match
      case '+' => Sign.PLUS
      case '-' => Sign.MINUS
      case _   => Sign.NONE
    if sign != Sign.NONE then pos += 1
    val integerPart = text.substring(pos, endOfDigits(pos))
    pos += integerPart.length
    // A point with no digit after it is the period that ends the sentence.
    val fraction = if charAt(pos) == '.' then text.substring(pos + 1, endOfDigits(pos + 1)) else ""
    if fraction.nonEmpty then pos += 1 + fraction.length
    if !(if readsOperators then " .,;+*/=<>):" else " .,;").contains(charAt(pos)) then
      unsupported("numeric literal not followed by a space or period", line)
    val digits = integerPart + fraction
    if digits.length > MaxDigits then unsupported(s"numeric literal longer than $MaxDigits digits", line)
    Token.Number(NumericLiteral(sign, digits, fraction.length), line)

  /** The character at `index` of the program text, or a space past its end. */
  private def charAt(index: Int): Char = if index < text.length then text.charAt(index) else ' '

  private def digitAt(index: Int): Boolean = isAsciiDigit(charAt(index))

  /** Index of the first character from `start` on that is not a digit. */
  private def endOfDigits(start: Int): Int =
    val end = text.indexWhere(!isAsciiDigit(_), start)
    if end < 0 then text.length else end

  private def word(line: Int): Token =
    val start = pos
    while pos < text.length && isWordPart(text.charAt(pos)) do pos += 1
    val w = text.substring(start, pos)
    if pos < text.length && (text.charAt(pos) == '"' || text.charAt(pos) == '\'') then
      unsupported(prefixedLiteral(w), line)
    if w.endsWith("-") then unsupported(s"word ending in a hyphen ($w)", line)
    val token = Token.Word(w, line, spaceBehind = charAt(pos) == ' ')
    pictureExpected = token.upper == "PIC" || token.upper == "PICTURE"
    token

  /**
   * Reads a picture string: everything up to the next space, without a period, comma or semicolon at its
   * end. Its characters mean something else here than in the rest of the source.
   */
  private def picture(line: Int): Token =
    val space = text.indexOf(' ', pos)
    val end = if space < 0 then text.length else space
    val run = text.substring(pos, end)
    val first = !isAfterIs
    if first && run.equalsIgnoreCase("IS") then
      isAfterIs = true
      pos = end
      Token.Word(run, line)
    else
      pictureExpected = false
      isAfterIs = false
      val string = if ".,;".contains(run.last) then run.init else run
      pos += string.length
      if string.isEmpty then next() else Token.Picture(string, line)

  private def symbol(c: Char, line: Int): Token =
    val following = charAt(pos + 1)
    val operator = OperatorPairs.find(text.startsWith(_, pos)).getOrElse(c.toString)
    val before = if pos == 0 then ' ' else text.charAt(pos - 1)
    if c == '(' && (referenceDepth > 0 || isWordPart(before) || before == ')') then referenceDepth += 1
    else if c == ')' && referenceDepth > 0 then referenceDepth -= 1
    else if !(readsOperators && (Operators(operator) || operator == ":")) then
      val construct = c match
        case '*' if following == '>'              => "inline comment (*>)"
        case '*' if following == '*'              => "exponentiation (**)"
        case '>' if following == '>'              => "compiler directive (>>)"
        case '+' | '-' if isAsciiDigit(following) => "sign not preceded by a space"
        case ','                                  => "separator comma"
        case ';'                                  => "separator semicolon"
        case '(' | ')'                            => "parenthesis"
        case _                                    => s"character '$c'"
      unsupported(construct, line)
    pos += operator.length
    Token.Symbol(operator, line, spaceBehind = charAt(pos) == ' ')

private[frontend] object Lexer:
  private enum Kind:
    case Blank, Comment, Code, Continuation

  private def splitLines(s: String): IndexedSeq[String] =
    if s.isEmpty then IndexedSeq.empty
    else
      val parts = s.split("\n", -1).toIndexedSeq
      if s.endsWith("\n") then parts.dropRight(1) else parts

  /** The longest literal GnuCOBOL compiles, counting a doubled delimiter once. */
  private val MaxLiteralLength = 8191

  /** The most digits GnuCOBOL gives a numeric item, and the limit its dialect file sets for a literal. */
  private val MaxDigits = 38

  private val Operators = Set("+", "-", "*", "/", "=", "<", ">", "<=", ">=", "<>", "(", ")")

  /** Two characters that count as one symbol, whether it is an operator or not. */
  private val OperatorPairs = Seq("<=", ">=", "<>", "**", "*>", ">>")

  /** Number of columns in the program text, 8-72. */
  private val ProgramTextLength = 65

  /** Columns 8-72 of a physical line, filled up with spaces when the line is shorter. */
  private def programText(raw: String): String =
    raw.slice(7, 7 + ProgramTextLength).padTo(ProgramTextLength, ' ')

  /** Source is printable ASCII. Anything else is rejected wherever it appears. */
  private def checkCharacters(raw: String, line: Int): Unit =
    raw.find(c => c < ' ' || c > '~') match
      case None => ()
      case Some('\r') => unsupported("carriage return (CRLF line ending)", line)
      case Some('\t') => unsupported("tab character", line)
      case Some(c) if c > '~' && c != '\u007f' => unsupported(f"non-ASCII byte 0x${c.toInt}%02X", line)
      case Some(c) => unsupported(f"control character 0x${c.toInt}%02X", line)

  private def isWordStart(c: Char): Boolean = isAsciiLetter(c) || isAsciiDigit(c)

  private def isWordPart(c: Char): Boolean = isWordStart(c) || c == '-'

  private def isAsciiLetter(c: Char): Boolean = (c >= 'A' && c <= 'Z') || (c >= 'a' && c <= 'z')

  private def isAsciiDigit(c: Char): Boolean = c >= '0' && c <= '9'

  private def prefixedLiteral(prefix: String): String =
    prefix.toUpperCase(java.util.Locale.ROOT) match
      case "X"        => "hexadecimal literal (X\"...\")"
      case "N" | "NX" => "national literal (N\"...\")"
      case "Z"        => "null-terminated literal (Z\"...\")"
      case "B" | "BX" => "boolean literal (B\"...\")"
      case "H"        => "hexadecimal numeric literal (H\"...\")"
      case other      => s"literal with prefix $other"

package cobolparity.frontend

import scala.collection.mutable

/** The tokens of one program, shared by the parts of the parser: the current one, and the next on demand. */
private[frontend] final class Tokens(lexer: Lexer):
  private var current: Token = lexer.next()
  /** Tokens that have been read but not reached. */
  private val ahead = mutable.Queue[Token]()
  private var consumed: Token = current

  /** The token being looked at. */
  def token: Token = current

  /** The most recently consumed token. */
  def previous: Token = consumed

  /** Line of the most recently consumed token. */
  def previousLine: Int = consumed.line

  def advance(): Unit =
    consumed = current
    current = if ahead.isEmpty then lexer.next() else ahead.dequeue()

  /** The token `distance` after the current one. */
  def peek(distance: Int = 1): Token =
    while ahead.size < distance do ahead += lexer.next()
    if distance == 0 then current else ahead(distance - 1)

  def isWord(upper: String, distance: Int = 0): Boolean = is(peek(distance), upper)

  /** Whether the most recently consumed token is this word. */
  def previousIsWord(upper: String): Boolean = is(consumed, upper)

  private def is(token: Token, upper: String): Boolean = token match
    case w: Token.Word => w.upper == upper
    case _             => false

  def expectPeriod(construct: => String): Unit = current match
    case _: Token.Period => advance()
    case t               => unsupported(construct, t.line)

  /** Whether a SIZE ERROR phrase comes next: SIZE ERROR, with NOT or ON or both in front. */
  def startsSizeError: Boolean = sizeErrorWords > 0

  /** Moves past the words of a SIZE ERROR phrase, and returns whether NOT is one of them. */
  def skipSizeError(): Boolean =
    val negated = isWord("NOT")
    for _ <- 1 to sizeErrorWords do advance()
    negated

  private def sizeErrorWords: Int =
    val not = if isWord("NOT") then 1 else 0
    val on = if isWord("ON", not) then 1 else 0
    if isWord("SIZE", not + on) && isWord("ERROR", not + on + 1) then not + on + 2 else 0

  def isSymbol(text: String, distance: Int = 0): Boolean = peek(distance) match
    case s: Token.Symbol => s.text == text
    case _               => false

  /**
   * Runs `read` with operators and parentheses as tokens. The current token has been read before that, and the
   * one after the formula is read in the same way.
   */
  def inFormula[T](read: => T): T =
    lexer.readsFormula = true
    val result = read
    lexer.readsFormula = false
    result

package cobolparity.frontend

/** The tokens of one program, shared by the parts of the parser: the current one, and the next on demand. */
private[frontend] final class Tokens(lexer: Lexer):
  private var current: Token = lexer.next()
  private var lookahead: Option[Token] = None
  private var consumedLine = current.line

  /** The token being looked at. */
  def token: Token = current

  /** Line of the most recently consumed token. */
  def previousLine: Int = consumedLine

  def advance(): Unit =
    consumedLine = current.line
    current = lookahead match
      case Some(t) =>
        lookahead = None
        t
      case None => lexer.next()

  /** The token after the current one. */
  def peek(): Token =
    lookahead.getOrElse:
      val t = lexer.next()
      lookahead = Some(t)
      t

  def isWord(upper: String): Boolean = current match
    case w: Token.Word => w.upper == upper
    case _             => false

  def expectPeriod(construct: => String): Unit = current match
    case _: Token.Period => advance()
    case t               => unsupported(construct, t.line)

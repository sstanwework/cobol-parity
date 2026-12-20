package cobolparity.frontend

import cobolparity.ir.*
import cobolparity.frontend.Parser.MaxDepth
import cobolparity.frontend.Token.describe

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * Recursive-descent parser for the subset:
 *
 * {{{
 * IDENTIFICATION DIVISION.
 * PROGRAM-ID. program-name.
 * [DATA DIVISION ...]
 * PROCEDURE DIVISION.
 * sentence...
 *
 * sentence  = statement... .
 * statement = DISPLAY operand... [[WITH] NO ADVANCING]
 *           | MOVE sender TO data-name...
 *           | ADD ... | SUBTRACT ... | MULTIPLY ... | DIVIDE ... | COMPUTE ...
 *           | IF ...
 *           | CONTINUE
 *           | STOP RUN
 * operand   = literal | data-name
 * sender    = literal | data-name | SPACE | SPACES | ZERO | ZEROS | ZEROES
 * }}}
 *
 * [[DataDivision]] reads the DATA DIVISION, [[Arithmetic]] the statements that calculate, and [[Decisions]] those that
 * have a condition.
 *
 * Anything else is rejected with an [[UnsupportedFeature]] that names the construct.
 */
private[frontend] final class Parser(lexer: Lexer):
  private val tokens = Tokens(lexer)
  import tokens.*

  private var items = Items(tokens, Nil)
  private var arithmetic = Arithmetic(tokens, items, body)
  private var decisions = Decisions(tokens, items, body)
  /** How many statements and SIZE ERROR phrases the current statement is in. */
  private var depth = 0

  def parseProgram(): Program =
    identificationDivision()
    val programId = programIdParagraph()
    val workingStorage = if isWord("DATA") then DataDivision(tokens).parse() else Nil
    items = Items(tokens, workingStorage)
    arithmetic = Arithmetic(tokens, items, body)
    decisions = Decisions(tokens, items, body)
    procedureDivisionHeader()
    val statements = procedureBody()
    UnreadableNumbers(workingStorage, statements).reject()
    Program(programId, workingStorage.asJava, statements.asJava)

  private def identificationDivision(): Unit =
    token match
      case w: Token.Word if w.upper == "IDENTIFICATION" => advance()
      case w: Token.Word if w.upper == "ID"             => unsupported("ID DIVISION (abbreviated header)", w.line)
      case w: Token.Word if w.upper == "PROGRAM-ID" =>
        unsupported("PROGRAM-ID without an IDENTIFICATION DIVISION header", w.line)
      case _: Token.End => unsupported("empty source", token.line)
      case t            => unsupported(s"${describe(t)} before IDENTIFICATION DIVISION", t.line)
    if !isWord("DIVISION") then unsupported(s"IDENTIFICATION followed by ${describe(token)}", token.line)
    advance()
    expectPeriod("IDENTIFICATION DIVISION header without a period")

  private def programIdParagraph(): String =
    token match
      case w: Token.Word if w.upper == "PROGRAM-ID" => advance()
      case t                                        => unsupported(beforeProgramId(t), t.line)
    expectPeriod("PROGRAM-ID without a period")
    val name = token match
      case w: Token.Word if Vocabulary.reserved(w.upper) =>
        unsupported(s"reserved word ${w.upper} as program name", w.line)
      case w: Token.Word =>
        ProgramNames.problem(w.text).foreach(unsupported(_, w.line))
        advance()
        w.text
      case l: Token.Literal => unsupported("program name given as a literal", l.line)
      case n: Token.Number  => unsupported("program name of digits only", n.line)
      case t                => unsupported("PROGRAM-ID without a program name", t.line)
    token match
      case _: Token.Period => advance()
      case w: Token.Word   => unsupported(s"PROGRAM-ID clause ${w.upper}", w.line)
      case t               => unsupported("program name without a period", t.line)
    name

  private def beforeProgramId(t: Token): String = t match
    case w: Token.Word if Vocabulary.identificationParagraphs(w.upper) => s"${w.upper} paragraph"
    case w: Token.Word if w.upper.endsWith("-ID")                      => w.upper
    case t                                                             => s"${describe(t)} instead of PROGRAM-ID"

  private def procedureDivisionHeader(): Unit =
    token match
      case w: Token.Word if w.upper == "PROCEDURE" => advance()
      case w: Token.Word if Vocabulary.identificationParagraphs(w.upper) =>
        unsupported(s"${w.upper} paragraph", w.line)
      case w: Token.Word if Vocabulary.divisions(w.upper) => unsupported(s"${w.upper} DIVISION", w.line)
      case w: Token.Word if w.upper == "END"              => unsupported("END PROGRAM", w.line)
      case _: Token.End => unsupported("program without a PROCEDURE DIVISION", token.line)
      case t            => unsupported(s"${describe(t)} before PROCEDURE DIVISION", t.line)
    if !isWord("DIVISION") then unsupported(s"PROCEDURE followed by ${describe(token)}", token.line)
    advance()
    token match
      case _: Token.Period => advance()
      case w: Token.Word   => unsupported(s"PROCEDURE DIVISION ${w.upper}", w.line)
      case t               => unsupported("PROCEDURE DIVISION header without a period", t.line)

  private def procedureBody(): List[Statement] =
    val statements = ArrayBuffer[Statement]()
    // True once a statement has been read in the current sentence.
    var sentenceOpen = false
    var done = false
    while !done do
      token match
        case _: Token.End => done = true
        case p: Token.Period =>
          if !sentenceOpen then unsupported("empty sentence (period with no statement)", p.line)
          sentenceOpen = false
          advance()
        case w: Token.Word =>
          statements ++= statement().getOrElse(unsupported(statementPosition(w, sentenceOpen), w.line))
          sentenceOpen = true
        case t: (Token.Literal | Token.Number | Token.Picture | Token.Symbol) =>
          unsupported(s"${describe(t)} where a statement is expected", t.line)
    if statements.isEmpty then unsupported("PROCEDURE DIVISION with no statements", token.line)
    if sentenceOpen then unsupported("last sentence without a closing period", previousLine)
    statements.toList

  /** Reads the statement that starts here, or nothing if this is not the verb of a supported one. */
  private def statement(): Option[List[Statement]] = verb match
    case "DISPLAY"  => Some(List(display()))
    case "MOVE"     => Some(List(move()))
    case "ADD"      => Some(List(arithmetic.add()))
    case "SUBTRACT" => Some(List(arithmetic.subtract()))
    case "MULTIPLY" => Some(List(arithmetic.multiply()))
    case "DIVIDE"   => Some(List(arithmetic.divide()))
    case "COMPUTE"  => Some(List(arithmetic.compute()))
    case "IF"       => Some(List(decisions.ifStatement()))
    case "CONTINUE" => Some(List(continueStatement()))
    case "STOP"     => Some(List(stopRun()))
    case _          => None

  /** The current word in capitals, or nothing if the token is not a word. */
  private def verb: String = token match
    case w: Token.Word => w.upper
    case _             => ""

  /** Reads statements inside of another one. They go on up to a word that starts no statement, or a period. */
  private def body(kind: Body): List[Statement] =
    if depth == MaxDepth then unsupported(s"${kind.owner} nested more than $MaxDepth deep", previousLine)
    depth += 1
    val statements = ArrayBuffer[Statement]()
    var next = statement()
    while next.nonEmpty do
      statements ++= next.get
      next = statement()
    if statements.isEmpty then
      token match
        case w: Token.Word if !startsSizeError && !endsBody(w.upper) => unsupported(statementPosition(w, true), w.line)
        case t => unsupported(s"${kind.name} with ${describe(t)} where a statement is expected", t.line)
    depth -= 1
    statements.toList

  /** Whether a word ends the statements inside of another one, and is not a mistake there. */
  private def endsBody(upper: String): Boolean = upper == "ELSE" || upper.startsWith("END")

  /** Names a word found where a statement should start. */
  private def statementPosition(w: Token.Word, sentenceOpen: Boolean): String =
    val u = w.upper
    if startsSizeError then "SIZE ERROR phrase without an arithmetic statement"
    else if u == "END" then "END PROGRAM"
    else if u == "ELSE" then "ELSE without IF"
    else if u == "NEXT" && isWord("SENTENCE", 1) then "NEXT SENTENCE"
    else if u.startsWith("END-") then u
    else if Vocabulary.verbs(u) then s"$u statement"
    else if Vocabulary.divisions(u) then s"$u DIVISION after PROCEDURE DIVISION"
    else if sentenceOpen then s"unknown word ${w.text}"
    else
      peek() match
        case _: Token.Period                     => s"paragraph ${w.text}"
        case n: Token.Word if n.upper == "SECTION" => s"section ${w.text}"
        case _                                   => s"unknown word ${w.text}"

  private def display(): Display =
    val line = token.line
    advance()
    val operands = ArrayBuffer[Operand]()
    var more = true
    while more do
      token match
        case l: Token.Literal =>
          operands += AlphanumericLiteral(l.value)
          advance()
        case n: Token.Number =>
          operands += n.value
          advance()
        case w: Token.Word if !DataNames.isReserved(w.upper) => operands += items.reference(w)
        case _ => more = false
    if operands.isEmpty then unsupported(displayOperand(token), token.line)
    var advancing = true
    if isWord("WITH") then
      advance()
      if !isWord("NO") then unsupported(s"DISPLAY ... WITH ${describe(token)}", token.line)
    if isWord("NO") then
      advance()
      if !isWord("ADVANCING") then unsupported(s"DISPLAY ... NO ${describe(token)}", token.line)
      advance()
      advancing = false
    rejectDisplayClause()
    Display(operands.asJava, advancing, line)

  /** Names what stands where DISPLAY's first operand should be. */
  private def displayOperand(t: Token): String = t match
    case w: Token.Word if w.upper == "ALL" => "ALL literal in DISPLAY"
    case w: Token.Word if Vocabulary.figurativeConstants(w.upper) =>
      s"figurative constant ${w.upper} in DISPLAY"
    case w: Token.Word if !Vocabulary.verbs(w.upper) => s"${w.upper} in DISPLAY"
    case _                                           => "DISPLAY without operands"

  /** After DISPLAY's operands, only a new statement or a period may follow. */
  private def rejectDisplayClause(): Unit = token match
    // It belongs to an arithmetic statement around this one.
    case _ if startsSizeError => ()
    case w: Token.Word if Vocabulary.displayClauses.contains(w.upper) =>
      unsupported(Vocabulary.displayClauses(w.upper), w.line)
    case w: Token.Word if w.upper == "ALL" => unsupported("ALL literal in DISPLAY", w.line)
    case w: Token.Word if Vocabulary.figurativeConstants(w.upper) =>
      unsupported(s"figurative constant ${w.upper} in DISPLAY", w.line)
    case w: Token.Word if !Vocabulary.verbs(w.upper) && !endsBody(w.upper) =>
      unsupported(s"${w.upper} in DISPLAY", w.line)
    case _ => ()

  private def move(): Move =
    val line = token.line
    advance()
    val sender = moveSender()
    if !isWord("TO") then unsupported(s"MOVE with ${describe(token)} where TO is expected", token.line)
    advance()
    val receivers = ArrayBuffer[DataReference]()
    var more = true
    while more do
      token match
        case w: Token.Word if !DataNames.isReserved(w.upper) =>
          val receiver = items.reference(w)
          checkMove(sender, items(receiver), w.line)
          receivers += receiver
        case _ => more = false
    if receivers.isEmpty then unsupported(s"${describe(token)} as receiver of MOVE", token.line)
    Move(sender, receivers.asJava, line)

  private def moveSender(): Sender = token match
    case l: Token.Literal =>
      advance()
      AlphanumericLiteral(l.value)
    case n: Token.Number =>
      advance()
      n.value
    case w: Token.Word if Vocabulary.supportedFigurative(w.upper).nonEmpty =>
      advance()
      Vocabulary.supportedFigurative(w.upper).get
    case w: Token.Word if w.upper == "ALL" => unsupported("ALL literal in MOVE", w.line)
    case w: Token.Word if w.upper == "CORRESPONDING" || w.upper == "CORR" =>
      unsupported("MOVE CORRESPONDING", w.line)
    case w: Token.Word if Vocabulary.figurativeConstants(w.upper) =>
      unsupported(s"figurative constant ${w.upper} in MOVE", w.line)
    case w: Token.Word if !DataNames.isReserved(w.upper) => items.reference(w)
    case t                                               => unsupported(s"${describe(t)} as sender of MOVE", t.line)

  /** Rejects the pairings GnuCOBOL does not compile. `line` is where the receiver stands. */
  private def checkMove(sender: Sender, receiver: DataItem, line: Int): Unit =
    val scale = sender match
      case n: NumericLiteral => n.scale
      case r: DataReference =>
        items(r).`type` match
          case n: NumericType      => n.scale
          case _: AlphanumericType => 0
      case _: (AlphanumericLiteral | FigurativeConstant) => 0
    receiver.`type` match
      case _: NumericType if sender == FigurativeConstant.SPACE =>
        unsupported(s"MOVE of SPACE to numeric item ${receiver.name}", line)
      case _: AlphanumericType if scale > 0 =>
        unsupported(s"MOVE of a number with decimal places to alphanumeric item ${receiver.name}", line)
      case _ => ()

  private def continueStatement(): Continue =
    val line = token.line
    advance()
    Continue(line)

  private def stopRun(): StopRun =
    val line = token.line
    advance()
    token match
      case w: Token.Word if w.upper == "RUN" => advance()
      case t: (Token.Literal | Token.Number) => unsupported("STOP with a literal", t.line)
      case t                                 => unsupported("STOP without RUN", t.line)
    token match
      case w: Token.Word if Set("WITH", "RETURNING", "GIVING")(w.upper) =>
        unsupported(s"STOP RUN ${w.upper}", w.line)
      case _ => ()
    StopRun(line)

private[frontend] object Parser:
  /** How deep statements can be nested, in IF and in SIZE ERROR phrases together. GnuCOBOL goes further than that. */
  private val MaxDepth = 100

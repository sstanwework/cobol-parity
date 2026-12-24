package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.*

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * The paragraphs and sections of a program, and the names that stand for them in statements:
 *
 * {{{
 * section header   = name SECTION .
 * paragraph header = name .
 * reference        = name [{OF | IN} name]
 * }}}
 *
 * A statement can name a paragraph further down. So [[reference]] returns a number that counts the references, and
 * [[resolve]] replaces it when all headers are known.
 *
 * docs/semantics-notes.md says which paragraph a name means if several have it.
 */
private[frontend] final class Procedures(tokens: Tokens, items: Items):
  import Procedures.*
  import tokens.*

  private val headers = ArrayBuffer[Header]()
  private val references = ArrayBuffer[Reference]()
  /** The section that is being read, or nothing in front of the first one. */
  private var section = Option.empty[String]

  /** Whether a header comes next. It must start a sentence. */
  def startsHeader: Boolean = name(0).nonEmpty && (isPeriod(1) || isWord("SECTION", 1))

  private def isPeriod(distance: Int): Boolean = peek(distance) match
    case _: Token.Period => true
    case _               => false

  /** Reads a header with its period. */
  def header(): Header =
    val isSection = isWord("SECTION", 1)
    val header = Header(name(0).get, isSection, if isSection then None else section, token.line)
    rejectName(header)
    headers += header
    advance()
    if isSection then
      section = Some(header.name)
      advance()
      token match
        case n: Token.Number => unsupported("segment number of a section", n.line)
        case _               => expectPeriod("section header without a period")
    else advance()
    header

  private def rejectName(header: Header): Unit =
    val name = header.name
    val kind = if header.isSection then "section" else "paragraph"
    def reject(problem: String) = unsupported(s"$kind $problem", header.line)
    if name.length > DataNames.MaxLength then reject(s"name longer than ${DataNames.MaxLength} characters")
    if items.isDefined(name) then reject(s"$name with the name of a data item")
    if headers.exists(other => other.name == name && other.isSection) then reject(s"$name with the name of a section")
    if header.isSection && headers.exists(_.name == name) then reject(s"$name with the name of a paragraph")

  /** Whether the name of a paragraph or section comes next. */
  def startsReference: Boolean = name(0).nonEmpty

  /** Reads a name with its qualifier. */
  def reference(): ProcedureReference =
    val line = token.line
    val used = name(0).getOrElse(unsupported(s"${describe(token)} as the name of a paragraph", line))
    advance()
    val qualifier =
      if !isWord("OF") && !isWord("IN") then None
      else
        advance()
        val of = name(0).getOrElse(unsupported(s"${describe(token)} as the name of a section", token.line))
        // GnuCOBOL wants two numbers here or none.
        if isNumber(used) != isNumber(of) then
          unsupported(s"paragraph $used OF $of, where only one of the names is a number", line)
        advance()
        Some(of)
    references += Reference(used, qualifier, section, line)
    ProcedureReference(references.size - 1)

  private def isNumber(name: String): Boolean = name.forall(_.isDigit)

  /** The name that a token stands for, in capitals. Digits alone can be one too, and a zero in front of them counts. */
  private def name(distance: Int): Option[String] = peek(distance) match
    case w: Token.Word if !isReserved(w.upper) => Some(w.upper)
    case Token.Number(number, _) if number.sign == NumericLiteral.Sign.NONE && number.scale == 0 => Some(number.digits)
    case _ => None

  /**
   * Puts the right paragraphs and sections into statements that [[reference]] has helped to read. Names that are wrong
   * are rejected here, the first one in the source first.
   */
  def resolve(statements: List[List[Statement]]): List[List[Statement]] =
    val found = references.map(find).toVector
    val targets = Targets(reference => ProcedureReference(found(reference.index)))
    statements.map(targets.of)

  /** The position of the paragraph or section that a name means. */
  private def find(reference: Reference): Int =
    val named = headers.indices.filter(headers(_).name == reference.name)
    val candidates = reference.qualifier match
      case Some(qualifier) =>
        if !headers.exists(h => h.isSection && h.name == qualifier) then
          unsupported(s"undefined section $qualifier", reference.line)
        named.filter(headers(_).section.contains(qualifier))
      case None =>
        val own = named.filter(i => !headers(i).isSection && headers(i).section == reference.from)
        if own.nonEmpty then own else named
    val text = reference.name + reference.qualifier.fold("")(" OF " + _)
    if candidates.isEmpty then unsupported(s"undefined paragraph $text", reference.line)
    if candidates.size > 1 then unsupported(s"paragraph $text, which is there more than once", reference.line)
    candidates.head

private[frontend] object Procedures:
  /** @param section the name of the section a paragraph is in, or nothing in front of the first one */
  final case class Header(name: String, isSection: Boolean, section: Option[String], line: Int)

  /** @param from the section in which the name is used */
  private case class Reference(name: String, qualifier: Option[String], from: Option[String], line: Int)

  /** Whether GnuCOBOL refuses a word in capitals as the name of a paragraph or section. */
  def isReserved(upper: String): Boolean = DataNames.isReserved(upper) || mnemonics(upper)

  /** Names of devices. They can name a data item. */
  private val mnemonics = Set(
    "CONSOLE", "FORMFEED", "STDERR", "STDIN", "STDOUT", "SYSERR", "SYSIN", "SYSIPT", "SYSLIST", "SYSLST", "SYSOUT",
  )

/** Replaces the references to paragraphs and sections in statements. */
private final class Targets(replaced: ProcedureReference => ProcedureReference):
  def of(statements: List[Statement]): List[Statement] = statements.map(of)

  private def of(statements: java.util.List[Statement]): java.util.List[Statement] =
    of(statements.asScala.toList).asJava

  private def of(statement: Statement): Statement = statement match
    case g: GoTo          => GoTo(replaced(g.target), g.line)
    case g: GoToDepending => GoToDepending(g.targets.asScala.map(replaced).asJava, g.number, g.line)
    case p: Perform       => Perform(replaced(p.first), replaced(p.last), p.loop, p.line)
    case p: InlinePerform => InlinePerform(of(p.statements), p.loop, p.line)
    case c: Choice =>
      val branches = c.branches.asScala.map(b => Branch(b.condition, of(b.statements), b.goesOn))
      Choice(branches.asJava, of(c.otherwise), c.line)
    case u: Update  => Update(u.operator, u.operand, u.receivers, of(u.phrases), u.line)
    case c: Compute => Compute(c.expression, c.receivers, of(c.phrases), c.line)
    case d: DivideWithRemainder =>
      DivideWithRemainder(d.dividend, d.divisor, d.quotient, d.remainder, of(d.phrases), d.line)
    case _: (Display | Move | Initialize | Exit | Continue | StopRun) => statement

  private def of(phrases: SizeErrorPhrases): SizeErrorPhrases =
    SizeErrorPhrases(of(phrases.onSizeError), of(phrases.notOnSizeError))

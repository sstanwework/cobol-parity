package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.*

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

/**
 * The data items and condition names of a program, and the names that stand for them in statements:
 *
 * {{{
 * name      = word {{OF | IN} word}... [(index [index]...)] [(index : [index])]
 * index     = integer | identifier [{+ | -} integer]
 * identifier = name without a reference modification
 * }}}
 *
 * Each word behind OF or IN names a group that the item lies in, and each lies further out than the one in front. As
 * in GnuCOBOL, a name must fit exactly one item or condition name, and none is preferred because it fits more closely.
 * The name of a condition is qualified by that of its item first.
 *
 * An item in tables has one subscript for each, from the outermost one. A reference modification behind it takes a
 * part of the item as text. The parentheses of both stand directly behind the name, and behind each other. GnuCOBOL
 * takes a space there too, and other arithmetic inside, but neither belongs to the subset. ADR-0008 says how the
 * subscripts and the parts are read.
 */
private[frontend] final class Items(tokens: Tokens, declarations: Declarations):
  import Items.*
  import tokens.*

  /** Each item at level 01 or 77 with the number of its record. One that redefines another shares its record. */
  val roots: List[(DataItem, Int)] =
    declarations.records.scanLeft((Option.empty[DataItem], -1)) { case ((_, record), root) =>
      (Some(root), if root.redefines then record else record + 1)
    }.collect { case (Some(root), record) => (root, record) }

  private val declared: List[Declared] = roots.flatMap((root, record) => walk(root, Nil, Nil, record))

  private val byName: Map[String, Declared] = declared.map(item => item.fullName -> item).toMap

  /** Everything a word can stand for, under the word. */
  private val candidates: Map[String, List[Candidate]] =
    val items = declared.map(item => Candidate(item.item.name, item.around, item, Named.Data(item.reference)))
    val conditions = declarations.conditionNames.map: condition =>
      val item = byName(condition.item.name)
      Candidate(condition.name, item.item.name :: item.around, item, Named.Condition(condition, condition.item))
    (items ++ conditions).groupBy(_.name)

  /** The items at level 01 and 77, with the items below them. */
  def records: List[DataItem] = declarations.records

  /** The item with this full name. */
  def apply(reference: DataReference): DataItem = byName(reference.name).item

  /** What a reference stands for: the type of its item, or text for a reference modification. */
  def typeOf(reference: DataReference): DataType =
    if reference.part.isEmpty then this(reference).`type`
    else AlphanumericType(fixedLength(reference).getOrElse(this(reference).`type`.length))

  /** How long a reference is, if that is known before the program runs: not if an item sets a part's length. */
  def fixedLength(reference: DataReference): Option[Int] = reference.part.toScala match
    case None => Some(this(reference).`type`.length)
    case Some(part) =>
      (part.start, part.length.toScala) match
        case (_, Some(length: Index.Literal)) => Some(length.value)
        case (start: Index.Literal, None)     => Some(this(reference).`type`.length - start.value + 1)
        case _                                => None

  /** Which record an item lies in, counted from 0 in source order. Items that redefine a record lie in it too. */
  def recordOf(reference: DataReference): Int = byName(reference.name).record

  /** Where a reference lies, if that is known before the program runs: all its subscripts and its part are literals. */
  def fixedPlace(reference: DataReference): Option[Place] =
    val found = byName(reference.name)
    val literals = reference.subscripts.asScala.toList.collect { case literal: Index.Literal => literal.value }
    val length = fixedLength(reference)
    val start = reference.part.toScala.map(_.start) match
      case None                         => Some(1)
      case Some(start: Index.Literal)   => Some(start.value)
      case Some(_: (Index.Item | Index.Sum)) => None
    if literals.size < reference.subscripts.size || length.isEmpty || start.isEmpty then None
    else
      val occurrences = found.tables.zip(literals).map((table, subscript) => (subscript - 1L) * table.`type`.length)
      Some(Place(found.record, found.item.offset + occurrences.sum + start.get - 1, typeOf(reference)))

  /** Every item with a name, in source order. */
  def all: List[DataItem] = declared.map(_.item)

  /** The full name of each item with a name, in source order. */
  def references: List[DataReference] = declared.map(_.reference)

  /** Whether an item or a condition has this name, in capitals, alone or among others. */
  def isDefined(name: String): Boolean = candidates.contains(name)

  /** Reads a name with what qualifies it, its subscripts and its reference modification, and finds its meaning. */
  def named(w: Token.Word): Named =
    advance()
    var written = w.text
    val qualifiers = ArrayBuffer[String]()
    while isWord("OF") || isWord("IN") do
      val keyword = token.asInstanceOf[Token.Word].upper
      advance()
      token match
        case q: Token.Word =>
          written += s" $keyword ${q.text}"
          qualifiers += q.upper
          advance()
        case t => unsupported(s"$keyword followed by ${describe(t)}", t.line)
    val found = candidates.getOrElse(w.upper, Nil).filter(c => fits(qualifiers.toList, c.around)) match
      case List(found) => found
      case Nil         => unsupported(s"undefined data name $written", w.line)
      case _           => unsupported(s"ambiguous data name $written", w.line)
    val subscripts = if opensDirectly && !partAhead then this.subscripts(found.item, written) else Nil
    checkCount(found.item, subscripts, written, w.line)
    found.named match
      case Named.Data(item) =>
        val part = if opensDirectly then Some(referenceModification(found.item, written)) else None
        Named.Data(DataReference(item.name, subscripts.asJava, part.toJava))
      case Named.Condition(condition, item) =>
        if opensDirectly then unsupported(s"parenthesis behind condition name $written", token.line)
        Named.Condition(condition, DataReference(item.name, subscripts.asJava, java.util.Optional.empty))

  /** Reads the name of a data item that a statement uses. */
  def reference(w: Token.Word): DataReference = named(w) match
    case Named.Data(item)              => item
    case Named.Condition(condition, _) => unsupported(s"condition name ${condition.name} as a data name", w.line)

  /** Reads the name of a numeric item. `role` says what it is used for, in case it is not numeric. */
  def numericReference(w: Token.Word, role: String): DataReference =
    val item = reference(w)
    if item.part.isPresent then unsupported(s"reference modification of ${item.name} as $role", w.line)
    this(item).`type` match
      case _: NumericType => item
      case _: AlphanumericType => unsupported(s"alphanumeric item ${item.name} as $role", w.line)
      case _: GroupType        => unsupported(s"group item ${item.name} as $role", w.line)

  /** Whether a parenthesis opens directly behind the token in front of it, as those of a reference do. */
  private def opensDirectly: Boolean =
    val behindPrevious = previous match
      case w: Token.Word   => !w.spaceBehind
      case s: Token.Symbol => !s.spaceBehind
      case _               => false
    isSymbol("(") && behindPrevious

  /** Whether the parentheses that open here hold a reference modification: a colon at their own level. */
  private def partAhead: Boolean =
    var depth = 0
    var distance = 0
    var found: Option[Boolean] = None
    while found.isEmpty do
      peek(distance) match
        case s: Token.Symbol if s.text == "(" => depth += 1
        case s: Token.Symbol if s.text == ")" =>
          depth -= 1
          if depth == 0 then found = Some(false)
        case s: Token.Symbol if s.text == ":" && depth == 1 => found = Some(true)
        case _: (Token.Period | Token.End)                  => found = Some(false)
        case _                                              => ()
      distance += 1
    found.get

  /** Reads the subscripts in the parentheses that open here. A literal must lie in its table, as GnuCOBOL checks. */
  private def subscripts(item: Declared, written: String): List[Index] =
    advance()
    val read = ArrayBuffer[Index]()
    while !isSymbol(")") do
      val most = item.tables.lift(read.size).map(_.occurs.getAsInt).getOrElse(Int.MaxValue)
      read += index(Role("subscript", written), most)
    advance()
    read.toList

  private def checkCount(item: Declared, subscripts: List[Index], written: String, line: Int): Unit =
    val tables = item.tables.size
    if subscripts.size != tables then
      if subscripts.isEmpty then unsupported(s"table element $written without subscripts", line)
      else if tables == 0 then unsupported(s"subscripts for $written, which lies in no table", line)
      else
        val many = counted(subscripts.size, "subscript")
        val construct = s"$many for $written, which lies in ${counted(tables, "table")}"
        unsupported(construct, line)

  /** Reads `(start:length)`. Literals must lie in the item, as GnuCOBOL checks, and a literal length cannot be 0. */
  private def referenceModification(item: Declared, written: String): ReferenceModification =
    advance()
    val size = item.item.`type`.length
    val of = s"a reference modification of $written"
    val start = index(Role("start", of), size)
    if !isSymbol(":") then unsupported(s"${describe(token)} where : is expected in $of", token.line)
    advance()
    val length =
      if isSymbol(")") then None
      else
        val most = start match
          case literal: Index.Literal => size - literal.value + 1
          case _                      => size
        Some(index(Role("length", of), most))
    if !isSymbol(")") then unsupported(s"${describe(token)} where ) is expected in $of", token.line)
    advance()
    ReferenceModification(start, length.toJava)

  /** Reads one of the four forms of a subscript, start or length. A literal lies from 1 to `most`. */
  private def index(role: Role, most: Int): Index = token match
    case n: Token.Number =>
      advance()
      if n.value.scale > 0 then unsupported(s"literal with decimal places as $role", n.line)
      val value = BigInt(n.value.digits) * (if n.value.sign == NumericLiteral.Sign.MINUS then -1 else 1)
      if value < 1 || value > most then unsupported(s"${role.what} $value of ${role.of} outside 1 to $most", n.line)
      Index.Literal(value.toInt)
    case w: Token.Word if !DataNames.isReserved(w.upper) =>
      val item = reference(w)
      if item.part.isPresent then unsupported(s"reference modification of ${item.name} as $role", w.line)
      this(item).`type` match
        case n: NumericType if n.scale > 0 => unsupported(s"item ${item.name} with decimal places as $role", w.line)
        case _: NumericType                => ()
        case _: AlphanumericType           => unsupported(s"alphanumeric item ${item.name} as $role", w.line)
        case _: GroupType                  => unsupported(s"group item ${item.name} as $role", w.line)
      if isSymbol("+") || isSymbol("-") then
        val sign = token.asInstanceOf[Token.Symbol].text
        advance()
        token match
          case n: Token.Number if n.value.sign == NumericLiteral.Sign.NONE && n.value.scale == 0 =>
            advance()
            val value = BigInt(n.value.digits)
            if value > Int.MaxValue then unsupported(s"literal $value behind $sign in $role", n.line)
            Index.Sum(item, if sign == "-" then -value.toInt else value.toInt)
          case t => unsupported(s"${describe(t)} behind $sign in $role", t.line)
      else Index.Item(item)
    case t => unsupported(s"${describe(t)} as $role", t.line)

private[frontend] object Items:
  /** The bytes of a reference: from `offset` in a record, as many as its type is long. */
  final case class Place(record: Int, offset: Long, dataType: DataType):
    def overlaps(other: Place): Boolean =
      record == other.record && dataType.length > 0 && other.dataType.length > 0 &&
        offset < other.offset + other.dataType.length && other.offset < offset + dataType.length

    /** Whether both are the same item, as far as a MOVE goes: the same first byte and the same type. */
    def isSameAs(other: Place): Boolean = record == other.record && offset == other.offset && dataType == other.dataType

    def isNumber: Boolean = dataType.isInstanceOf[NumericType]

  /**
   * An item with a name.
   *
   * @param around the names of the groups it lies in, from the nearest one out, without FILLER
   * @param tables the items with OCCURS that it lies in, its own included, from the outermost one
   * @param record the record it lies in
   */
  private final case class Declared(item: DataItem, around: List[String], tables: List[DataItem], record: Int):
    val fullName: String = (item.name :: around).mkString(" OF ")
    val reference: DataReference = DataReference(fullName)

  /** What a word can stand for, the names that can qualify it there, and the item it is or belongs to. */
  private final case class Candidate(name: String, around: List[String], item: Declared, named: Named)

  /** What a subscript, start or length is, and of what, for diagnostics. */
  private final case class Role(what: String, of: String):
    override def toString: String = s"$what of $of"

  private def walk(item: DataItem, around: List[String], tables: List[DataItem], record: Int): List[Declared] =
    val inside = if item.occurs.isPresent then tables :+ item else tables
    val named = item.name != DataItem.FILLER
    val below = if named then item.name :: around else around
    val here = if named then List(Declared(item, around, inside, record)) else Nil
    here ++ item.items.asScala.toList.flatMap(walk(_, below, inside, record))

  /** Whether each qualifier names one of the groups, each further out than the one in front. */
  private def fits(qualifiers: List[String], around: List[String]): Boolean = qualifiers match
    case Nil => true
    case qualifier :: rest =>
      around.dropWhile(_ != qualifier) match
        case _ :: further => fits(rest, further)
        case Nil          => false

  private def counted(count: Int, noun: String): String = if count == 1 then s"1 $noun" else s"$count ${noun}s"

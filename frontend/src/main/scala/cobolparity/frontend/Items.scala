package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{AlphanumericType, DataItem, DataReference, DataType, GroupType, NumericType}

import scala.collection.mutable.ArrayBuffer
import scala.jdk.CollectionConverters.*

/**
 * The data items and condition names of a program, and the names that stand for them in statements:
 *
 * {{{
 * name = word {{OF | IN} word}...
 * }}}
 *
 * Each word behind OF or IN names a group that the item lies in, and each lies further out than the one in front. As
 * in GnuCOBOL, a name must fit exactly one item or condition name, and none is preferred because it fits more closely.
 * The name of a condition is qualified by that of its item first.
 */
private[frontend] final class Items(tokens: Tokens, declarations: Declarations):
  import Items.*
  import tokens.*

  /** Each item at level 01 or 77 with the number of its record. One that redefines another shares its record. */
  val roots: List[(DataItem, Int)] =
    declarations.records.scanLeft((Option.empty[DataItem], -1)) { case ((_, record), root) =>
      (Some(root), if root.redefines then record else record + 1)
    }.collect { case (Some(root), record) => (root, record) }

  private val declared: List[Declared] = roots.flatMap((root, record) => walk(root, Nil, 0, record))

  private val byName: Map[String, Declared] = declared.map(item => item.fullName -> item).toMap

  /** Everything a word can stand for, under the word. */
  private val candidates: Map[String, List[Candidate]] =
    val items = declared.map(item => Candidate(item.item.name, item.around, item.tables, Named.Data(item.reference)))
    val conditions = declarations.conditionNames.map: condition =>
      val item = byName(condition.item.name)
      Candidate(condition.name, item.item.name :: item.around, item.tables, Named.Condition(condition, condition.item))
    (items ++ conditions).groupBy(_.name)

  /** The items at level 01 and 77, with the items below them. */
  def records: List[DataItem] = declarations.records

  /** The item with this full name. */
  def apply(reference: DataReference): DataItem = byName(reference.name).item

  /** Which record an item lies in, counted from 0 in source order. Items that redefine a record lie in it too. */
  def recordOf(reference: DataReference): Int = byName(reference.name).record

  /** Where a reference lies, if that is known before the program runs. */
  def fixedPlace(reference: DataReference): Option[Place] =
    val found = byName(reference.name)
    Some(Place(found.record, found.item.offset, found.item.`type`))

  /** Every item with a name, in source order. */
  def all: List[DataItem] = declared.map(_.item)

  /** The full name of each item with a name, in source order. */
  def references: List[DataReference] = declared.map(_.reference)

  /** Whether an item or a condition has this name, in capitals, alone or among others. */
  def isDefined(name: String): Boolean = candidates.contains(name)

  /** Reads a name with what qualifies it, and finds what it stands for. */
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
    candidates.getOrElse(w.upper, Nil).filter(c => fits(qualifiers.toList, c.around)) match
      case List(found) =>
        if found.tables > 0 then unsupported(s"table element $written without subscripts", w.line)
        found.named
      case Nil => unsupported(s"undefined data name $written", w.line)
      case _   => unsupported(s"ambiguous data name $written", w.line)

  /** Reads the name of a data item that a statement uses. */
  def reference(w: Token.Word): DataReference = named(w) match
    case Named.Data(item)              => item
    case Named.Condition(condition, _) => unsupported(s"condition name ${condition.name} as a data name", w.line)

  /** Reads the name of a numeric item. `role` says what it is used for, in case it is not numeric. */
  def numericReference(w: Token.Word, role: String): DataReference =
    val item = reference(w)
    this(item).`type` match
      case _: NumericType => item
      case _: AlphanumericType => unsupported(s"alphanumeric item ${item.name} as $role", w.line)
      case _: GroupType        => unsupported(s"group item ${item.name} as $role", w.line)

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
   * @param tables how many tables it lies in, its own included
   * @param record the record it lies in
   */
  private final case class Declared(item: DataItem, around: List[String], tables: Int, record: Int):
    val fullName: String = (item.name :: around).mkString(" OF ")
    val reference: DataReference = DataReference(fullName)

  /** What a word can stand for, and the names that can qualify it there. */
  private final case class Candidate(name: String, around: List[String], tables: Int, named: Named)

  private def walk(item: DataItem, around: List[String], tables: Int, record: Int): List[Declared] =
    val inside = tables + (if item.occurs.isPresent then 1 else 0)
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

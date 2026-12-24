package cobolparity.frontend

import cobolparity.frontend.Token.describe
import cobolparity.ir.{AlphanumericLiteral, AlphanumericType, DataItem, DataReference, DataType, FigurativeConstant, GroupType, InitialValue, NumericLiteral, NumericType}

import java.util.OptionalInt
import scala.collection.mutable
import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

/**
 * Parses the DATA DIVISION:
 *
 * {{{
 * DATA DIVISION.
 * [WORKING-STORAGE SECTION. {entry condition-name...}...]
 *
 * entry  = level [data-name | FILLER] [REDEFINES data-name] clause... .
 * level  = 01 | 77 | 02 to 49
 * clause = PICTURE | PIC [IS] picture-string
 *        | VALUE [IS] value
 *        | [USAGE [IS]] DISPLAY
 *        | OCCURS integer [TIMES]
 *
 * condition-name = 88 name  {VALUE | VALUES} [IS | ARE] {value [{THRU | THROUGH} value]}...
 *                  [[WHEN SET TO] FALSE [IS] value] .
 * value          = literal | SPACE | SPACES | ZERO | ZEROS | ZEROES
 * }}}
 *
 * An entry at level 01 or 77 starts a record. Each entry behind it with a level from 02 to 49 lies in the nearest entry
 * in front of it with a lower level, and its level must be that of the other items there. An entry with items below
 * it is a group and has no PICTURE; every other entry must have one. An entry from level 02 to 49 without a name is a
 * FILLER. The clauses of an entry can stand in any order, each at most once, but REDEFINES must come right behind the
 * name. A level 88 entry belongs to the entry in front of it.
 */
private[frontend] final class DataDivision(tokens: Tokens):
  import DataDivision.*
  import tokens.*

  private val records = mutable.ArrayBuffer[Entry]()
  /** The entry read last, and the groups it lies in. */
  private val open = mutable.Stack[Entry]()

  /** Reads the division, from the word DATA up to the first token that does not belong to it. */
  def parse(): Declarations =
    advance()
    if !isWord("DIVISION") then unsupported(s"DATA followed by ${describe(token)}", token.line)
    advance()
    expectPeriod("DATA DIVISION header without a period")
    if isWord("WORKING-STORAGE") then
      advance()
      if !isWord("SECTION") then unsupported(s"WORKING-STORAGE followed by ${describe(token)}", token.line)
      advance()
      expectPeriod("WORKING-STORAGE SECTION header without a period")
      var more = true
      while more do
        token match
          case n: Token.Number if isConditionName(n) => conditionName(n)
          case n: Token.Number                       => place(entry(n))
          case _                                     => more = false
    token match
      case w: Token.Word if otherSections(w.upper) => unsupported(s"${w.upper} SECTION", w.line)
      case _                                       => Layout(records.toList).declarations

  private def entry(levelToken: Token.Number): Entry =
    val level = checkLevel(levelToken)
    advance()
    val entry = Entry(level, levelToken.value.digits, dataName(level, levelToken.value.digits), levelToken.line)
    if isWord("REDEFINES") then
      advance()
      token match
        case w: Token.Word if !DataNames.isReserved(w.upper) =>
          entry.redefines = Some(w)
          advance()
        case t => unsupported(s"REDEFINES followed by ${describe(t)}", t.line)
    var usage = false
    while !token.isInstanceOf[Token.Period] do
      token match
        case w: Token.Word =>
          w.upper match
            case "PIC" | "PICTURE" =>
              if entry.picture.nonEmpty then unsupported("second PICTURE clause", w.line)
              entry.picture = Some(pictureClause())
            case "VALUE" =>
              if entry.value.nonEmpty then unsupported("second VALUE clause", w.line)
              entry.value = Some(valueClause())
            case "USAGE" | "DISPLAY" =>
              if usage then unsupported("second USAGE clause", w.line)
              usageClause()
              usage = true
            case "OCCURS" =>
              if entry.occurs.nonEmpty then unsupported("second OCCURS clause", w.line)
              entry.occurs = Some(occursClause())
            case "REDEFINES" =>
              if entry.redefines.nonEmpty then unsupported("second REDEFINES clause", w.line)
              unsupported("REDEFINES clause that does not follow the name", w.line)
            case upper => unsupported(otherClause(upper, w), w.line)
        case _: (Token.Number | Token.End) => unsupported("data description without a closing period", previousLine)
        case t                             => unsupported(s"${describe(t)} in a data description", t.line)
    advance()
    entry

  /** Puts an entry into the group it lies in, or starts a record with it. */
  private def place(entry: Entry): Unit =
    if entry.level == 1 || entry.level == 77 then
      open.clear()
      records += entry
    else
      if open.lastOption.exists(_.level == 77) then
        unsupported(s"level ${entry.digits} below an item at level 77", entry.line)
      while open.nonEmpty && open.top.level > entry.level do open.pop()
      if open.nonEmpty && open.top.level == entry.level then open.pop()
      if open.isEmpty then unsupported(s"level ${entry.digits} without an item at level 01 in front", entry.line)
      val group = open.top
      if group.items.headOption.exists(_.level != entry.level) then
        unsupported(s"level ${entry.digits}, which no item in front of it has", entry.line)
      if group.picture.nonEmpty then
        unsupported(s"item ${group.describe} with a PICTURE clause and items below it", group.line)
      group.items += entry
    open.push(entry)

  private def isConditionName(level: Token.Number): Boolean =
    level.value == NumericLiteral(NumericLiteral.Sign.NONE, "88", 0)

  /** Reads a level 88 entry. Its values are checked where they are compared or moved. */
  private def conditionName(level: Token.Number): Unit =
    val item = open.headOption.getOrElse(unsupported("level 88 without an item in front", level.line))
    advance()
    val name = conditionNameName()
    if !isWord("VALUE") && !isWord("VALUES") then
      unsupported(s"condition name $name with ${describe(token)} where VALUE is expected", token.line)
    advance()
    if isWord("IS") || isWord("ARE") then advance()
    val numeric = item.picture.exists(_.isInstanceOf[NumericType])
    val values = mutable.ArrayBuffer(valueRange(item, numeric))
    while startsLiteralValue do values += valueRange(item, numeric)
    val falseValue = Option.when(isWord("WHEN") || isWord("FALSE"))(falseClause())
    expectPeriod(s"${describe(token)} behind the values of condition name $name")
    item.conditionNames += ConditionEntry(name, values.toList, falseValue, level.line)

  private def valueRange(item: Entry, numeric: Boolean): ValueRange =
    val line = token.line
    val value = literalValue()
    if isWord("THRU") || isWord("THROUGH") then
      advance()
      ValueRange(value, Some(literalValue()))
    else if numeric && value == FigurativeConstant.SPACE then
      // GnuCOBOL does not compile this, although it compiles SPACE as one end of a range.
      unsupported(s"VALUE SPACE for numeric item ${item.describe}", line)
    else ValueRange(value, None)

  private def falseClause(): LiteralValue =
    if isWord("WHEN") then
      for word <- Seq("SET", "TO", "FALSE") do
        advance()
        if !isWord(word) then unsupported(s"${describe(token)} where $word is expected", token.line)
    advance()
    skipIs()
    literalValue()

  /** The level as a number, if it is one of an item. */
  private def checkLevel(level: Token.Number): Int =
    val n = level.value
    if n.sign != NumericLiteral.Sign.NONE || n.scale != 0 then
      unsupported("numeric literal where a level number is expected", level.line)
    if n.digits.length > 2 then unsupported(s"level number ${n.digits}", level.line)
    n.digits.toInt match
      case l @ (1 | 77)           => l
      case 66                     => unsupported("level 66 (RENAMES)", level.line)
      case 78                     => unsupported("level 78 (named constant)", level.line)
      case l if l >= 2 && l <= 49 => l
      case _                      => unsupported(s"level number ${n.digits}", level.line)

  /** Reads the name behind the level number, in capitals, or nothing for a FILLER. */
  private def dataName(level: Int, digits: String): Option[String] =
    val record = level == 1 || level == 77
    token match
      case w: Token.Word if w.upper == "FILLER" =>
        // It could not be shown at the end of a run, and nothing can use it.
        if record then unsupported(s"FILLER at level $digits", w.line)
        advance()
        None
      case w: Token.Word if startsClause(w.upper) =>
        if record then unsupported("item without a name", w.line)
        None
      case p: Token.Period =>
        if record then unsupported("item without a name", p.line)
        None
      case w: Token.Word =>
        DataNames.problem(w).foreach(unsupported(_, w.line))
        advance()
        Some(w.upper)
      case t => unsupported(s"${describe(t)} as data name", t.line)

  /** Reads the name of a condition, in capitals. */
  private def conditionNameName(): String = token match
    case w: Token.Word if w.upper == "FILLER"   => unsupported("FILLER item", w.line)
    case w: Token.Word if startsClause(w.upper) => unsupported("item without a name", w.line)
    case w: Token.Word =>
      DataNames.problem(w).foreach(unsupported(_, w.line))
      advance()
      w.upper
    case p: Token.Period => unsupported("item without a name", p.line)
    case t               => unsupported(s"${describe(t)} as data name", t.line)

  private def skipIs(): Unit = if isWord("IS") then advance()

  private def pictureClause(): DataType =
    advance()
    skipIs()
    token match
      case p: Token.Picture =>
        val dataType = Pictures.dataType(p)
        advance()
        dataType
      case t => unsupported("PICTURE without a picture string", t.line)

  private def usageClause(): Unit =
    if isWord("USAGE") then
      advance()
      skipIs()
      if !isWord("DISPLAY") then unsupported(s"USAGE ${describe(token)}", token.line)
    advance()

  /** Reads OCCURS and the count behind it, and returns the count and the line of OCCURS. */
  private def occursClause(): (Int, Int) =
    val line = token.line
    advance()
    val count = token match
      case n: Token.Number if n.value.sign == NumericLiteral.Sign.NONE && n.value.scale == 0 =>
        val digits = n.value.digits.dropWhile(_ == '0')
        if digits.isEmpty then unsupported("OCCURS 0", n.line)
        // Every occurrence takes a byte at least.
        if digits.length > 9 || digits.toInt > MaxSize then unsupported(TooLarge, n.line)
        digits.toInt
      case t => unsupported(s"OCCURS followed by ${describe(t)}", t.line)
    advance()
    if isWord("TO") then unsupported("OCCURS ... TO (table of variable size)", token.line)
    if isWord("TIMES") then advance()
    (count, line)

  /** The value, and the line it stands on. */
  private def valueClause(): (LiteralValue, Int) =
    advance()
    skipIs()
    val line = token.line
    (literalValue(), line)

  private def startsLiteralValue: Boolean = token match
    case _: (Token.Literal | Token.Number) => true
    case w: Token.Word                     => Vocabulary.figurativeConstants(w.upper)
    case _                                 => false

  /** Reads what stands behind VALUE or THRU. */
  private def literalValue(): LiteralValue =
    val line = token.line
    val value: LiteralValue = token match
      case l: Token.Literal => AlphanumericLiteral(l.value)
      case n: Token.Number  => n.value
      case w: Token.Word =>
        Vocabulary.supportedFigurative(w.upper).getOrElse:
          if w.upper == "ALL" then unsupported("ALL literal in VALUE", line)
          if Vocabulary.figurativeConstants(w.upper) then
            unsupported(s"figurative constant ${w.upper} in VALUE", line)
          unsupported(s"VALUE followed by ${w.upper}", line)
      case t => unsupported(s"VALUE followed by ${describe(t)}", line)
    advance()
    value

  private def otherClause(upper: String, word: Token.Word): String =
    if Vocabulary.divisions(upper) then "data description without a closing period"
    else if upper == "IS" then s"IS ${describe(peek())} in a data description"
    else if isOtherUsage(upper) then s"USAGE $upper"
    else if otherTablePhrases.contains(upper) then otherTablePhrases(upper)
    else if DataNames.isReserved(upper) then s"$upper clause"
    else s"unknown word ${word.text} in a data description"

private[frontend] object DataDivision:
  /**
   * How many bytes WORKING-STORAGE can take. GnuCOBOL goes further, but the items live in memory, so
   * there has to be a limit, and one that is reported beats running out of memory.
   */
  val MaxSize: Int = 16 * 1024 * 1024

  val TooLarge: String = s"WORKING-STORAGE larger than $MaxSize bytes"

  /** How many tables an item can lie in, its own included. GnuCOBOL does not compile more. */
  val MaxTables = 16

  private val otherSections: Set[String] =
    Set("FILE", "LOCAL-STORAGE", "LINKAGE", "SCREEN", "REPORT", "COMMUNICATION")

  private val otherTablePhrases: Map[String, String] = Map(
    "DEPENDING" -> "OCCURS DEPENDING ON",
    "INDEXED" -> "INDEXED BY",
    "ASCENDING" -> "KEY phrase of OCCURS",
    "DESCENDING" -> "KEY phrase of OCCURS",
  )

  /** Words that start a clause, so that an item they follow directly has no name. */
  private val startsClause: Set[String] =
    Set("PIC", "PICTURE", "VALUE", "USAGE", "DISPLAY", "OCCURS", "REDEFINES", "SIGN", "BLANK", "JUST", "JUSTIFIED")

  /** Whether a word gives a usage other than DISPLAY. It does so with or without USAGE in front. */
  private def isOtherUsage(upper: String): Boolean =
    Set("BINARY", "PACKED-DECIMAL", "POINTER", "INDEX", "NATIONAL", "COMP")(upper) ||
      upper.startsWith("COMP-") || upper.startsWith("COMPUTATIONAL")

  /** A level 88 entry before it is known what its item is called in full. */
  private final case class ConditionEntry(
      name: String,
      values: List[ValueRange],
      falseValue: Option[LiteralValue],
      line: Int,
  )

  /** An entry as it is written, with the entries below it. */
  private final class Entry(val level: Int, val digits: String, val name: Option[String], val line: Int):
    var picture: Option[DataType] = None
    /** The value, and the line it stands on. */
    var value: Option[(LiteralValue, Int)] = None
    /** The count, and the line of OCCURS. */
    var occurs: Option[(Int, Int)] = None
    var redefines: Option[Token.Word] = None
    val items: mutable.ArrayBuffer[Entry] = mutable.ArrayBuffer()
    val conditionNames: mutable.ArrayBuffer[ConditionEntry] = mutable.ArrayBuffer()

    def describe: String = name.getOrElse(DataItem.FILLER)

  /**
   * Works out where each item lies in its record and checks what can be checked only then: names, REDEFINES, VALUE
   * in groups, and sizes. The entries are visited in source order, so the first problem in the source is reported.
   */
  private final class Layout(records: List[Entry]):
    /** Each full name, with what it names. */
    private val names = mutable.HashSet[String]()
    private val conditions = mutable.ArrayBuffer[ConditionName]()

    def declarations: Declarations =
      val items = mutable.ArrayBuffer[DataItem]()
      val sizes = mutable.ArrayBuffer[Long]()
      for (entry, item) <- siblings(records, None, Nil, 0, None) do
        entry.occurs.foreach((_, line) => unsupported(s"OCCURS at level ${entry.digits}", line))
        if item.redefines then sizes(sizes.size - 1) = sizes.last max size(item)
        else sizes += size(item)
        if sizes.sum > MaxSize then unsupported(TooLarge, entry.line)
        items += item
      Declarations(items.toList, conditions.toList)

    /**
     * Lays out the entries of one group, or the records. Each one follows the one in front of it, except that a
     * REDEFINES starts where the item it redefines starts. Records each start at 0.
     *
     * @param offset where the group starts, or nothing for records
     */
    private def siblings(
        entries: Iterable[Entry],
        offset: Option[Long],
        around: List[String],
        tables: Int,
        valued: Option[Entry],
    ): List[(Entry, DataItem)] =
      val laidOut = mutable.ArrayBuffer[(Entry, DataItem)]()
      var next = offset.getOrElse(0L)
      var original: Option[(Entry, DataItem)] = None
      for entry <- entries do
        val start = entry.redefines match
          case None         => next
          case Some(target) => redefined(entry, target, original, laidOut.toList).offset.toLong
        if start > MaxSize then unsupported(TooLarge, entry.line)
        val item = build(entry, start, around, tables, valued)
        entry.redefines match
          case None =>
            original = Some(entry -> item)
            next = offset.map(_ => start + size(item)).getOrElse(0L)
          case Some(target) =>
            val redefinedSize = size(original.get._2)
            if offset.nonEmpty && size(item) > redefinedSize then
              unsupported(s"REDEFINES of ${target.upper} by a larger item", entry.line)
        laidOut += entry -> item
      laidOut.toList

    /** The item that `entry` redefines: the one in front of it, with nothing between but redefinitions. */
    private def redefined(
        entry: Entry,
        target: Token.Word,
        original: Option[(Entry, DataItem)],
        before: List[(Entry, DataItem)],
    ): DataItem =
      def reject(why: String) = unsupported(s"REDEFINES of ${target.upper}$why", target.line)
      original match
        case Some((e, item)) if e.name.contains(target.upper) =>
          if e.level != entry.level then reject(" at another level")
          if e.occurs.nonEmpty then reject(", which has OCCURS")
          item
        case _ =>
          val named = before.filter(_._1.name.contains(target.upper))
          if named.exists(_._1.redefines.nonEmpty) then reject(", which redefines another item")
          else if named.nonEmpty then reject(", with other items between them")
          else reject(", which is no item in front of it")

    private def build(entry: Entry, offset: Long, around: List[String], tables: Int, valued: Option[Entry]): DataItem =
      val fullName = entry.name.map(name => (name :: around).mkString(" OF "))
      fullName.foreach(name => declare(name, s"second item named ${entry.name.get}", entry.line))
      for condition <- entry.conditionNames do
        val filler = s"condition name ${condition.name} for a FILLER item"
        val item = fullName.getOrElse(unsupported(filler, condition.line))
        declare(s"${condition.name} OF $item", s"second condition name named ${condition.name}", condition.line)
        conditions += ConditionName(condition.name, DataReference(item), condition.values, condition.falseValue)
      val inside = tables + entry.occurs.size
      for (_, line) <- entry.occurs if inside > MaxTables do
        unsupported(s"OCCURS nested more than $MaxTables deep", line)
      for (_, line) <- entry.value; group <- valued do
        unsupported(s"VALUE inside group item ${group.describe}, which has a VALUE", line)
      val occurs = entry.occurs.map((count, _) => OptionalInt.of(count)).getOrElse(OptionalInt.empty())
      val value = entry.value.map[InitialValue](_._1).toJava
      if entry.items.isEmpty then
        val picture = entry.picture.getOrElse:
          unsupported(s"item ${entry.describe} without a PICTURE clause or items below it", entry.line)
        entry.value.foreach((v, line) => checkValue(entry.describe, picture, v, line))
        val item = DataItem(entry.level, entry.describe, picture, occurs, entry.redefines.nonEmpty, value,
          java.util.List.of(), offset.toInt, entry.line)
        if size(item) > MaxSize then unsupported(TooLarge, entry.line)
        item
      else
        val items = siblings(entry.items, Some(offset), entry.name.toList ++ around, inside,
          entry.value.map(_ => entry).orElse(valued)).map(_._2)
        val length = items.map(item => item.offset + size(item)).max - offset
        if length * entry.occurs.map(_._1).getOrElse(1) > MaxSize then unsupported(TooLarge, entry.line)
        entry.value.foreach((v, line) => checkGroupValue(entry.describe, length, v, line))
        DataItem(entry.level, entry.describe, GroupType(length.toInt), occurs, entry.redefines.nonEmpty, value,
          items.asJava, offset.toInt, entry.line)

    private def declare(fullName: String, second: => String, line: Int): Unit =
      if !names.add(fullName) then unsupported(second, line)

  /** How many bytes all occurrences of an item take. */
  private def size(item: DataItem): Long = item.`type`.length.toLong * item.occurs.orElse(1)

  /** Rejects the values that GnuCOBOL does not compile for an item of this type, or that break it. */
  private def checkValue(name: String, dataType: DataType, value: LiteralValue, line: Int): Unit =
    (dataType, value) match
      case (_: NumericType, FigurativeConstant.SPACE) =>
        unsupported(s"VALUE SPACE for numeric item $name", line)
      case (t: NumericType, n: NumericLiteral) if !t.signed && n.sign != NumericLiteral.Sign.NONE =>
        unsupported(s"VALUE with a sign for unsigned item $name", line)
      case (_: AlphanumericType, n: NumericLiteral) if n.scale > 0 =>
        unsupported(s"VALUE with a decimal point for alphanumeric item $name", line)
      case (_, text: AlphanumericLiteral) if overrunsItem(text.value, dataType.length) =>
        unsupported(s"VALUE of one repeated character that is longer than item $name", line)
      case _ => ()

  /** GnuCOBOL warns about a number as the value of a group, and cuts a text that is too long. */
  private def checkGroupValue(name: String, length: Long, value: LiteralValue, line: Int): Unit = value match
    case _: NumericLiteral => unsupported(s"numeric VALUE for group item $name", line)
    case text: AlphanumericLiteral if text.value.length > length =>
      unsupported(s"VALUE longer than group item $name", line)
    case _ => ()

  /**
   * Whether GnuCOBOL writes past the end of the item. It does so for a text of one repeated character,
   * and what it overwrites there decides how the program goes on. So there is no output to match.
   */
  private def overrunsItem(text: String, length: Int): Boolean =
    text.length > length && text.forall(_ == text.head)

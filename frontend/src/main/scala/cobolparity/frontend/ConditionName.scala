package cobolparity.frontend

import cobolparity.ir.{AlphanumericLiteral, DataItem, DataReference, FigurativeConstant, NumericLiteral}

/** What a VALUE clause can have. */
private[frontend] type LiteralValue = NumericLiteral | AlphanumericLiteral | FigurativeConstant

/** One value of a condition name, or all those from `low` to `high`. */
private[frontend] final case class ValueRange(low: LiteralValue, high: Option[LiteralValue])

/**
 * A level 88 entry: a name for the question whether an item has one of these values.
 *
 * @param name the name alone, in capitals
 * @param item the item it belongs to, without subscripts
 * @param falseValue what SET ... TO FALSE puts into the item
 */
private[frontend] final case class ConditionName(
    name: String,
    item: DataReference,
    values: List[ValueRange],
    falseValue: Option[LiteralValue],
)

/**
 * What WORKING-STORAGE declares.
 *
 * @param records the items at level 01 and 77 in source order, each with the items below it
 */
private[frontend] final case class Declarations(records: List[DataItem], conditionNames: List[ConditionName])

/** What a name in a statement stands for. */
private[frontend] enum Named:
  case Data(reference: DataReference)

  /** A condition name, and the item it asks about, with the subscripts of the statement. */
  case Condition(name: ConditionName, item: DataReference)

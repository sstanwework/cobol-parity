package cobolparity.frontend

import cobolparity.frontend.Ir.number
import cobolparity.frontend.Src.*
import cobolparity.ir.*
import org.junit.jupiter.api.Assertions.assertEquals
import org.junit.jupiter.api.Test

import scala.jdk.CollectionConverters.*
import scala.jdk.OptionConverters.*

/** The DATA DIVISION's grammar, and the IR it produces. */
class DataDivisionTest:

  private def items(data: String*): Seq[DataItem] =
    Frontend.compile(withData(data*)("    STOP RUN.")).workingStorage.asScala.toSeq

  private def typeOf(picture: String): DataType = items(s"01  A PIC $picture.").head.dataType

  extension (item: DataItem) private def dataType: DataType = item.`type`

  private def item(name: String, dataType: DataType, value: Option[InitialValue], line: Int, level: Int = 1): DataItem =
    DataItem(level, name, dataType, java.util.OptionalInt.empty, false, value.toJava, java.util.List.of(), 0, line)

  private val x3 = AlphanumericType(3)

  @Test def itemsKeepTheirOrderAndLine(): Unit =
    assertEquals(
      Seq(item("A", x3, None, 5), item("B", NumericType(5, 2, true), Some(number("-1.5")), 7, level = 77)),
      items("01  A PIC X(3).", "", "77  B PIC S9(3)V99 VALUE -1.5."),
    )

  @Test def dataNamesAreKeptInCapitals(): Unit =
    assertEquals(Seq("WS-NAME", "1ST-ITEM"), items("01  Ws-Name PIC X.", "01  1st-item PIC X.").map(_.name))

  @Test def clausesInAnyOrderAndForm(): Unit =
    for
      description <- Seq(
        "01  A PIC X(3) VALUE \"ab\".",
        "01  A VALUE \"ab\" PIC X(3).",
        "1 A PICTURE IS X(3) VALUE IS \"ab\".",
        "77  A USAGE IS DISPLAY PIC IS X(3) VALUE \"ab\".",
        "77  A USAGE DISPLAY VALUE \"ab\" PIC X(3) .",
        "    01  A DISPLAY PIC X(3) VALUE \"ab\".",
        "01  a pic x(3) value \"ab\".",
      )
    do
      val level = if description.strip.startsWith("77") then 77 else 1
      assertEquals(Seq(item("A", x3, Some(AlphanumericLiteral("ab")), 5, level)), items(description))

  @Test def aDescriptionOverSeveralLines(): Unit =
    assertEquals(
      Seq(item("A", x3, Some(FigurativeConstant.SPACE), 5)),
      items("01", "    A", "    PIC", "    IS", "    X(3)", "    VALUE", "    SPACES", "    ."),
    )

  @Test def severalDescriptionsOnOneLine(): Unit =
    assertEquals(Seq("A", "B", "C"), items("01  A PIC X. 01  B PIC X. 77 C PIC 9.").map(_.name))

  @Test def everySpellingOfSpaceAndZero(): Unit =
    val spellings = Map(
      FigurativeConstant.SPACE -> Seq("SPACE", "SPACES", "spaces"),
      FigurativeConstant.ZERO -> Seq("ZERO", "ZEROS", "ZEROES", "Zero"),
    )
    for (constant, words) <- spellings; word <- words do
      assertEquals(Seq(item("A", x3, Some(constant), 5)), items(s"01  A PIC X(3) VALUE $word."))

  @Test def alphanumericPictures(): Unit =
    for (picture, length) <- Seq("X" -> 1, "XXX" -> 3, "X(3)" -> 3, "x(003)" -> 3, "XX(3)X" -> 5, "X(2)X(4)" -> 6) do
      assertEquals(AlphanumericType(length), typeOf(picture), picture)

  @Test def numericPictures(): Unit =
    for
      (picture, expected) <- Seq(
        "9" -> NumericType(1, 0, false),
        "99999" -> NumericType(5, 0, false),
        "9(5)" -> NumericType(5, 0, false),
        "9(2)9(3)" -> NumericType(5, 0, false),
        "S9(5)" -> NumericType(5, 0, true),
        "s99v9" -> NumericType(3, 1, true),
        "9(3)V99" -> NumericType(5, 2, false),
        "S9(3)V9(2)" -> NumericType(5, 2, true),
        "V99" -> NumericType(2, 2, false),
        "SV9" -> NumericType(1, 1, true),
        "9(3)V" -> NumericType(3, 0, false),
        "9(38)" -> NumericType(38, 0, false),
        "S9(19)V9(19)" -> NumericType(38, 19, true),
      )
    do assertEquals(expected, typeOf(picture), picture)

  @Test def divisionAndSectionCanBeEmpty(): Unit =
    val dataOnly = Src((header().take(2) ++ Seq(code("DATA DIVISION."), code("PROCEDURE DIVISION."), code("    STOP RUN.")))*)
    assertEquals(0, Frontend.compile(dataOnly).workingStorage.size)
    assertEquals(Seq(), items())

  @Test def displayOfItemsAndLiterals(): Unit =
    val p = Frontend.compile(withData("01  A PIC X.", "01  N PIC 9.")("    DISPLAY a \"B\" 5 N A", "        NO ADVANCING DISPLAY N."))
    val (a, n) = (DataReference("A"), DataReference("N"))
    assertEquals(
      Ir.statements(
        Display(Seq[Operand](a, AlphanumericLiteral("B"), number("5"), n, a).asJava, false, 8),
        Display(Seq[Operand](n).asJava, true, 9),
      ),
      p.statements,
    )

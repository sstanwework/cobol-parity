package cobolparity.frontend

import cobolparity.ir.{AlphanumericLiteral, Display, NumericLiteral, Operand, Statement, StopRun}

import java.nio.charset.StandardCharsets.ISO_8859_1
import scala.jdk.CollectionConverters.*

/** Builds fixed-format source for tests, one physical line per argument. */
object Src:
  /** Joins lines with LF, ending with LF, as bytes. */
  def apply(lines: String*): Array[Byte] = lines.map(_ + "\n").mkString.getBytes(ISO_8859_1)

  /** A code line: blank sequence area and indicator, then `text` from column 8. */
  def code(text: String): String = "       " + text

  /** A line with `indicator` in column 7, then `text` from column 8. */
  def ind(indicator: Char, text: String): String = "      " + indicator + text

  /** A code line padded with spaces so that it ends exactly at column 72. */
  def toColumn72(text: String): String =
    require(text.length <= 65, s"text longer than columns 8-72: ${text.length}")
    code(text + " " * (65 - text.length))

  /** The three header lines of a program named `name`. */
  def header(name: String = "M0-TEST"): Seq[String] =
    Seq(code("IDENTIFICATION DIVISION."), code(s"PROGRAM-ID. $name."), code("PROCEDURE DIVISION."))

  /** A complete program: the header, then `body` lines. Body lines start at source line 4. */
  def program(body: String*): Array[Byte] = apply((header() ++ body)*)

  /**
   * A program with `data` in its WORKING-STORAGE SECTION, starting at source line 5, then `body` in its
   * PROCEDURE DIVISION.
   */
  def withData(data: String*)(body: String*): Array[Byte] =
    val front = Seq("IDENTIFICATION DIVISION.", "PROGRAM-ID. M1-TEST.", "DATA DIVISION.", "WORKING-STORAGE SECTION.")
    apply((front ++ data ++ Seq("PROCEDURE DIVISION.") ++ body).map(code)*)

/** Builds expected IR. */
object Ir:
  def display(line: Int, advancing: Boolean, values: String*): Display =
    Display(values.map[Operand](AlphanumericLiteral(_)).asJava, advancing, line)

  def displayNumber(line: Int, sources: String*): Display =
    Display(sources.map[Operand](number).asJava, true, line)

  /** The numeric literal written as `source`. */
  def number(source: String): NumericLiteral =
    val sign = source.head match
      case '+' => NumericLiteral.Sign.PLUS
      case '-' => NumericLiteral.Sign.MINUS
      case _   => NumericLiteral.Sign.NONE
    val scale = if source.contains('.') then source.length - source.indexOf('.') - 1 else 0
    NumericLiteral(sign, source.filter(_.isDigit), scale)

  def stopRun(line: Int): StopRun = StopRun(line)

  def statements(s: Statement*): java.util.List[Statement] = s.asJava

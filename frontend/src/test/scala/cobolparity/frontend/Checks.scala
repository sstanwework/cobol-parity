package cobolparity.frontend

import cobolparity.ir.Statement
import org.junit.jupiter.api.Assertions.{assertEquals, assertThrows}

/** Assertions on what the front end makes of a source. */
trait Checks:
  def assertRejected(source: Array[Byte], construct: String, line: Int): Unit =
    val e = assertThrows(
      classOf[UnsupportedFeatureException],
      () => { Frontend.compile(source); () },
    )
    assertEquals(UnsupportedFeature(construct, line), e.diagnostic)

  /** For a construct that was rejected until a probe showed what GnuCOBOL makes of it. */
  def assertAccepted(source: Array[Byte], statements: Statement*): Unit =
    assertEquals(Ir.statements(statements*), Frontend.compile(source).statements)

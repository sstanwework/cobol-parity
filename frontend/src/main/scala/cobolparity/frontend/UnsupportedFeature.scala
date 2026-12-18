package cobolparity.frontend

/**
 * A construct outside the supported subset.
 *
 * @param construct what was found, named as a COBOL programmer would name it
 * @param line      the 1-based physical source line where it appears
 */
final case class UnsupportedFeature(construct: String, line: Int):
  def message: String = s"line $line: unsupported: $construct"

/** Thrown at compile time when the source contains a construct outside the subset. */
final class UnsupportedFeatureException(val diagnostic: UnsupportedFeature)
    extends RuntimeException(diagnostic.message)

private[frontend] def unsupported(construct: String, line: Int): Nothing =
  throw UnsupportedFeatureException(UnsupportedFeature(construct, line))

package trace4cats.http4s.common

import org.http4s.Uri

object Http4sSpanNamer {
  val method: Http4sSpanNamer = _.method.name

  val path: Http4sSpanNamer = req => Uri.decode(req.pathInfo.toString)

  val methodWithPath: Http4sSpanNamer = req => s"${req.method.name} ${Uri.decode(req.pathInfo.toString)}"

  /** Similar to `methodWithPath`, but allows one to reduce the cardinality of the operation name by applying a
    * transformation to each path segment, e.g.:
    * {{{
    *   methodWithPartiallyTransformedPath {
    *     case s if s.toLongOption.isDefined => "{long}"
    *     case s if scala.util.Try(java.util.UUID.fromString(s)).isSuccess => "{uuid}"
    *   }
    * }}}
    *
    * Note that regex matching should generally be preferred over try-catching conversion failures.
    */
  def methodWithPartiallyTransformedPath(transform: PartialFunction[String, String]): Http4sSpanNamer =
    req => {
      val method = req.method.name
      val path = req.pathInfo.segments
        .map(s => transform.applyOrElse(s.decoded(), identity[String]))
        .mkString("/")
      if (path.isEmpty) method else s"$method $path"
    }

  /** Like `methodWithPath`, but replaces each path segment that looks like an identifier with a placeholder, using
    * `PathSegment.identifiers`. For example, `GET /users/123/orders/3f2b...` becomes `GET users/{int}/orders/{uuid}`.
    *
    * To handle more cases, combine the transforms in `PathSegment` with your own and pass the result to
    * `methodWithPartiallyTransformedPath`:
    * {{{
    *   methodWithPartiallyTransformedPath(PathSegment.identifiers.orElse { case s if s.startsWith("sku-") => "{sku}" })
    * }}}
    */
  val methodWithParameterizedPath: Http4sSpanNamer = methodWithPartiallyTransformedPath(PathSegment.identifiers)

  /** Path-segment transforms for `methodWithPartiallyTransformedPath`. */
  object PathSegment {
    private def matching(regex: String, placeholder: String): PartialFunction[String, String] = {
      val pattern = regex.r.pattern
      val transform: PartialFunction[String, String] = { case s if pattern.matcher(s).matches() => placeholder }
      transform
    }

    /** Replaces a segment made only of digits with `{int}`. */
    val integer: PartialFunction[String, String] = matching("""\d+""", "{int}")

    /** Replaces a UUID, in either case, with `{uuid}`. */
    val uuid: PartialFunction[String, String] =
      matching("""(?i)[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}""", "{uuid}")

    /** Replaces a hexadecimal string of 16 characters or more, such as a trace id or a hash, with `{hex}`. */
    val hex: PartialFunction[String, String] = matching("""(?i)[0-9a-f]{16,}""", "{hex}")

    /** Replaces a ULID, in either case, with `{ulid}`. */
    val ulid: PartialFunction[String, String] = matching("""(?i)[0-7][0-9a-hjkmnp-tv-z]{25}""", "{ulid}")

    /** `integer`, `uuid`, `hex` and `ulid`, tried in that order. */
    val identifiers: PartialFunction[String, String] = integer.orElse(uuid).orElse(hex).orElse(ulid)
  }

  /** OpenTelemetry's recommended default for http clients
    *
    * See
    * [[https://opentelemetry.io/docs/reference/specification/metrics/semantic_conventions/http-metrics/#parameterized-attributes]]
    */
  val httpMethod: Http4sSpanNamer = req => s"HTTP ${req.method.name}"

  def spanNameAttrOrElse(fallback: Http4sSpanNamer): Http4sSpanNamer = req =>
    req.attributes.lookup(Http4sAttributes.Keys.SpanName).getOrElse(fallback(req))
}

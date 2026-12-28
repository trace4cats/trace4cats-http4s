package trace4cats.http4s.common

import org.http4s.{Method, Request, Uri}
import org.scalatest.flatspec.AnyFlatSpec

class Http4sSpanNamerSpec extends AnyFlatSpec {
  behavior.of("Http4sSpanNamer.methodWithParameterizedPath")

  private def spanName(path: String) =
    Http4sSpanNamer.methodWithParameterizedPath(Request[AnyK](Method.GET, Uri.unsafeFromString(path)))

  it should "replace integers, UUIDs, hex strings and ULIDs with placeholders" in {
    val path =
      "/users/123/orders/3F2B6C1A-1B2C-4D5E-8F90-ABCDEF012345/traces/4bf92f3577b34da6a3ce929d0e0e4736/events/01ARZ3NDEKTSV4RRFFQ69G5FAV/items"

    assert(spanName(path) == "GET users/{int}/orders/{uuid}/traces/{hex}/events/{ulid}/items")
  }

  it should "keep segments that do not look like identifiers" in {
    assert(spanName("/v1/health/deadbeef") == "GET v1/health/deadbeef")
  }

  it should "allow adding more transforms" in {
    val namer = Http4sSpanNamer.methodWithPartiallyTransformedPath(Http4sSpanNamer.PathSegment.identifiers.orElse {
      case s if s.startsWith("sku-") => "{sku}"
    })

    assert(
      namer(
        Request[AnyK](Method.GET, Uri.unsafeFromString("/products/sku-42/stock/7"))
      ) == "GET products/{sku}/stock/{int}"
    )
  }
}

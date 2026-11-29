package com.fleetlog.util

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.nulls.shouldBeNull
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class DataUrlsTest : DescribeSpec({

	describe("parseBase64DataUrl") {
		it("splits a valid data URL into media type and base64 payload") {
			val parsed = parseBase64DataUrl("data:image/png;base64,aGVsbG8=").shouldNotBeNull()
			parsed.mediaType shouldBe "image/png"
			parsed.base64 shouldBe "aGVsbG8="
		}

		it("lower-cases the media type") {
			parseBase64DataUrl("data:IMAGE/PNG;base64,aGVsbG8=").shouldNotBeNull().mediaType shouldBe "image/png"
		}

		it("accepts a case-insensitive prefix and base64 marker") {
			parseBase64DataUrl("DATA:image/png;BASE64,aGVsbG8=").shouldNotBeNull().mediaType shouldBe "image/png"
		}

		it("returns null for a value that isn't a data URL") {
			parseBase64DataUrl("https://example.com/photo.png").shouldBeNull()
		}

		it("returns null when there is no comma separating the header from the data") {
			parseBase64DataUrl("data:image/png;base64").shouldBeNull()
		}

		it("returns null for a non-base64 data URL") {
			parseBase64DataUrl("data:text/plain,hello").shouldBeNull()
		}

		it("returns null when the media type carries a parameter") {
			parseBase64DataUrl("data:image/png;charset=utf-8;base64,aGVsbG8=").shouldBeNull()
		}
	}

	describe("toBase64DataUrl") {
		it("round-trips through parseBase64DataUrl") {
			val url = toBase64DataUrl("image/jpeg", byteArrayOf(1, 2, 3))
			parseBase64DataUrl(url).shouldNotBeNull().mediaType shouldBe "image/jpeg"
		}
	}

	describe("getDecodedSize") {
		it("computes the exact decoded byte count with padding") {
			parseBase64DataUrl("data:x/y;base64,aGVsbG8=").shouldNotBeNull().getDecodedSize() shouldBe 5L
		}

		it("computes the exact decoded byte count with no padding") {
			parseBase64DataUrl("data:x/y;base64,aGVsbG9v").shouldNotBeNull().getDecodedSize() shouldBe 6L
		}
	}

})

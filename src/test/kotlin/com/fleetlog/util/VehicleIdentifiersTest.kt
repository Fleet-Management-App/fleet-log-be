package com.fleetlog.util

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class VehicleIdentifiersTest : DescribeSpec({

	describe("normalizePlate") {
		it("trims, collapses inner whitespace and upper-cases") {
			normalizePlate("1ab  2345") shouldBe "1AB 2345"
		}

		it("collapses tabs and newlines to a single space") {
			normalizePlate(" 1ab\t2345\n") shouldBe "1AB 2345"
		}
	}

	describe("normalizeVin") {
		it("removes all whitespace and upper-cases") {
			normalizeVin(" wba 12 34\t56") shouldBe "WBA123456"
		}
	}

})

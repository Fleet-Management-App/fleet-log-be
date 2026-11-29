package com.fleetlog.util

import io.kotest.core.spec.style.DescribeSpec
import io.kotest.matchers.shouldBe

class EmailsTest : DescribeSpec({

	describe("normalizeEmail") {
		it("trims surrounding whitespace") {
			normalizeEmail("  user@test.app  ") shouldBe "user@test.app"
		}

		it("lower-cases the e-mail") {
			normalizeEmail("User@Test.APP") shouldBe "user@test.app"
		}

		it("is idempotent") {
			val once = normalizeEmail(" User@Test.APP ")
			normalizeEmail(once) shouldBe once
		}
	}

})

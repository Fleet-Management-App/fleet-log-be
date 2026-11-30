package com.fleetlog.controller

import com.fleetlog.BaseFleetLogBeIntegrationTest
import com.fleetlog.entity.Role
import com.fleetlog.fixtures.Accounts
import com.fleetlog.fixtures.Accounts.uniqueEmail
import io.kotest.matchers.collections.shouldContainExactlyInAnyOrder
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe

class AccountControllerIT : BaseFleetLogBeIntegrationTest({

	describe("GET /api/me") {
		it("lists every membership and marks the token's own organization as active") {
			val orgA = Accounts.createOrganization(name = "Org A")
			val orgB = Accounts.createOrganization(orgA, "Org B")

			val me = Accounts.getMe(orgB)
			me.memberships.map { it.organizationName } shouldContainExactlyInAnyOrder listOf("Org A", "Org B")
			me.activeOrganization.shouldNotBeNull().organizationName shouldBe "Org B"
		}

		it("lists a pending invitation with the inviting organization and inviter") {
			val fleetManager = Accounts.createOrganization(name = "Acme Fleet")
			val email = uniqueEmail()
			Accounts.invite(fleetManager, Role.DRIVER, email)

			val invitation = Accounts.getMe(Accounts.signUp(email)).pendingInvitations.single()
			invitation.organizationName shouldBe "Acme Fleet"
			invitation.roles shouldBe setOf(Role.DRIVER)
			invitation.invitedByName shouldBe "Test User"
		}

		it("doesn't show an invitation addressed to someone else") {
			val fleetManager = Accounts.createOrganization()
			Accounts.invite(fleetManager, Role.DRIVER)

			Accounts.getMe(Accounts.signUp()).pendingInvitations shouldHaveSize 0
		}
	}

})

package com.fleetlog.controller

import com.fleetlog.BaseFleetLogBeIntegrationTest
import com.fleetlog.entity.Role
import com.fleetlog.fixtures.Accounts
import com.fleetlog.fixtures.Accounts.uniqueEmail
import com.fleetlog.fixtures.withBearer
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.nulls.shouldNotBeNull
import io.kotest.matchers.shouldBe
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.hamcrest.Matchers.equalTo
import org.springframework.http.HttpStatus
import java.util.UUID

class InvitationControllerIT : BaseFleetLogBeIntegrationTest({

	describe("POST /api/invitations/{id}/accept") {
		it("adds the membership on top of the ones the person already has and switches to it") {
			val email = uniqueEmail()
			Accounts.createOrganization(Accounts.signUp(email), "Home Org")
			val invitationId = Accounts.invite(Accounts.createOrganization(name = "Inviting Org"), setOf(Role.DRIVER, Role.ACCOUNTANT), email)

			val me = Accounts.getMe(Accounts.accept(Accounts.login(email), invitationId))
			me.memberships.associate { it.organizationName to it.roles } shouldBe mapOf(
				"Home Org" to setOf(Role.FLEET_MANAGER),
				"Inviting Org" to setOf(Role.DRIVER, Role.ACCOUNTANT),
			)
			me.activeOrganization.shouldNotBeNull().organizationName shouldBe "Inviting Org"
			me.pendingInvitations shouldHaveSize 0
		}

		it("returns 404 for an invitation that doesn't exist") {
			Given {
				withBearer(Accounts.signUp())
			} When {
				post("/api/invitations/${UUID.randomUUID()}/accept")
			} Then {
				statusCode(HttpStatus.NOT_FOUND.value())
			}
		}

		it("returns 409 once the invitation was already accepted") {
			val email = uniqueEmail()
			val invitationId = Accounts.invite(Accounts.createOrganization(), Role.DRIVER, email)
			val newcomer = Accounts.signUp(email)
			Accounts.accept(newcomer, invitationId)

			Given {
				withBearer(newcomer)
			} When {
				post("/api/invitations/$invitationId/accept")
			} Then {
				statusCode(HttpStatus.CONFLICT.value())
				body("code", equalTo("INVITATION_NOT_PENDING"))
			}
		}
	}

	describe("POST /api/invitations/{id}/decline") {
		it("declines a pending invitation so it can no longer be accepted") {
			val email = uniqueEmail()
			val invitationId = Accounts.invite(Accounts.createOrganization(), Role.DRIVER, email)
			val invitee = Accounts.signUp(email)

			Accounts.decline(invitee, invitationId).statusCode(HttpStatus.NO_CONTENT.value())

			Given {
				withBearer(invitee)
			} When {
				post("/api/invitations/$invitationId/accept")
			} Then {
				statusCode(HttpStatus.CONFLICT.value())
				body("code", equalTo("INVITATION_NOT_PENDING"))
			}
		}

		it("returns 404 for an invitation addressed to someone else") {
			val invitationId = Accounts.invite(Accounts.createOrganization(), Role.DRIVER)

			Accounts.decline(Accounts.signUp(), invitationId).statusCode(HttpStatus.NOT_FOUND.value())
		}

		it("returns 404 for an invitation that doesn't exist") {
			Accounts.decline(Accounts.signUp(), UUID.randomUUID().toString()).statusCode(HttpStatus.NOT_FOUND.value())
		}

		it("returns 409 for an invitation that was already declined") {
			val email = uniqueEmail()
			val invitationId = Accounts.invite(Accounts.createOrganization(), Role.DRIVER, email)
			val invitee = Accounts.signUp(email)
			Accounts.decline(invitee, invitationId)

			Accounts.decline(invitee, invitationId)
				.statusCode(HttpStatus.CONFLICT.value())
				.body("code", equalTo("INVITATION_NOT_PENDING"))
		}
	}

})

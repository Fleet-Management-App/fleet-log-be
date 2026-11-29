package com.fleetlog.controller

import com.fleetlog.BaseFleetLogBeIntegrationTest
import com.fleetlog.dto.CreateInvitationRequest
import com.fleetlog.dto.InvitationResponse
import com.fleetlog.entity.Role
import com.fleetlog.fixtures.Accounts
import com.fleetlog.fixtures.Accounts.uniqueEmail
import com.fleetlog.fixtures.asRole
import com.fleetlog.fixtures.withBearer
import io.kotest.matchers.collections.shouldHaveSize
import io.kotest.matchers.shouldBe
import io.restassured.module.kotlin.extensions.Extract
import io.restassured.module.kotlin.extensions.Given
import io.restassured.module.kotlin.extensions.Then
import io.restassured.module.kotlin.extensions.When
import org.hamcrest.Matchers.equalTo
import org.springframework.http.HttpStatus

class OrganizationMembersControllerIT : BaseFleetLogBeIntegrationTest({

	describe("GET /api/organization/invitations") {
		it("lists only pending invitations, excluding revoked and accepted ones") {
			val fleetManager = Accounts.createOrganization()
			val pendingEmail = uniqueEmail("pending")
			Accounts.invite(fleetManager, Role.DRIVER, pendingEmail)
			val revokedId = Accounts.invite(fleetManager, Role.DRIVER)
			Given {
				withBearer(fleetManager)
			} When {
				delete("/api/organization/invitations/$revokedId")
			} Then {
				statusCode(HttpStatus.NO_CONTENT.value())
			}
			val acceptedEmail = uniqueEmail("accepted")
			val acceptedId = Accounts.invite(fleetManager, Role.DRIVER, acceptedEmail)
			Accounts.accept(Accounts.signUp(acceptedEmail), acceptedId)

			val invitations = Given {
				withBearer(fleetManager)
			} When {
				get("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.OK.value())
			} Extract {
				`as`(Array<InvitationResponse>::class.java).toList()
			}
			invitations shouldHaveSize 1
			invitations.single().email shouldBe pendingEmail
		}

		it("returns 403 for a Driver") {
			Given {
				asRole(Role.DRIVER)
			} When {
				get("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.FORBIDDEN.value())
			}
		}
	}

	describe("POST /api/organization/invitations") {
		it("returns 403 for a Driver") {
			Given {
				asRole(Role.DRIVER).body(CreateInvitationRequest(uniqueEmail(), setOf(Role.DRIVER)))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.FORBIDDEN.value())
			}
		}
	}

	describe("DELETE /api/organization/invitations/{id}") {
		it("returns 409 for an invitation that's no longer pending") {
			val fleetManager = Accounts.createOrganization()
			val invitationId = Accounts.invite(fleetManager, Role.DRIVER)
			Given {
				withBearer(fleetManager)
			} When {
				delete("/api/organization/invitations/$invitationId")
			} Then {
				statusCode(HttpStatus.NO_CONTENT.value())
			}

			Given {
				withBearer(fleetManager)
			} When {
				delete("/api/organization/invitations/$invitationId")
			} Then {
				statusCode(HttpStatus.CONFLICT.value())
				body("code", equalTo("INVITATION_NOT_PENDING"))
			}
		}
	}

})

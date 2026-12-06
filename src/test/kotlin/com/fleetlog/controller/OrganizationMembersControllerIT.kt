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
				// DO NOT MERGE: deliberately wrong (the API answers 403) to prove a failing test blocks merging (FLOG-64)
				statusCode(HttpStatus.OK.value())
			}
		}
	}

	describe("POST /api/organization/invitations") {
		it("invites a person with several roles and lists the invitation as pending") {
			val fleetManager = Accounts.createOrganization(Accounts.signUp(fullName = "Jana Fleet"))
			val email = uniqueEmail("invitee")

			val invitation = Given {
				withBearer(fleetManager).body(CreateInvitationRequest(email, setOf(Role.DRIVER, Role.ACCOUNTANT)))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.CREATED.value())
			} Extract {
				`as`(InvitationResponse::class.java)
			}
			invitation.email shouldBe email
			invitation.roles shouldBe setOf(Role.DRIVER, Role.ACCOUNTANT)
			invitation.invitedByName shouldBe "Jana Fleet"

			val pending = Given {
				withBearer(fleetManager)
			} When {
				get("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.OK.value())
			} Extract {
				`as`(Array<InvitationResponse>::class.java).toList()
			}
			pending.map { it.id } shouldBe listOf(invitation.id)
		}

		it("stores the e-mail in lower case") {
			val email = uniqueEmail("invitee")

			val invitation = Given {
				withBearer(Accounts.createOrganization()).body(CreateInvitationRequest(email.uppercase(), setOf(Role.DRIVER)))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.CREATED.value())
			} Extract {
				`as`(InvitationResponse::class.java)
			}
			invitation.email shouldBe email
		}

		it("returns 409 ALREADY_MEMBER for someone who is already a member") {
			val fleetManager = Accounts.createOrganization()
			val email = uniqueEmail()
			Accounts.memberOf(fleetManager, Role.DRIVER, email)

			Given {
				withBearer(fleetManager).body(CreateInvitationRequest(email, setOf(Role.ACCOUNTANT)))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.CONFLICT.value())
				body("code", equalTo("ALREADY_MEMBER"))
				body("field", equalTo("email"))
			}
		}

		it("returns 409 INVITATION_ALREADY_PENDING when the e-mail is already invited, whatever its letter case") {
			val fleetManager = Accounts.createOrganization()
			val email = uniqueEmail()
			Accounts.invite(fleetManager, Role.DRIVER, email)

			Given {
				withBearer(fleetManager).body(CreateInvitationRequest(email.uppercase(), setOf(Role.ACCOUNTANT)))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.CONFLICT.value())
				body("code", equalTo("INVITATION_ALREADY_PENDING"))
				body("field", equalTo("email"))
			}
		}

		it("lets a new invitation go out once the previous one was declined") {
			val fleetManager = Accounts.createOrganization()
			val email = uniqueEmail()
			val declinedId = Accounts.invite(fleetManager, Role.DRIVER, email)
			Accounts.decline(Accounts.signUp(email), declinedId).statusCode(HttpStatus.NO_CONTENT.value())

			Given {
				withBearer(fleetManager).body(CreateInvitationRequest(email, setOf(Role.DRIVER)))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.CREATED.value())
			}
		}

		it("invites someone who is a member of, or invited to, another organization") {
			val email = uniqueEmail()
			val otherOrgWhereMember = Accounts.createOrganization()
			Accounts.memberOf(otherOrgWhereMember, Role.DRIVER, email)
			val otherOrgWhereInvited = Accounts.createOrganization()
			Accounts.invite(otherOrgWhereInvited, Role.DRIVER, email)

			Given {
				withBearer(Accounts.createOrganization()).body(CreateInvitationRequest(email, setOf(Role.DRIVER)))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.CREATED.value())
			}
		}

		it("returns 400 VALIDATION_FAILED for an invitation without a role") {
			Given {
				withBearer(Accounts.createOrganization()).body(CreateInvitationRequest(uniqueEmail(), emptySet()))
			} When {
				post("/api/organization/invitations")
			} Then {
				statusCode(HttpStatus.BAD_REQUEST.value())
				body("code", equalTo("VALIDATION_FAILED"))
			}
		}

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

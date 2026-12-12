package com.example

import com.example.data.LocalKinRootBackend
import com.example.domain.AddRelativeRelation
import com.example.domain.Gender
import com.example.domain.GraphCycleValidator
import com.example.domain.GraphValidationResult
import com.example.domain.KinshipPack
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.UnionEdge
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Test

/**
 * Pure JVM unit tests covering the biological family graph rules & edge cases:
 * 1. Every child has 2 parents: 1 Male + 1 Female.
 * 2. Creating a parent for a 0-parent person automatically creates BOTH parents linked in one union.
 * 3. Creating a child requires a partner (1 Male & 1 Female) and creates the child from the partner link.
 * 4. Edge cases: 3rd parent rejection, completing 1-parent union after deletion, multiple partner unions,
 *    sibling auto-parent creation, existing-parent couple reuse, same-gender spouse/edit blocking.
 */
class BiologicalParentAndPartnerRulesTest {

    private fun newCleanTreeBackend(
        selfName: String = "Aarav",
        selfGender: Gender = Gender.MALE
    ): Triple<LocalKinRootBackend, String, PersonNode> = runBlocking {
        val backend = LocalKinRootBackend(localUserId = "test_user", localDisplayName = "Tester")
        val treeId = backend.createFamilyTree(
            familyName = "RuleTest Family",
            selfName = selfName,
            selfGender = selfGender,
            selfBirthYear = 1995L,
            selfCity = "Bengaluru",
            kinshipPack = KinshipPack.ENGLISH
        ).getOrThrow()
        val persons = backend.observePersons(treeId, "test_user").first()
        val self = persons.first()
        Triple(backend, treeId, self)
    }

    @Test
    fun addingParentToZeroParentPerson_autoCreatesBothMaleAndFemaleParents_withCustomName() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        val res = backend.addRelative(
            tree = tree,
            anchorPerson = self,
            relation = AddRelativeRelation.PARENT,
            fullName = "Rajesh Kumar",
            nickname = "Appa",
            gender = Gender.MALE,
            birthYear = 1965L,
            birthDateIso = "",
            deceased = false,
            deathDateIso = "",
            lunarTithi = "",
            city = "Bengaluru",
            bio = "",
            contactNote = "",
            privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null,
            anniversaryIso = "",
            existingUnions = emptyList(),
            existingPersons = listOf(self),
            coParentFullName = "Meenakshi Kumar"
        )
        assertTrue("Expected dual parent creation to succeed", res.isSuccess)

        val persons = backend.observePersons(treeId, "test_user").first()
        val unions = backend.observeUnions(treeId, "test_user").first()
        val personById = persons.associateBy { it.id }

        assertEquals("Should now have self + Father + Mother = 3 nodes", 3, persons.size)
        val parentUnion = GraphCycleValidator.parentUnionOf(self.id, unions)
        assertNotNull("Anchor should belong to a parent union", parentUnion)
        assertTrue(
            "Parent union must be a complete 1 Male + 1 Female union",
            GraphCycleValidator.isCompleteTwoParentUnion(parentUnion!!, personById)
        )

        val father = personById[parentUnion.partnerAId]!!
        val mother = personById[parentUnion.partnerBId]!!
        assertEquals(Gender.MALE.name, father.gender)
        assertEquals("Rajesh Kumar", father.fullName)
        assertEquals(Gender.FEMALE.name, mother.gender)
        assertEquals("Meenakshi Kumar", mother.fullName)
    }

    @Test
    fun addingParentWithBlankCoParentName_autoGeneratesDefaultOppositeGenderParent() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Diya", Gender.FEMALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        val res = backend.addRelative(
            tree = tree,
            anchorPerson = self,
            relation = AddRelativeRelation.PARENT,
            fullName = "Lakshmi Rao",
            nickname = "",
            gender = Gender.FEMALE,
            birthYear = 1968L,
            birthDateIso = "",
            deceased = false,
            deathDateIso = "",
            lunarTithi = "",
            city = "Mysuru",
            bio = "",
            contactNote = "",
            privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null,
            anniversaryIso = "",
            existingUnions = emptyList(),
            existingPersons = listOf(self),
            coParentFullName = ""
        )
        assertTrue(res.isSuccess)

        val persons = backend.observePersons(treeId, "test_user").first()
        val unions = backend.observeUnions(treeId, "test_user").first()
        val personById = persons.associateBy { it.id }
        val parentUnion = GraphCycleValidator.parentUnionOf(self.id, unions)!!

        assertTrue(GraphCycleValidator.isCompleteTwoParentUnion(parentUnion, personById))
        val father = personById[parentUnion.partnerAId]!!
        val mother = personById[parentUnion.partnerBId]!!
        assertEquals(Gender.MALE.name, father.gender)
        assertEquals("Father of Diya", father.fullName)
        assertEquals(Gender.FEMALE.name, mother.gender)
        assertEquals("Lakshmi Rao", mother.fullName)
    }

    @Test
    fun addingThirdParent_isRejectedWhenBothParentsAlreadyExist() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.PARENT,
            fullName = "Father One", nickname = "", gender = Gender.MALE, birthYear = 1965L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self), coParentFullName = "Mother One"
        ).getOrThrow()

        val persons = backend.observePersons(treeId, "test_user").first()
        val unions = backend.observeUnions(treeId, "test_user").first()

        val thirdParentAttempt = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.PARENT,
            fullName = "Extra Parent", nickname = "", gender = Gender.MALE, birthYear = 1964L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = unions,
            existingPersons = persons
        )
        assertTrue("Adding a 3rd parent must fail", thirdParentAttempt.isFailure)
    }

    @Test
    fun deletingOneParent_allowsOnlyMissingOppositeGenderParentToCompleteUnion() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.PARENT,
            fullName = "Rajesh", nickname = "", gender = Gender.MALE, birthYear = 1965L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self), coParentFullName = "Meenakshi"
        ).getOrThrow()

        var persons = backend.observePersons(treeId, "test_user").first()
        var unions = backend.observeUnions(treeId, "test_user").first()
        val mother = persons.first { it.fullName == "Meenakshi" }

        // Delete mother -> leaves incomplete single-parent union with only Father (MALE)
        backend.deletePersonNode(tree, mother, unions).getOrThrow()

        persons = backend.observePersons(treeId, "test_user").first()
        unions = backend.observeUnions(treeId, "test_user").first()
        val personById = persons.associateBy { it.id }

        assertEquals(
            Gender.FEMALE,
            GraphCycleValidator.missingParentGenderFor(self.id, unions, personById)
        )

        // Same-gender (MALE) replacement must be rejected
        val sameGenderAttempt = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.PARENT,
            fullName = "Another Male", nickname = "", gender = Gender.MALE, birthYear = 1966L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = unions,
            existingPersons = persons
        )
        assertTrue("Cannot add a second MALE parent", sameGenderAttempt.isFailure)

        // Opposite-gender (FEMALE) replacement succeeds and restores 1M + 1F without creating extra node
        val completeAttempt = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.PARENT,
            fullName = "Kavitha", nickname = "", gender = Gender.FEMALE, birthYear = 1968L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = unions,
            existingPersons = persons
        )
        assertTrue("Adding missing FEMALE parent must succeed", completeAttempt.isSuccess)

        val finalPersons = backend.observePersons(treeId, "test_user").first()
        val finalUnions = backend.observeUnions(treeId, "test_user").first()
        assertEquals(3, finalPersons.size)
        val pUnion = GraphCycleValidator.parentUnionOf(self.id, finalUnions)!!
        assertTrue(GraphCycleValidator.isCompleteTwoParentUnion(pUnion, finalPersons.associateBy { it.id }))
    }

    @Test
    fun addingChildWithoutPartner_failsWithoutPartnerInput_andSucceedsAtomicallyWithPartnerName() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        // 1. Fails if neither partner union nor partner name nor existing partner ID is provided
        val noPartnerAttempt = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.CHILD,
            fullName = "Vihaan", nickname = "", gender = Gender.MALE, birthYear = 2022L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self)
        )
        assertTrue("Adding a child without a partner must be rejected", noPartnerAttempt.isFailure)

        // 2. Succeeds atomically when coParentFullName is provided -> creates partner + 1M/1F union + child
        val withPartnerAttempt = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.CHILD,
            fullName = "Vihaan", nickname = "", gender = Gender.MALE, birthYear = 2022L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self), coParentFullName = "Ananya"
        )
        assertTrue("Creating partner + child atomically must succeed", withPartnerAttempt.isSuccess)

        val childId = withPartnerAttempt.getOrThrow()
        val persons = backend.observePersons(treeId, "test_user").first()
        val unions = backend.observeUnions(treeId, "test_user").first()
        val personById = persons.associateBy { it.id }

        assertEquals(3, persons.size)
        val childParentUnion = GraphCycleValidator.parentUnionOf(childId, unions)
        assertNotNull(childParentUnion)
        assertTrue(GraphCycleValidator.isCompleteTwoParentUnion(childParentUnion!!, personById))
        assertEquals(self.id, childParentUnion.partnerAId)
        assertEquals("Ananya", personById[childParentUnion.partnerBId]?.fullName)
        assertEquals(Gender.FEMALE.name, personById[childParentUnion.partnerBId]?.gender)
    }

    @Test
    fun addingChildWithMultiplePartnerUnions_attachesToSelectedTargetUnion() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        // Add two opposite-gender spouses
        backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.SPOUSE,
            fullName = "Spouse One", nickname = "", gender = Gender.FEMALE, birthYear = 1995L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self)
        ).getOrThrow()

        var persons = backend.observePersons(treeId, "test_user").first()
        var unions = backend.observeUnions(treeId, "test_user").first()

        backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.SPOUSE,
            fullName = "Spouse Two", nickname = "", gender = Gender.FEMALE, birthYear = 1996L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = unions,
            existingPersons = persons
        ).getOrThrow()

        persons = backend.observePersons(treeId, "test_user").first()
        unions = backend.observeUnions(treeId, "test_user").first()
        val secondUnion = unions.last()

        val childId = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.CHILD,
            fullName = "Mira", nickname = "", gender = Gender.FEMALE, birthYear = 2024L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = unions,
            existingPersons = persons, targetUnionId = secondUnion.id
        ).getOrThrow()

        val updatedUnions = backend.observeUnions(treeId, "test_user").first()
        val childParentUnion = GraphCycleValidator.parentUnionOf(childId, updatedUnions)
        assertEquals(secondUnion.id, childParentUnion?.id)
    }

    @Test
    fun addingSpouse_enforcesOppositeBiologicalGender() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        val sameGenderRes = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.SPOUSE,
            fullName = "Rohan", nickname = "", gender = Gender.MALE, birthYear = 1995L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self)
        )
        assertTrue("Same-gender spouse must be rejected", sameGenderRes.isFailure)

        val otherGenderRes = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.SPOUSE,
            fullName = "Alex", nickname = "", gender = Gender.OTHER, birthYear = 1995L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self)
        )
        assertTrue("OTHER gender spouse must be rejected", otherGenderRes.isFailure)

        val oppositeGenderRes = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.SPOUSE,
            fullName = "Ananya", nickname = "", gender = Gender.FEMALE, birthYear = 1996L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self)
        )
        assertTrue("Opposite-gender spouse must succeed", oppositeGenderRes.isSuccess)
    }

    @Test
    fun addingSiblingToZeroParentPerson_autoCreatesBothParentsAndLinksBothSiblings() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        val siblingId = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.SIBLING,
            fullName = "Neha", nickname = "", gender = Gender.FEMALE, birthYear = 1998L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "Bengaluru", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self)
        ).getOrThrow()

        val persons = backend.observePersons(treeId, "test_user").first()
        val unions = backend.observeUnions(treeId, "test_user").first()
        val personById = persons.associateBy { it.id }

        assertEquals("Should have Aarav + Neha + Father + Mother = 4 nodes", 4, persons.size)
        val parentUnion = GraphCycleValidator.parentUnionOf(self.id, unions)
        assertNotNull(parentUnion)
        assertTrue(GraphCycleValidator.isCompleteTwoParentUnion(parentUnion!!, personById))
        assertTrue(self.id in parentUnion.childIds)
        assertTrue(siblingId in parentUnion.childIds)
    }

    @Test
    fun linkingExistingParentWhoAlreadyHasSpouse_reusesExistingCoupleUnion() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Aarav", Gender.MALE)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        // Create a married couple (Uncle & Aunt) by adding Aarav's parents first, or create another couple via spouse
        // Let's create a sibling for Aarav's future parent? Easier: create an unrelated couple by making Aarav's spouse's parents!
        val spouseId = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.SPOUSE,
            fullName = "Ananya", nickname = "", gender = Gender.FEMALE, birthYear = 1996L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self)
        ).getOrThrow()

        var persons = backend.observePersons(treeId, "test_user").first()
        var unions = backend.observeUnions(treeId, "test_user").first()
        val ananya = persons.first { it.id == spouseId }

        // Create both parents for Ananya (FatherInLaw + MotherInLaw)
        backend.addRelative(
            tree = tree, anchorPerson = ananya, relation = AddRelativeRelation.PARENT,
            fullName = "Suresh", nickname = "", gender = Gender.MALE, birthYear = 1966L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = unions,
            existingPersons = persons, coParentFullName = "Sunita"
        ).getOrThrow()

        persons = backend.observePersons(treeId, "test_user").first()
        unions = backend.observeUnions(treeId, "test_user").first()
        val suresh = persons.first { it.fullName == "Suresh" }
        val countBefore = persons.size

        // Link existing Suresh (who already has spouse Sunita) as parent of Aarav
        val linkRes = backend.linkExistingRelative(
            tree = tree,
            anchorPerson = self,
            existingPerson = suresh,
            relation = AddRelativeRelation.PARENT,
            existingUnions = unions,
            existingPersons = persons
        )
        assertTrue("Linking existing married parent should succeed", linkRes.isSuccess)

        val finalPersons = backend.observePersons(treeId, "test_user").first()
        val finalUnions = backend.observeUnions(treeId, "test_user").first()
        assertEquals("Should NOT create a duplicate co-parent node", countBefore, finalPersons.size)
        val aaravParentUnion = GraphCycleValidator.parentUnionOf(self.id, finalUnions)!!
        assertEquals(suresh.id, aaravParentUnion.partnerAId)
        assertEquals("Sunita", finalPersons.first { it.id == aaravParentUnion.partnerBId }.fullName)
    }

    @Test
    fun genderEditValidation_blocksBreakingOneMaleOneFemalePartnerRule() {
        val father = PersonNode(id = "p1", fullName = "Father", gender = Gender.MALE.name)
        val mother = PersonNode(id = "p2", fullName = "Mother", gender = Gender.FEMALE.name)
        val singleNode = PersonNode(id = "p3", fullName = "Single", gender = Gender.OTHER.name)
        val union = UnionEdge(id = "u1", partnerAId = "p1", partnerBId = "p2", childIds = listOf("p3"))
        val map = listOf(father, mother, singleNode).associateBy { it.id }

        // Changing father to FEMALE violates 1M + 1F with mother (FEMALE)
        val toFemale = GraphCycleValidator.validateGenderChange(father, Gender.FEMALE, listOf(union), map)
        assertTrue(toFemale is GraphValidationResult.Rejected)

        // Changing father to OTHER while in a union is rejected
        val toOther = GraphCycleValidator.validateGenderChange(father, Gender.OTHER, listOf(union), map)
        assertTrue(toOther is GraphValidationResult.Rejected)

        // Changing unpartnered child's gender from OTHER to MALE is allowed
        val singleToMale = GraphCycleValidator.validateGenderChange(singleNode, Gender.MALE, listOf(union), map)
        assertTrue(singleToMale is GraphValidationResult.Valid)
    }

    @Test
    fun addingChildToOtherGenderAnchor_isRejected() = runBlocking {
        val (backend, treeId, self) = newCleanTreeBackend("Sam", Gender.OTHER)
        val tree = backend.observeUserTrees("test_user").first().first { it.id == treeId }

        val res = backend.addRelative(
            tree = tree, anchorPerson = self, relation = AddRelativeRelation.CHILD,
            fullName = "Baby", nickname = "", gender = Gender.FEMALE, birthYear = 2024L,
            birthDateIso = "", deceased = false, deathDateIso = "", lunarTithi = "",
            city = "", bio = "", contactNote = "", privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null, anniversaryIso = "", existingUnions = emptyList(),
            existingPersons = listOf(self), coParentFullName = "Partner"
        )
        assertTrue("Anchor with OTHER gender cannot add a child until set to Male or Female", res.isFailure)
    }
}

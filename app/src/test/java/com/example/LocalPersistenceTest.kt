package com.example

import com.example.data.LocalKinRootBackend
import com.example.data.LocalKinRootDiskStore
import com.example.data.LocalKinRootSnapshot
import com.example.data.NarasannaFamilyTreeBuilder
import com.example.data.SavePersonResult
import com.example.domain.AddRelativeRelation
import com.example.domain.AlbumCategory
import com.example.domain.Gender
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.StoryStatus
import com.example.domain.UnionEdge
import com.example.domain.UnionType
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [34])
class LocalPersistenceTest {

    @get:Rule
    val tempFolder = TemporaryFolder()

    @Test
    fun localEditsAndAddedRelativesPersistAcrossAppRestart() = runTest {
        val storageFile = tempFolder.newFile("kinroot_test_snapshot.json")
        storageFile.delete() // start fresh as on first app launch

        val store = LocalKinRootDiskStore(storageFile)
        val firstSession = LocalKinRootBackend(
            localUserId = "local_guest_user",
            localDisplayName = "Guest Explorer",
            diskStore = store
        )

        val tree = firstSession.observeUserTrees("local_guest_user").first().first()
        val personsBefore = firstSession.observePersons(tree.id, "local_guest_user").first()
        val unionsBefore = firstSession.observeUnions(tree.id, "local_guest_user").first()
        val chidananda = personsBefore.first { it.id == NarasannaFamilyTreeBuilder.DEFAULT_ME_PERSON_ID }

        // 1. Edit an existing person's bio & city
        val edited = chidananda.copy(city = "Bengaluru", bio = "Updated bio saved on device")
        val saveResult = firstSession.updatePersonWithOptimisticLock(
            tree = tree,
            draft = edited,
            expectedRowVersion = chidananda.rowVersion
        )
        assertTrue(saveResult is SavePersonResult.Saved)

        // 2. Add a brand-new child under Chidananda & Kavitha
        val addResult = firstSession.addRelative(
            tree = tree,
            anchorPerson = edited,
            relation = AddRelativeRelation.CHILD,
            fullName = "Aarav",
            nickname = "",
            gender = Gender.MALE,
            birthYear = 2022L,
            birthDateIso = "2022-05-10",
            deceased = false,
            deathDateIso = "",
            lunarTithi = "",
            city = "Bengaluru",
            bio = "Added in local session",
            contactNote = "",
            privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null,
            anniversaryIso = "",
            existingUnions = unionsBefore,
            existingPersons = personsBefore
        )
        assertTrue(addResult.isSuccess)
        val addedId = addResult.getOrThrow()

        // Simulate app close & cold reopen with a fresh LocalKinRootBackend reading the same disk file
        val restartedSession = LocalKinRootBackend(
            localUserId = "local_guest_user",
            localDisplayName = "Guest Explorer",
            diskStore = LocalKinRootDiskStore(storageFile)
        )

        val personsAfterRestart = restartedSession.observePersons(tree.id, "local_guest_user").first()
        val reloadedChidananda = personsAfterRestart.first { it.id == chidananda.id }
        val reloadedAdded = personsAfterRestart.firstOrNull { it.id == addedId }

        assertEquals("Bengaluru", reloadedChidananda.city)
        assertEquals("Updated bio saved on device", reloadedChidananda.bio)
        assertNotNull("Newly added relative must survive app restart", reloadedAdded)
        assertEquals("Aarav", reloadedAdded!!.fullName)
    }

    @Test
    fun legacySnapshotPatchV2FixesDevanathAndChidanandaWithoutErasingUserEdits() {
        val storageFile = tempFolder.newFile("kinroot_v1_snapshot.json")
        val store = LocalKinRootDiskStore(storageFile)
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "local_guest_user")

        // Simulate a v1 snapshot that had Devanath + wrong Kavitha, no Kavitha/Vikas/Ullas under Chidananda,
        // PLUS a custom edit made by the user on Narasanna's bio.
        val legacyPersons = bundle.persons
            .filterNot { it.id in setOf("p_kavitha_chidananda", "p_vikas", "p_ullas") }
            .map { if (it.id == "p_narasanna") it.copy(bio = "My custom family note") else it } +
            PersonNode(
                id = "p_kavitha",
                treeId = bundle.tree.id,
                memberUids = listOf("local_guest_user"),
                fullName = "Kavitha",
                gender = Gender.FEMALE.name,
                bio = "Wife of Devanath."
            )
        val legacyUnions = bundle.unions
            .filterNot { it.id in setOf("u_devanath", "u_chidananda_kavitha") } +
            UnionEdge(
                id = "u_devanath_kavitha",
                treeId = bundle.tree.id,
                memberUids = listOf("local_guest_user"),
                partnerAId = "p_devanath",
                partnerBId = "p_kavitha",
                childIds = listOf("p_priyanka", "p_ambika", "p_deepika"),
                unionType = UnionType.MARRIED.name
            )

        val legacySnapshot = LocalKinRootSnapshot(
            dataPatchVersion = 1,
            settings = null,
            trees = listOf(bundle.tree),
            persons = legacyPersons,
            unions = legacyUnions,
            memories = emptyList(),
            stories = bundle.stories,
            circles = bundle.circles,
            claims = emptyList(),
            audits = bundle.audits
        )
        assertTrue(store.save(legacySnapshot))

        val loaded = store.load()!!
        val (patched, changed) = store.applyHeritagePatchIfNeeded(loaded, "local_guest_user")

        assertTrue(changed)
        assertEquals(LocalKinRootSnapshot.CURRENT_DATA_PATCH_VERSION, patched.dataPatchVersion)
        // Custom edit preserved!
        assertEquals("My custom family note", patched.persons.first { it.id == "p_narasanna" }.bio)
        // Devanath's wrong Kavitha removed, children kept
        assertFalse(patched.persons.any { it.id == "p_kavitha" })
        val devUnion = patched.unions.first { it.id == "u_devanath" }
        assertEquals("", devUnion.partnerBId)
        assertEquals(listOf("p_priyanka", "p_ambika", "p_deepika"), devUnion.childIds)
        // Chidananda + Kavitha -> Vikas, Ullas added
        assertTrue(patched.persons.any { it.id == "p_kavitha_chidananda" && it.fullName == "Kavitha" })
        assertTrue(patched.persons.any { it.id == "p_vikas" && it.fullName == "Vikas" })
        assertTrue(patched.persons.any { it.id == "p_ullas" && it.fullName == "Ullas" })
        val chidUnion = patched.unions.first { it.id == "u_chidananda_kavitha" }
        assertEquals("p_chidananda", chidUnion.partnerAId)
        assertEquals("p_kavitha_chidananda", chidUnion.partnerBId)
        assertEquals(listOf("p_vikas", "p_ullas"), chidUnion.childIds)
    }

    @Test
    fun addingSpouseAndChildToDevanathMergesIntoSingleCoupleLine() = runTest {
        val storageFile = tempFolder.newFile("kinroot_devanath_couple.json")
        storageFile.delete()
        val backend = LocalKinRootBackend(
            localUserId = "local_guest_user",
            localDisplayName = "Guest Explorer",
            diskStore = LocalKinRootDiskStore(storageFile)
        )
        val tree = backend.observeUserTrees("local_guest_user").first().first()
        val persons0 = backend.observePersons(tree.id, "local_guest_user").first()
        val unions0 = backend.observeUnions(tree.id, "local_guest_user").first()
        val devanath = persons0.first { it.id == "p_devanath" }

        // 1. Add a wife for Devanath
        val wifeRes = backend.addRelative(
            tree = tree,
            anchorPerson = devanath,
            relation = AddRelativeRelation.SPOUSE,
            fullName = "Unknown",
            nickname = "",
            gender = Gender.FEMALE,
            birthYear = 0L,
            birthDateIso = "",
            deceased = false,
            deathDateIso = "",
            lunarTithi = "",
            city = "Tumakuru",
            bio = "",
            contactNote = "",
            privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null,
            anniversaryIso = "",
            existingUnions = unions0,
            existingPersons = persons0
        )
        assertTrue(wifeRes.isSuccess)
        val wifeId = wifeRes.getOrThrow()

        // 2. Add a new child "Darshan" for Devanath & his wife
        val persons1 = backend.observePersons(tree.id, "local_guest_user").first()
        val unions1 = backend.observeUnions(tree.id, "local_guest_user").first()
        val darshanRes = backend.addRelative(
            tree = tree,
            anchorPerson = devanath,
            relation = AddRelativeRelation.CHILD,
            fullName = "Darshan",
            nickname = "",
            gender = Gender.MALE,
            birthYear = 0L,
            birthDateIso = "",
            deceased = false,
            deathDateIso = "",
            lunarTithi = "",
            city = "Tumakuru",
            bio = "",
            contactNote = "",
            privacyMode = PrivacyMode.TWO_HOPS,
            avatarThumbBase64 = null,
            anniversaryIso = "",
            existingUnions = unions1,
            existingPersons = persons1
        )
        assertTrue(darshanRes.isSuccess)
        val darshanId = darshanRes.getOrThrow()

        val finalPersons = backend.observePersons(tree.id, "local_guest_user").first()
        val finalUnions = backend.observeUnions(tree.id, "local_guest_user").first()

        // Devanath must have ONLY ONE union (couple with his wife) holding all 4 children!
        val devanathUnions = finalUnions.filter { it.partnerAId == "p_devanath" || it.partnerBId == "p_devanath" }
        assertEquals("Devanath must have strictly ONE couple union", 1, devanathUnions.size)
        val soleCouple = devanathUnions.first()
        assertEquals("p_devanath", soleCouple.partnerAId)
        assertEquals(wifeId, soleCouple.partnerBId)
        assertEquals(listOf("p_priyanka", "p_ambika", "p_deepika", darshanId), soleCouple.childIds)

        // Layout must emit ONLY ONE union bar for Devanath + Wife
        val layout = com.example.domain.TreeLayoutEngine.computeLayout(finalPersons, finalUnions)
        val devBars = layout.unionBars.filter {
            it.union.partnerAId == "p_devanath" || it.union.partnerBId == "p_devanath"
        }
        assertEquals("Tree layout must draw strictly ONE line from the couple", 1, devBars.size)
        assertEquals(4, devBars.first().childPersonIds.size)
    }

    @Test
    fun existingSplitSoloAndCoupleUnionsAutoConsolidateInLayoutAndBackend() = runTest {
        val bundle = NarasannaFamilyTreeBuilder.build(ownerUid = "cloud_user")
        val wife = PersonNode(
            id = "p_devanath_wife",
            treeId = bundle.tree.id,
            memberUids = listOf("cloud_user"),
            fullName = "Unknown",
            gender = Gender.FEMALE.name,
            generationHint = 4L
        )
        val darshan = PersonNode(
            id = "p_darshan",
            treeId = bundle.tree.id,
            memberUids = listOf("cloud_user"),
            fullName = "Darshan",
            gender = Gender.MALE.name,
            generationHint = 5L
        )
        val splitCoupleUnion = UnionEdge(
            id = "u_devanath_wife_new",
            treeId = bundle.tree.id,
            memberUids = listOf("cloud_user"),
            partnerAId = "p_devanath",
            partnerBId = wife.id,
            childIds = listOf(darshan.id),
            unionType = UnionType.MARRIED.name
        )
        val splitPersons = bundle.persons + wife + darshan
        val splitUnions = bundle.unions + splitCoupleUnion // contains BOTH u_devanath (solo) and u_devanath_wife_new (couple)

        val layout = com.example.domain.TreeLayoutEngine.computeLayout(splitPersons, splitUnions)
        val devBars = layout.unionBars.filter {
            it.union.partnerAId == "p_devanath" || it.union.partnerBId == "p_devanath"
        }
        assertEquals("Split solo + couple unions must collapse to ONE couple line", 1, devBars.size)
        assertEquals(
            setOf("p_priyanka", "p_ambika", "p_deepika", darshan.id),
            devBars.first().childPersonIds.toSet()
        )
        // Siddappa's two marriages remain untouched
        val siddappaBars = layout.unionBars.filter {
            it.union.partnerAId == "p_siddappa_g4" || it.union.partnerBId == "p_siddappa_g4"
        }
        assertEquals("Siddappa's two marriages must remain separate", 2, siddappaBars.size)
    }

    @Test
    fun photoAndAudioMemoriesFullCrudPersistsAcrossRestart() = runTest {
        val storageFile = tempFolder.newFile("kinroot_memories_crud.json")
        storageFile.delete()
        val backend = LocalKinRootBackend(
            localUserId = "local_guest_user",
            localDisplayName = "Guest Explorer",
            diskStore = LocalKinRootDiskStore(storageFile)
        )
        val tree = backend.observeUserTrees("local_guest_user").first().first()
        val persons = backend.observePersons(tree.id, "local_guest_user").first()
        val p1 = persons[0]
        val p2 = persons[1]

        // 1. Photo Memory CREATE
        assertTrue(
            backend.addMemory(
                tree = tree,
                title = "Deepavali Lights",
                caption = "Family diyas",
                category = AlbumCategory.FESTIVAL,
                eventDateIso = "2024-11-01",
                photoThumbBase64 = "UklGRg==",
                taggedPersonIds = listOf(p1.id)
            ).isSuccess
        )
        val createdMem = backend.observeMemories(tree.id, "local_guest_user").first().first { it.title == "Deepavali Lights" }
        assertEquals("UklGRg==", createdMem.photoThumbBase64)

        // 2. Photo Memory UPDATE (including photo replacement, category, tags)
        assertTrue(
            backend.updateMemory(
                tree = tree,
                memory = createdMem,
                title = "Deepavali in Mysuru",
                caption = "Updated story",
                category = AlbumCategory.REUNION,
                eventDateIso = "2024-11-02",
                photoThumbBase64 = "UklGRh==",
                taggedPersonIds = listOf(p1.id, p2.id)
            ).isSuccess
        )

        // 3. Voice Story CREATE
        assertTrue(
            backend.createVoiceStory(
                tree = tree,
                subject = p1,
                promptText = "Tell us about your childhood home",
                storyTitle = "Childhood Courtyard",
                status = StoryStatus.RECORDED,
                durationSec = 18L,
                audioBase64 = "QUJD",
                transcriptNote = "Mango tree in the backyard"
            ).isSuccess
        )
        val createdStory = backend.observeVoiceStories(tree.id, "local_guest_user").first().first { it.storyTitle == "Childhood Courtyard" }

        // 4. Voice Story UPDATE (subject, prompt, title, audio clip, transcript)
        assertTrue(
            backend.updateVoiceStory(
                tree = tree,
                story = createdStory,
                subject = p2,
                promptText = "Favorite festival recipe?",
                storyTitle = "Holige Recipe",
                status = StoryStatus.RECORDED,
                durationSec = 25L,
                audioBase64 = "REVG",
                transcriptNote = "Jaggery & cardamom filling"
            ).isSuccess
        )

        // Verify persistence across cold restart
        val restarted = LocalKinRootBackend(
            localUserId = "local_guest_user",
            localDisplayName = "Guest Explorer",
            diskStore = LocalKinRootDiskStore(storageFile)
        )
        val reloadedMem = restarted.observeMemories(tree.id, "local_guest_user").first().first { it.id == createdMem.id }
        assertEquals("Deepavali in Mysuru", reloadedMem.title)
        assertEquals("UklGRh==", reloadedMem.photoThumbBase64)
        assertEquals(AlbumCategory.REUNION.name, reloadedMem.albumCategory)
        assertEquals(listOf(p1.id, p2.id), reloadedMem.taggedPersonIds)

        val reloadedStory = restarted.observeVoiceStories(tree.id, "local_guest_user").first().first { it.id == createdStory.id }
        assertEquals("Holige Recipe", reloadedStory.storyTitle)
        assertEquals(p2.id, reloadedStory.subjectPersonId)
        assertEquals(25L, reloadedStory.durationSec)
        assertEquals("REVG", reloadedStory.audioBase64)

        // 5. Photo Memory DELETE & Voice Story DELETE
        assertTrue(restarted.deleteMemory(tree, reloadedMem).isSuccess)
        assertTrue(restarted.deleteVoiceStory(tree, reloadedStory).isSuccess)

        val afterDelete = LocalKinRootBackend(
            localUserId = "local_guest_user",
            localDisplayName = "Guest Explorer",
            diskStore = LocalKinRootDiskStore(storageFile)
        )
        assertFalse(afterDelete.observeMemories(tree.id, "local_guest_user").first().any { it.id == createdMem.id })
        assertFalse(afterDelete.observeVoiceStories(tree.id, "local_guest_user").first().any { it.id == createdStory.id })
    }
}

package com.example.domain

import androidx.annotation.Keep
import com.google.firebase.Timestamp
import com.google.firebase.firestore.DocumentId
import com.google.firebase.firestore.IgnoreExtraProperties
import com.google.firebase.firestore.ServerTimestamp

enum class KinshipPack(val label: String, val nativeTag: String) {
    ENGLISH("English", "EN"),
    KANNADA("Kannada", "ಕನ್ನಡ"),
    TELUGU("Telugu", "తెలుగు"),
    TAMIL("Tamil", "தமிழ்"),
    HINDI("Hindi", "हिन्दी");

    companion object {
        fun fromRaw(raw: String?): KinshipPack =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: ENGLISH
    }
}

enum class Gender(val label: String) {
    MALE("Male"),
    FEMALE("Female"),
    OTHER("Other");

    companion object {
        fun fromRaw(raw: String?): Gender =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: OTHER
    }
}

enum class PrivacyMode(val label: String, val subtitle: String) {
    TWO_HOPS("Close Family (<= 2 Hops)", "Visible to relatives within 2 tree hops"),
    SHARING_CIRCLE("Sharing Circles", "Visible to <= 2 hops & chosen sharing circles"),
    PRIVATE("Private", "Only you and the caretaker can view contact notes");

    companion object {
        fun fromRaw(raw: String?): PrivacyMode =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: TWO_HOPS
    }
}

enum class UnionType(val label: String) {
    MARRIED("Married"),
    PARTNER("Partner"),
    SEPARATED("Separated");

    companion object {
        fun fromRaw(raw: String?): UnionType =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: MARRIED
    }
}

enum class AlbumCategory(val label: String) {
    WEDDING("Wedding"),
    FESTIVAL("Festival"),
    REUNION("Reunion"),
    HEIRLOOM("Heirloom"),
    EVERYDAY("Everyday");

    companion object {
        fun fromRaw(raw: String?): AlbumCategory =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: EVERYDAY
    }
}

enum class StoryStatus {
    PROMPTED,
    RECORDED;

    companion object {
        fun fromRaw(raw: String?): StoryStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PROMPTED
    }
}

enum class ClaimStatus {
    PENDING,
    APPROVED,
    REJECTED;

    companion object {
        fun fromRaw(raw: String?): ClaimStatus =
            entries.firstOrNull { it.name.equals(raw, ignoreCase = true) } ?: PENDING
    }
}

enum class AddRelativeRelation(val label: String) {
    PARENT("Parent"),
    SPOUSE("Spouse / Partner"),
    CHILD("Child"),
    SIBLING("Sibling")
}

@Keep
@IgnoreExtraProperties
data class UserSettings(
    @DocumentId val id: String = "",
    val userId: String = "",
    val displayName: String = "",
    val kinshipPack: String = KinshipPack.KANNADA.name,
    val homeCity: String = "",
    val activeTreeId: String? = null,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyTree(
    @DocumentId val id: String = "",
    val ownerUid: String = "",
    val familyName: String = "",
    val treeCode: String = "",
    val kinshipPack: String = KinshipPack.KANNADA.name,
    val memberUids: List<String> = emptyList(),
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class PersonNode(
    @DocumentId val id: String = "",
    val treeId: String = "",
    val memberUids: List<String> = emptyList(),
    val fullName: String = "",
    val nickname: String = "",
    val gender: String = Gender.OTHER.name,
    val birthYear: Long = 0L,
    val birthDateIso: String = "",
    val deceased: Boolean = false,
    val deathDateIso: String = "",
    val lunarTithi: String = "",
    val city: String = "",
    val cityLat: Double = 0.0,
    val cityLng: Double = 0.0,
    val bio: String = "",
    val avatarColorHex: String = "#3A1961",
    val avatarThumbBase64: String? = null,
    val contactNote: String = "",
    val privacyMode: String = PrivacyMode.TWO_HOPS.name,
    val sharingCircleIds: List<String> = emptyList(),
    val createdByUid: String = "",
    val caretakerUid: String = "",
    val claimedByUid: String = "",
    val previousCaretakerUid: String = "",
    val claimedAtMillis: Long = 0L,
    val inviteCode: String = "",
    val generationHint: Long = 0L,
    val rowVersion: Long = 1L,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
) {
    fun initials(): String {
        val parts = fullName.trim().split(Regex("\\s+")).filter { it.isNotBlank() }
        return when {
            parts.isEmpty() -> "?"
            parts.size == 1 -> parts[0].take(2).uppercase()
            else -> "${parts.first().first()}${parts.last().first()}".uppercase()
        }
    }

    fun isClaimed(): Boolean = claimedByUid.isNotBlank()

    fun withinRevokeWindow(nowMillis: Long = System.currentTimeMillis()): Boolean {
        if (claimedByUid.isBlank() || previousCaretakerUid.isBlank() || claimedAtMillis <= 0L) return false
        val twentyFourHoursMs = 24L * 60L * 60L * 1000L
        return (nowMillis - claimedAtMillis) <= twentyFourHoursMs
    }
}

@Keep
@IgnoreExtraProperties
data class UnionEdge(
    @DocumentId val id: String = "",
    val treeId: String = "",
    val memberUids: List<String> = emptyList(),
    val partnerAId: String = "",
    val partnerBId: String = "",
    val childIds: List<String> = emptyList(),
    val anniversaryIso: String = "",
    val unionType: String = UnionType.MARRIED.name,
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class FamilyMemory(
    @DocumentId val id: String = "",
    val treeId: String = "",
    val memberUids: List<String> = emptyList(),
    val title: String = "",
    val caption: String = "",
    val albumCategory: String = AlbumCategory.EVERYDAY.name,
    val eventDateIso: String = "",
    val lunarTithi: String = "",
    val photoThumbBase64: String = "",
    val taggedPersonIds: List<String> = emptyList(),
    val sharingCircleId: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class VoiceStory(
    @DocumentId val id: String = "",
    val treeId: String = "",
    val memberUids: List<String> = emptyList(),
    val promptText: String = "",
    val storyTitle: String = "",
    val subjectPersonId: String = "",
    val subjectPersonName: String = "",
    val status: String = StoryStatus.PROMPTED.name,
    val durationSec: Long = 0L,
    val audioBase64: String = "",
    val transcriptNote: String = "",
    val createdByUid: String = "",
    val createdByName: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class SharingCircle(
    @DocumentId val id: String = "",
    val treeId: String = "",
    val memberUids: List<String> = emptyList(),
    val name: String = "",
    val description: String = "",
    val personIds: List<String> = emptyList(),
    val createdByUid: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class ClaimRequest(
    @DocumentId val id: String = "",
    val treeId: String = "",
    val memberUids: List<String> = emptyList(),
    val personId: String = "",
    val personName: String = "",
    val requesterUid: String = "",
    val requesterName: String = "",
    val caretakerUid: String = "",
    val message: String = "",
    val status: String = ClaimStatus.PENDING.name,
    @ServerTimestamp val createdAt: Timestamp? = null,
    @ServerTimestamp val updatedAt: Timestamp? = null
)

@Keep
@IgnoreExtraProperties
data class AuditLog(
    @DocumentId val id: String = "",
    val treeId: String = "",
    val memberUids: List<String> = emptyList(),
    val actorUid: String = "",
    val actorName: String = "",
    val actionType: String = "",
    val summary: String = "",
    val targetPersonId: String = "",
    @ServerTimestamp val createdAt: Timestamp? = null
)

// Computed Client-Side Engine Models
data class KinshipResult(
    val regionalTerm: String,
    val englishFallback: String,
    val hopDistance: Int,
    val pathSummary: String,
    val withinTwoHops: Boolean,
    val pathNodeIds: List<String> = emptyList(),
    val secondaryRegionalTerm: String? = null,
    val secondaryEnglishFallback: String? = null,
    val secondaryPathNodeIds: List<String> = emptyList()
) {
    /**
     * Formats dual kinship titles as `<Primary> (also <Secondary>)` when an intra-family
     * marriage creates two distinct cultural relationships.
     */
    val formattedTerm: String
        get() = if (!secondaryRegionalTerm.isNullOrBlank() &&
            !secondaryRegionalTerm.equals(regionalTerm, ignoreCase = true)
        ) {
            "$regionalTerm (also $secondaryRegionalTerm)"
        } else {
            regionalTerm
        }
}

data class DuplicateCandidate(
    val person: PersonNode,
    val similarityScore: Float,
    val matchReason: String
)

data class VersionConflict(
    val personId: String,
    val localDraft: PersonNode,
    val serverLatest: PersonNode
)

enum class MilestoneKind(val label: String) {
    BIRTHDAY("Birthday"),
    ANNIVERSARY("Anniversary"),
    MEMORIAL_TITHI("Memorial Tithi"),
    ON_THIS_DAY("On This Day")
}

data class MilestoneItem(
    val id: String,
    val kind: MilestoneKind,
    val title: String,
    val subtitle: String,
    val calendarTag: String,
    val daysAway: Int,
    val personId: String? = null,
    val memoryId: String? = null
)

data class CityCluster(
    val cityName: String,
    val lat: Double,
    val lng: Double,
    val persons: List<PersonNode>
)

data class PersonNodePosition(
    val person: PersonNode,
    val x: Float,
    val y: Float,
    val generation: Int,
    val depth: Int = 0
)

data class UnionBarLayout(
    val union: UnionEdge,
    val startX: Float,
    val endX: Float,
    val centerX: Float,
    val y: Float,
    val childCenters: List<Pair<Float, Float>>,
    val childPersonIds: List<String> = emptyList(),
    val branchKey: String = union.id,
    val isCollapsed: Boolean = false,
    val hiddenDescendantCount: Int = 0,
    val marriageOrder: Int = 0,
    val isCrossBranch: Boolean = false
)

data class NestedFamilyGroup(
    val id: String,
    val label: String,
    val depth: Int,
    val generation: Int,
    val minX: Float,
    val minY: Float,
    val maxX: Float,
    val maxY: Float,
    val memberCount: Int
)

data class GenerationBand(
    val generation: Int,
    val title: String,
    val eraLabel: String,
    val centerY: Float,
    val memberCount: Int
)

data class BranchToggleAnchor(
    val branchKey: String,
    val x: Float,
    val y: Float,
    val isCollapsed: Boolean,
    val hiddenDescendantCount: Int,
    val directChildCount: Int = 0
)

data class CrossBranchPortalBadge(
    val badgeId: String,
    val unionId: String,
    val ownerPersonId: String,
    val spousePersonId: String,
    val spouseName: String,
    val spouseBranchLabel: String,
    val childCount: Int,
    val x: Float,
    val y: Float,
    val spouseIsVisible: Boolean,
    val isCompactUnionTag: Boolean = false
)

data class PortalNodeLayout(
    val portalId: String,
    val person: PersonNode,
    val primaryPersonId: String,
    val primaryGenerationNumber: Int,
    val primaryX: Float,
    val primaryY: Float,
    val x: Float,
    val y: Float,
    val generation: Int,
    val partnerPersonId: String,
    val unionId: String
) {
    val badgeLabel: String
        get() = "Linked Profile (Gen $primaryGenerationNumber)"
}

data class BridgeArcLayout(
    val unionId: String,
    val primaryPersonId: String,
    val portalId: String,
    val partnerPersonId: String,
    val startX: Float,
    val startY: Float,
    val endX: Float,
    val endY: Float
)

data class TreeLayoutResult(
    val nodes: Map<String, PersonNodePosition>,
    val unionBars: List<UnionBarLayout>,
    val minX: Float,
    val maxX: Float,
    val minY: Float,
    val maxY: Float,
    val nestedGroups: List<NestedFamilyGroup> = emptyList(),
    val generationBands: List<GenerationBand> = emptyList(),
    val branchToggles: List<BranchToggleAnchor> = emptyList(),
    val portalNodes: List<PortalNodeLayout> = emptyList(),
    val bridgeArcs: List<BridgeArcLayout> = emptyList(),
    val crossBranchBadges: List<CrossBranchPortalBadge> = emptyList(),
    val intraFamilyUnionIds: Set<String> = emptySet(),
    val totalPersonCount: Int = nodes.size,
    val hiddenPersonCount: Int = 0
)

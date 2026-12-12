package com.example.data

import com.example.domain.AuditLog
import com.example.domain.CityCatalog
import com.example.domain.FamilyTree
import com.example.domain.Gender
import com.example.domain.KinshipPack
import com.example.domain.PersonNode
import com.example.domain.PrivacyMode
import com.example.domain.SharingCircle
import com.example.domain.StoryStatus
import com.example.domain.UnionEdge
import com.example.domain.UnionType
import com.example.domain.VoiceStory
import com.google.firebase.Timestamp
import java.util.Locale

data class SeededTreeBundle(
    val tree: FamilyTree,
    val persons: List<PersonNode>,
    val unions: List<UnionEdge>,
    val stories: List<VoiceStory>,
    val circles: List<SharingCircle>,
    val audits: List<AuditLog>
)

/**
 * Builds the complete, deduplicated 7-generation Narasanna Heritage family tree graph.
 *
 * Graph analysis highlights:
 * - 7 generations rooted at Narasanna -> Eerappa -> Chikkamurukannappa & Puttappa.
 * - Multi-marriage ancestor Siddappa (1st Son) with Ammanni (Marriage 1) and Jayamma (Marriage 2).
 * - All 5 inter-branch same-generation cross-cousin marriages merged into single deduplicated unions
 *   with shared children represented exactly once:
 *     1. Suma (Maranna's daughter) + Anil (Suvarnamma's son)
 *     2. T. L. Ranganath (Lakshmamma's son) + Sarojamma (Anjarappa's daughter)
 *     3. Srinivas (Lakshmamma's son) + Savithramma (Ajjappa's daughter) -> Bhavya, Chandrika, Harish
 *     4. Ramanjinappa (Narasappa's son) + Renukamma (Kenchamma's daughter) -> Niveditha, Ajay
 *     5. Shivakumar (Krishnappa's son) + Parvathamma (Kenchamma's daughter) -> Anusha
 */
object NarasannaFamilyTreeBuilder {

    const val DEFAULT_TREE_ID = "tree_narasanna_heritage"
    const val DEFAULT_ME_PERSON_ID = "p_chidananda"

    fun build(
        ownerUid: String,
        treeId: String = DEFAULT_TREE_ID,
        timestamp: Timestamp = Timestamp.now()
    ): SeededTreeBundle {
        val members = listOf(ownerUid)
        val persons = mutableListOf<PersonNode>()
        val unions = mutableListOf<UnionEdge>()

        fun addPerson(
            id: String,
            name: String,
            gender: Gender,
            genHint: Long,
            nickname: String = "",
            city: String = "",
            bio: String = "",
            deceased: Boolean = false,
            claimedBy: String = ""
        ): PersonNode {
            val resolvedCity = city.trim()
            val (lat, lng) = if (resolvedCity.isNotEmpty()) {
                CityCatalog.resolveCoordinates(resolvedCity)
            } else {
                0.0 to 0.0
            }
            val color = if (gender == Gender.MALE) "#3B82F6" else "#EC4899"
            val node = PersonNode(
                id = id,
                treeId = treeId,
                memberUids = members,
                fullName = name,
                nickname = nickname,
                gender = gender.name,
                birthYear = 0L,
                deceased = deceased,
                city = resolvedCity,
                cityLat = lat,
                cityLng = lng,
                bio = bio,
                avatarColorHex = color,
                privacyMode = PrivacyMode.TWO_HOPS.name,
                createdByUid = ownerUid,
                caretakerUid = ownerUid,
                claimedByUid = claimedBy,
                claimedAtMillis = if (claimedBy.isNotBlank()) System.currentTimeMillis() else 0L,
                inviteCode = "INV-${id.takeLast(5).uppercase(Locale.US)}",
                generationHint = genHint,
                rowVersion = 1L,
                createdAt = timestamp,
                updatedAt = timestamp
            )
            persons += node
            return node
        }

        fun addUnion(
            id: String,
            partnerA: PersonNode,
            partnerB: PersonNode? = null,
            children: List<PersonNode> = emptyList()
        ): UnionEdge {
            val edge = UnionEdge(
                id = id,
                treeId = treeId,
                memberUids = members,
                partnerAId = partnerA.id,
                partnerBId = partnerB?.id.orEmpty(),
                childIds = children.map { it.id },
                unionType = UnionType.MARRIED.name,
                createdByUid = ownerUid,
                createdAt = timestamp,
                updatedAt = timestamp
            )
            unions += edge
            return edge
        }

        // =====================================================================
        // Generation 1 (genHint = 0)
        // =====================================================================
        val narasanna = addPerson(
            id = "p_narasanna",
            name = "Narasanna",
            gender = Gender.MALE,
            genHint = 0L,
            bio = "Generation 1 root ancestor of the Narasanna lineage.",
            deceased = true
        )

        // =====================================================================
        // Generation 2 (genHint = 1)
        // =====================================================================
        val eerappa = addPerson(
            id = "p_eerappa",
            name = "Eerappa",
            gender = Gender.MALE,
            genHint = 1L,
            bio = "Son of Narasanna (Generation 2).",
            deceased = true
        )

        // =====================================================================
        // Generation 3 (genHint = 2)
        // =====================================================================
        val chikkamurukannappa = addPerson(
            id = "p_chikkamurukannappa",
            name = "Chikkamurukannappa",
            nickname = "Tikmurukanna",
            gender = Gender.MALE,
            genHint = 2L,
            bio = "Had 8 children (6 sons, 2 daughters).",
            deceased = true
        )
        val kenchammaG3 = addPerson(
            id = "p_kenchamma_g3",
            name = "Kenchamma",
            gender = Gender.FEMALE,
            genHint = 2L,
            bio = "Wife of Chikkamurukannappa (Tikmurukanna). Mother of 6 sons and 2 daughters.",
            deceased = true
        )
        val puttappa = addPerson(
            id = "p_puttappa",
            name = "Puttappa",
            gender = Gender.MALE,
            genHint = 2L,
            bio = "Son of Eerappa and brother of Chikkamurukannappa.",
            deceased = true
        )
        val gutti = addPerson(
            id = "p_gutti",
            name = "Gutti",
            gender = Gender.FEMALE,
            genHint = 2L,
            bio = "Wife of Puttappa.",
            deceased = true
        )

        // =====================================================================
        // Generation 4 (genHint = 3) — 8 Children of Chikkamurukannappa & Kenchamma
        // =====================================================================
        // 1st Son: Siddappa (2 marriages: Ammanni & Jayamma)
        val siddappaG4 = addPerson(
            id = "p_siddappa_g4",
            name = "Siddappa",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "1st Son of Chikkamurukannappa & Kenchamma. Married Ammanni (1st) and Jayamma (2nd)."
        )
        val ammanni = addPerson(
            id = "p_ammanni",
            name = "Ammanni",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "1st wife of Siddappa."
        )
        val jayamma = addPerson(
            id = "p_jayamma",
            name = "Jayamma",
            nickname = "Jayajji",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "2nd wife of Siddappa."
        )

        // 2nd Son: Anjarappa & Rajamma
        val anjarappa = addPerson(
            id = "p_anjarappa",
            name = "Anjarappa",
            nickname = "Nanjarappa",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "2nd Son of Chikkamurukannappa & Kenchamma."
        )
        val rajamma = addPerson(
            id = "p_rajamma",
            name = "Rajamma",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "Wife of Anjarappa (Nanjarappa)."
        )

        // 3rd Son: Ajjappa & Gangamma
        val ajjappa = addPerson(
            id = "p_ajjappa",
            name = "Ajjappa",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "3rd Son of Chikkamurukannappa & Kenchamma."
        )
        val gangamma = addPerson(
            id = "p_gangamma",
            name = "Gangamma",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "Wife of Ajjappa."
        )

        // 4th Son: Narasappa & Govindamma
        val narasappa = addPerson(
            id = "p_narasappa",
            name = "Narasappa",
            nickname = "Arasappa",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "4th Son of Chikkamurukannappa & Kenchamma."
        )
        val govindamma = addPerson(
            id = "p_govindamma",
            name = "Govindamma",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "Wife of Narasappa (Arasappa)."
        )

        // 5th Son: Kenchappa & Marakka
        val kenchappa = addPerson(
            id = "p_kenchappa",
            name = "Kenchappa",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "5th Son of Chikkamurukannappa & Kenchamma."
        )
        val marakka = addPerson(
            id = "p_marakka",
            name = "Marakka",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "Wife of Kenchappa."
        )

        // 1st Daughter: Lakshmamma & Thammanna
        val lakshmammaG4 = addPerson(
            id = "p_lakshmamma_g4",
            name = "Lakshmamma",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "1st Daughter of Chikkamurukannappa & Kenchamma · 2nd wife of Thammanna."
        )
        val thammanna = addPerson(
            id = "p_thammanna",
            name = "Thammanna",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "Husband of Lakshmamma (1st Daughter)."
        )

        // 2nd Daughter: Kenchamma & Siddappa
        val kenchammaG4 = addPerson(
            id = "p_kenchamma_g4",
            name = "Kenchamma",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "2nd Daughter of Chikkamurukannappa & Kenchamma."
        )
        val siddappaHusbandOfKenchamma = addPerson(
            id = "p_siddappa_kenchamma",
            name = "Siddappa",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "Husband of Kenchamma (2nd Daughter)."
        )

        // 6th Son: Krishnappa & Kamalamma
        val krishnappa = addPerson(
            id = "p_krishnappa",
            name = "Krishnappa",
            nickname = "Kittanna, Kitte",
            gender = Gender.MALE,
            genHint = 3L,
            bio = "6th Son of Chikkamurukannappa & Kenchamma · Associated names mentioned: Nagesha, Dinesh."
        )
        val kamalamma = addPerson(
            id = "p_kamalamma",
            name = "Kamalamma",
            gender = Gender.FEMALE,
            genHint = 3L,
            bio = "Wife of Krishnappa (Kittanna)."
        )

        // =====================================================================
        // Generation 5 (genHint = 4) & Generation 6 (genHint = 5) & Generation 7 (genHint = 6)
        // =====================================================================

        // --- Branch 1A: Siddappa & Ammanni ---
        val maranna = addPerson(
            id = "p_maranna",
            name = "Maranna",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Son of Siddappa & Ammanni."
        )
        val lakshmammaMaranna = addPerson(
            id = "p_lakshmamma_maranna",
            name = "Lakshmamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Wife of Maranna."
        )
        val suvarnamma = addPerson(
            id = "p_suvarnamma",
            name = "Suvarnamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Daughter of Siddappa & Ammanni."
        )

        // Gen 6 under Maranna & Lakshmamma
        val kumari = addPerson(
            id = "p_kumari",
            name = "Kumari",
            gender = Gender.FEMALE,
            genHint = 5L
        )
        val ranganathKumari = addPerson(
            id = "p_ranganath_kumari",
            name = "Ranganath",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Husband of Kumari."
        )
        val suma = addPerson(
            id = "p_suma",
            name = "Suma",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Cross-cousin marriage with Anil (Son of Suvarnamma)."
        )
        val shashi = addPerson(
            id = "p_shashi",
            name = "Shashi",
            gender = Gender.MALE,
            genHint = 5L
        )
        val rama = addPerson(
            id = "p_rama",
            name = "Rama",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Wife of Shashi."
        )
        val mahesh = addPerson(
            id = "p_mahesh",
            name = "Mahesh",
            nickname = "Manu",
            gender = Gender.MALE,
            genHint = 5L
        )
        val rekha = addPerson(
            id = "p_rekha",
            name = "Rekha",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Wife of Mahesh (Manu)."
        )

        // Gen 6 under Suvarnamma
        val vani = addPerson(
            id = "p_vani",
            name = "Vani",
            gender = Gender.FEMALE,
            genHint = 5L
        )
        val anilSuvarnamma = addPerson(
            id = "p_anil_suvarnamma",
            name = "Anil",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Cross-cousin marriage with Suma (Daughter of Maranna)."
        )
        val sunil = addPerson(
            id = "p_sunil",
            name = "Sunil",
            gender = Gender.MALE,
            genHint = 5L
        )

        // --- Branch 1B: Siddappa & Jayamma ---
        val manjula = addPerson(
            id = "p_manjula",
            name = "Manjula",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Daughter of Siddappa & Jayamma."
        )
        val ramuManjula = addPerson(
            id = "p_ramu_manjula",
            name = "Ramu",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Husband of Manjula."
        )
        val babuManjula = addPerson(
            id = "p_babu_manjula",
            name = "Babu",
            nickname = "Devababu",
            gender = Gender.MALE,
            genHint = 5L
        )
        val prakash = addPerson(
            id = "p_prakash",
            name = "Prakash",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Son of Siddappa & Jayamma · Spouse deceased · No children."
        )
        val mamatha = addPerson(
            id = "p_mamatha",
            name = "Mamatha",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Daughter of Siddappa & Jayamma."
        )
        val devaraj = addPerson(
            id = "p_devaraj",
            name = "Devaraj",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Husband of Mamatha."
        )
        val manjamma = addPerson(
            id = "p_manjamma",
            name = "Manjamma",
            nickname = "Shout Manjakka",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Mentioned as Jayamma's daughter in the same branch."
        )

        // --- Branch 2: Anjarappa & Rajamma ---
        val sarojamma = addPerson(
            id = "p_sarojamma",
            name = "Sarojamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with T. L. Ranganath (Son of Lakshmamma & Thammanna)."
        )
        val murukannappa = addPerson(
            id = "p_murukannappa",
            name = "Murukannappa",
            nickname = "Mookannappa",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "2 children (names unknown)."
        )
        val kanaka = addPerson(
            id = "p_kanaka",
            name = "Kanaka",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Wife of Murukannappa (Mookannappa)."
        )
        val shanthakumar = addPerson(
            id = "p_shanthakumar",
            name = "Shanthakumar",
            nickname = "Shanthanna",
            gender = Gender.MALE,
            genHint = 4L
        )
        val asha = addPerson(
            id = "p_asha",
            name = "Asha",
            gender = Gender.FEMALE,
            genHint = 5L
        )
        val babuAsha = addPerson(
            id = "p_babu_asha",
            name = "Babu",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Husband of Asha."
        )
        val kiran = addPerson(
            id = "p_kiran",
            name = "Kiran",
            gender = Gender.MALE,
            genHint = 5L
        )

        // --- Branch 3: Ajjappa & Gangamma ---
        val ajjappaDaughter1 = addPerson(
            id = "p_ajjappa_daughter_1",
            name = "Unknown (1st Daughter)",
            gender = Gender.FEMALE,
            genHint = 4L,
            city = "Sira",
            bio = "1st Daughter of Ajjappa & Gangamma · Based in Sira."
        )
        val surendra = addPerson(
            id = "p_surendra",
            name = "Surendra",
            gender = Gender.MALE,
            genHint = 5L,
            city = "Sira"
        )
        val narendra = addPerson(
            id = "p_narendra",
            name = "Narendra",
            gender = Gender.MALE,
            genHint = 5L,
            city = "Sira"
        )
        val raghavendra = addPerson(
            id = "p_raghavendra",
            name = "Raghavendra",
            gender = Gender.MALE,
            genHint = 5L,
            city = "Sira"
        )
        val shanthamma = addPerson(
            id = "p_shanthamma",
            name = "Shanthamma",
            gender = Gender.FEMALE,
            genHint = 4L
        )
        val ramuShanthamma = addPerson(
            id = "p_ramu_shanthamma",
            name = "Ramu",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Husband of Shanthamma."
        )
        val madhu = addPerson(
            id = "p_madhu",
            name = "Madhu",
            gender = Gender.MALE,
            genHint = 5L
        )
        val praveen = addPerson(
            id = "p_praveen",
            name = "Praveen",
            gender = Gender.MALE,
            genHint = 5L
        )
        val bhanu = addPerson(
            id = "p_bhanu",
            name = "Bhanu",
            gender = Gender.FEMALE,
            genHint = 6L,
            bio = "Generation 7 child of Praveen."
        )
        val sudha = addPerson(
            id = "p_sudha",
            name = "Sudha",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Unmarried."
        )
        val nataraj = addPerson(
            id = "p_nataraj",
            name = "Nataraj",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Unmarried."
        )
        val savithramma = addPerson(
            id = "p_savithramma",
            name = "Savithramma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with Srinivas (Son of Lakshmamma & Thammanna)."
        )
        val hariyanna = addPerson(
            id = "p_hariyanna",
            name = "Hariyanna",
            gender = Gender.MALE,
            genHint = 4L
        )
        val devanath = addPerson(
            id = "p_devanath",
            name = "Devanath",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Son of Ajjappa & Gangamma (spouse name not known)."
        )
        val priyanka = addPerson(
            id = "p_priyanka",
            name = "Priyanka",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Eldest daughter of Devanath."
        )
        val ambika = addPerson(
            id = "p_ambika",
            name = "Ambika",
            gender = Gender.FEMALE,
            genHint = 5L
        )
        val deepika = addPerson(
            id = "p_deepika",
            name = "Deepika",
            gender = Gender.FEMALE,
            genHint = 5L
        )
        val harinath = addPerson(
            id = "p_harinath",
            name = "Harinath",
            gender = Gender.MALE,
            genHint = 4L
        )
        val pushpa = addPerson(
            id = "p_pushpa",
            name = "Pushpa",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Wife of Harinath."
        )
        val harinathDaughter = addPerson(
            id = "p_harinath_daughter",
            name = "Unknown (Daughter)",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Studying BAMS/BSMS."
        )
        val hrithik = addPerson(
            id = "p_hrithik",
            name = "Hrithik",
            gender = Gender.MALE,
            genHint = 5L
        )
        val harshitha = addPerson(
            id = "p_harshitha",
            name = "Harshitha",
            gender = Gender.FEMALE,
            genHint = 6L,
            bio = "Generation 7 child of Hrithik."
        )

        // --- Branch 4: Narasappa & Govindamma ---
        val thippeswamy = addPerson(
            id = "p_thippeswamy",
            name = "Thippeswamy",
            gender = Gender.MALE,
            genHint = 4L
        )
        val renukammaThippeswamy = addPerson(
            id = "p_renukamma_thippeswamy",
            name = "Renukamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Wife of Thippeswamy."
        )
        val radhika = addPerson(
            id = "p_radhika",
            name = "Radhika",
            nickname = "Baby",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "2 children."
        )
        val radhikaHusband = addPerson(
            id = "p_radhika_husband",
            name = "Unknown (starts with H)",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Husband of Radhika (Baby) · 2 children."
        )
        val anilThippeswamy = addPerson(
            id = "p_anil_thippeswamy",
            name = "Anil",
            gender = Gender.MALE,
            genHint = 5L
        )
        val thippeswamySon2 = addPerson(
            id = "p_thippeswamy_son_2",
            name = "Unknown (2nd Son)",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "2nd Son of Thippeswamy & Renukamma."
        )
        val ramanjinappa = addPerson(
            id = "p_ramanjinappa",
            name = "Ramanjinappa",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with Renukamma (Daughter of Kenchamma & Siddappa)."
        )

        // --- Branch 5: Kenchappa & Marakka ---
        val ramanjinamma = addPerson(
            id = "p_ramanjinamma",
            name = "Ramanjinamma",
            gender = Gender.FEMALE,
            genHint = 4L
        )
        val chidananda = addPerson(
            id = DEFAULT_ME_PERSON_ID,
            name = "Chidananda",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Son of Kenchappa & Marakka (5th Son branch).",
            claimedBy = ownerUid
        )
        val kavithaChidananda = addPerson(
            id = "p_kavitha_chidananda",
            name = "Kavitha",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Wife of Chidananda."
        )
        val vikas = addPerson(
            id = "p_vikas",
            name = "Vikas",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Son of Chidananda & Kavitha."
        )
        val ullas = addPerson(
            id = "p_ullas",
            name = "Ullas",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Son of Chidananda & Kavitha."
        )

        // --- Branch 6: Lakshmamma & Thammanna ---
        val srinivasLakshmamma = addPerson(
            id = "p_srinivas_lakshmamma",
            name = "Srinivas",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with Savithramma (Daughter of Ajjappa)."
        )
        val tlRanganath = addPerson(
            id = "p_tl_ranganath",
            name = "T. L. Ranganath",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with Sarojamma (Daughter of Anjarappa)."
        )
        val anusuyamma = addPerson(
            id = "p_anusuyamma",
            name = "Anusuyamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            city = "Tumakuru"
        )
        val pawan = addPerson(
            id = "p_pawan",
            name = "Pawan",
            gender = Gender.MALE,
            genHint = 5L,
            city = "Tumakuru"
        )
        val radhakrishna = addPerson(
            id = "p_radhakrishna",
            name = "Radhakrishna",
            gender = Gender.MALE,
            genHint = 4L
        )
        val soubhagya = addPerson(
            id = "p_soubhagya",
            name = "Soubhagya",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Wife of Radhakrishna."
        )
        val rakesh = addPerson(
            id = "p_rakesh",
            name = "Rakesh",
            gender = Gender.MALE,
            genHint = 5L
        )

        // Shared Gen 6 children of Srinivas (Lakshmamma's son) & Savithramma (Ajjappa's daughter) — DEDUPLICATED ONCE
        val bhavya = addPerson(
            id = "p_bhavya",
            name = "Bhavya",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Daughter of Srinivas & Savithramma."
        )
        val siddappaBhavya = addPerson(
            id = "p_siddappa_bhavya",
            name = "Siddappa",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Husband of Bhavya."
        )
        val chandrika = addPerson(
            id = "p_chandrika",
            name = "Chandrika",
            gender = Gender.FEMALE,
            genHint = 5L,
            city = "Madhugiri",
            bio = "Daughter of Srinivas & Savithramma · Based in Madhugiri."
        )
        val harish = addPerson(
            id = "p_harish",
            name = "Harish",
            gender = Gender.MALE,
            genHint = 5L,
            city = "Tumakuru",
            bio = "Son of Srinivas & Savithramma · Based in Tumakuru."
        )

        // --- Branch 7: Kenchamma & Siddappa ---
        val kenchammaDaughter1 = addPerson(
            id = "p_kenchamma_daughter_1",
            name = "Unknown (1st Daughter)",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "1st Daughter of Kenchamma & Siddappa · Deceased.",
            deceased = true
        )
        val mariyamma = addPerson(
            id = "p_mariyamma",
            name = "Mariyamma",
            gender = Gender.FEMALE,
            genHint = 4L
        )
        val nagaraju = addPerson(
            id = "p_nagaraju",
            name = "Nagaraju",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Husband of Mariyamma."
        )
        val parvathamma = addPerson(
            id = "p_parvathamma",
            name = "Parvathamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with Shivakumar (Son of Krishnappa & Kamalamma)."
        )
        val srinivasKenchamma = addPerson(
            id = "p_srinivas_kenchamma",
            name = "Srinivas",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "1 son, 1 daughter (names unknown)."
        )
        val renukammaKenchamma = addPerson(
            id = "p_renukamma_kenchamma",
            name = "Renukamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with Ramanjinappa (Son of Narasappa & Govindamma)."
        )
        val ramakrishna = addPerson(
            id = "p_ramakrishna",
            name = "Ramakrishna",
            nickname = "Ramu",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "1 son (name unknown)."
        )

        // Shared Gen 6 children of Ramanjinappa & Renukamma — DEDUPLICATED ONCE
        val niveditha = addPerson(
            id = "p_niveditha",
            name = "Niveditha",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Daughter of Ramanjinappa & Renukamma."
        )
        val ajay = addPerson(
            id = "p_ajay",
            name = "Ajay",
            gender = Gender.MALE,
            genHint = 5L,
            bio = "Son of Ramanjinappa & Renukamma."
        )

        // --- Branch 8: Krishnappa & Kamalamma ---
        val shivakumar = addPerson(
            id = "p_shivakumar",
            name = "Shivakumar",
            gender = Gender.MALE,
            genHint = 4L,
            bio = "Cross-cousin marriage with Parvathamma (Daughter of Kenchamma & Siddappa)."
        )
        val manjunatha = addPerson(
            id = "p_manjunatha",
            name = "Manjunatha",
            gender = Gender.MALE,
            genHint = 4L
        )
        val nagamma = addPerson(
            id = "p_nagamma",
            name = "Nagamma",
            gender = Gender.FEMALE,
            genHint = 4L,
            bio = "Wife of Manjunatha."
        )

        // Shared Gen 6 child of Shivakumar & Parvathamma — DEDUPLICATED ONCE
        val anusha = addPerson(
            id = "p_anusha",
            name = "Anusha",
            gender = Gender.FEMALE,
            genHint = 5L,
            bio = "Daughter of Shivakumar & Parvathamma."
        )

        // =====================================================================
        // Unions — Gen 1 -> Gen 2 -> Gen 3 -> Gen 4
        // =====================================================================
        addUnion("u_narasanna", narasanna, null, listOf(eerappa))
        addUnion("u_eerappa", eerappa, null, listOf(chikkamurukannappa, puttappa))
        addUnion("u_puttappa_gutti", puttappa, gutti, emptyList())
        addUnion(
            id = "u_chikkamurukannappa_kenchamma",
            partnerA = chikkamurukannappa,
            partnerB = kenchammaG3,
            children = listOf(
                siddappaG4,
                anjarappa,
                lakshmammaG4,
                ajjappa,
                kenchappa,
                narasappa,
                kenchammaG4,
                krishnappa
            )
        )

        // =====================================================================
        // Unions — Gen 4 -> Gen 5
        // =====================================================================
        // Siddappa's two marriages (Order 1: Ammanni, Order 2: Jayamma)
        addUnion(
            id = "u_siddappa_ammanni",
            partnerA = siddappaG4,
            partnerB = ammanni,
            children = listOf(maranna, suvarnamma)
        )
        addUnion(
            id = "u_siddappa_jayamma",
            partnerA = siddappaG4,
            partnerB = jayamma,
            children = listOf(manjula, prakash, mamatha, manjamma)
        )
        addUnion(
            id = "u_anjarappa_rajamma",
            partnerA = anjarappa,
            partnerB = rajamma,
            children = listOf(murukannappa, shanthakumar, sarojamma)
        )
        addUnion(
            id = "u_lakshmamma_thammanna",
            partnerA = thammanna,
            partnerB = lakshmammaG4,
            children = listOf(tlRanganath, anusuyamma, radhakrishna, srinivasLakshmamma)
        )
        addUnion(
            id = "u_ajjappa_gangamma",
            partnerA = ajjappa,
            partnerB = gangamma,
            children = listOf(savithramma, ajjappaDaughter1, shanthamma, hariyanna, devanath, harinath)
        )
        addUnion(
            id = "u_kenchappa_marakka",
            partnerA = kenchappa,
            partnerB = marakka,
            children = listOf(ramanjinamma, chidananda)
        )
        addUnion(
            id = "u_narasappa_govindamma",
            partnerA = narasappa,
            partnerB = govindamma,
            children = listOf(thippeswamy, ramanjinappa)
        )
        addUnion(
            id = "u_kenchamma_siddappa",
            partnerA = siddappaHusbandOfKenchamma,
            partnerB = kenchammaG4,
            children = listOf(
                renukammaKenchamma,
                kenchammaDaughter1,
                mariyamma,
                srinivasKenchamma,
                ramakrishna,
                parvathamma
            )
        )
        addUnion(
            id = "u_krishnappa_kamalamma",
            partnerA = krishnappa,
            partnerB = kamalamma,
            children = listOf(shivakumar, manjunatha)
        )

        // =====================================================================
        // Unions — Gen 5 -> Gen 6 (Standard + Inter-Branch Cross-Cousin)
        // =====================================================================
        // Branch 1A: Maranna & Lakshmamma, Suvarnamma
        addUnion(
            id = "u_maranna_lakshmamma",
            partnerA = maranna,
            partnerB = lakshmammaMaranna,
            children = listOf(kumari, shashi, mahesh, suma)
        )
        addUnion(
            id = "u_suvarnamma",
            partnerA = suvarnamma,
            partnerB = null,
            children = listOf(anilSuvarnamma, vani, sunil)
        )

        // Branch 1B: Manjula & Ramu, Mamatha & Devaraj
        addUnion("u_manjula_ramu", ramuManjula, manjula, listOf(babuManjula))
        addUnion("u_mamatha_devaraj", devaraj, mamatha, emptyList())

        // Branch 2: Murukannappa & Kanaka, Shanthakumar
        addUnion("u_murukannappa_kanaka", murukannappa, kanaka, emptyList())
        addUnion("u_shanthakumar", shanthakumar, null, listOf(asha, kiran))

        // Branch 3: Ajjappa's children
        addUnion("u_ajjappa_daughter_1", ajjappaDaughter1, null, listOf(surendra, narendra, raghavendra))
        addUnion("u_shanthamma_ramu", ramuShanthamma, shanthamma, listOf(madhu, praveen, sudha, nataraj))
        addUnion("u_devanath", devanath, null, listOf(priyanka, ambika, deepika))
        addUnion("u_harinath_pushpa", harinath, pushpa, listOf(harinathDaughter, hrithik))

        // Branch 4: Thippeswamy & Renukamma
        addUnion(
            id = "u_thippeswamy_renukamma",
            partnerA = thippeswamy,
            partnerB = renukammaThippeswamy,
            children = listOf(radhika, anilThippeswamy, thippeswamySon2)
        )

        // Branch 5: Chidananda & Kavitha
        addUnion(
            id = "u_chidananda_kavitha",
            partnerA = chidananda,
            partnerB = kavithaChidananda,
            children = listOf(vikas, ullas)
        )

        // Branch 6: Anusuyamma, Radhakrishna & Soubhagya
        addUnion("u_anusuyamma", anusuyamma, null, listOf(pawan))
        addUnion("u_radhakrishna_soubhagya", radhakrishna, soubhagya, listOf(rakesh))

        // Branch 7: Mariyamma & Nagaraju
        addUnion("u_mariyamma_nagaraju", nagaraju, mariyamma, emptyList())

        // Branch 8: Manjunatha & Nagamma
        addUnion("u_manjunatha_nagamma", manjunatha, nagamma, emptyList())

        // =====================================================================
        // All 5 Deduplicated Inter-Branch Same-Generation Cross-Cousin Marriages
        // =====================================================================
        // 1. Suma (Maranna's daughter) + Anil (Suvarnamma's son) [Gen 6]
        addUnion(
            id = "u_cross_anil_suma",
            partnerA = anilSuvarnamma,
            partnerB = suma,
            children = emptyList()
        )
        // 2. T. L. Ranganath (Lakshmamma's son) + Sarojamma (Anjarappa's daughter) [Gen 5]
        addUnion(
            id = "u_cross_ranganath_sarojamma",
            partnerA = tlRanganath,
            partnerB = sarojamma,
            children = emptyList()
        )
        // 3. Srinivas (Lakshmamma's son) + Savithramma (Ajjappa's daughter) [Gen 5 -> Gen 6]
        addUnion(
            id = "u_cross_srinivas_savithramma",
            partnerA = srinivasLakshmamma,
            partnerB = savithramma,
            children = listOf(bhavya, chandrika, harish)
        )
        // 4. Ramanjinappa (Narasappa's son) + Renukamma (Kenchamma's daughter) [Gen 5 -> Gen 6]
        addUnion(
            id = "u_cross_ramanjinappa_renukamma",
            partnerA = ramanjinappa,
            partnerB = renukammaKenchamma,
            children = listOf(niveditha, ajay)
        )
        // 5. Shivakumar (Krishnappa's son) + Parvathamma (Kenchamma's daughter) [Gen 5 -> Gen 6]
        addUnion(
            id = "u_cross_shivakumar_parvathamma",
            partnerA = shivakumar,
            partnerB = parvathamma,
            children = listOf(anusha)
        )

        // =====================================================================
        // Unions — Gen 6 Marriages & Gen 6 -> Gen 7
        // =====================================================================
        addUnion("u_kumari_ranganath", ranganathKumari, kumari, emptyList())
        addUnion("u_shashi_rama", shashi, rama, emptyList())
        addUnion("u_mahesh_rekha", mahesh, rekha, emptyList())
        addUnion("u_asha_babu", babuAsha, asha, emptyList())
        addUnion("u_bhavya_siddappa", siddappaBhavya, bhavya, emptyList())
        addUnion("u_radhika_h", radhikaHusband, radhika, emptyList())

        // Gen 7 single-parent unions
        addUnion("u_praveen", praveen, null, listOf(bhanu))
        addUnion("u_hrithik", hrithik, null, listOf(harshitha))

        val tree = FamilyTree(
            id = treeId,
            ownerUid = ownerUid,
            familyName = "Narasanna Heritage",
            treeCode = "NARASANNA-1900",
            kinshipPack = KinshipPack.KANNADA.name,
            memberUids = members,
            createdAt = timestamp,
            updatedAt = timestamp
        )

        val stories = listOf(
            VoiceStory(
                id = "story_narasanna_roots",
                treeId = treeId,
                memberUids = members,
                promptText = "Share stories about Chikkamurukannappa (Tikmurukanna), Kenchamma, and their 8 children across Tumakuru, Sira, and Madhugiri.",
                storyTitle = "The Eight Branches of Chikkamurukannappa",
                subjectPersonId = chikkamurukannappa.id,
                subjectPersonName = chikkamurukannappa.fullName,
                status = StoryStatus.PROMPTED.name,
                createdByUid = ownerUid,
                createdByName = chidananda.fullName,
                createdAt = timestamp,
                updatedAt = timestamp
            )
        )

        val circles = listOf(
            SharingCircle(
                id = "circle_tumakuru_sira_madhugiri",
                treeId = treeId,
                memberUids = members,
                name = "Tumakuru, Sira & Madhugiri Branches",
                description = "Close relatives across the Narasanna lineage",
                personIds = listOf(
                    chidananda.id,
                    harish.id,
                    chandrika.id,
                    anusuyamma.id,
                    pawan.id,
                    surendra.id,
                    narendra.id,
                    raghavendra.id
                ),
                createdByUid = ownerUid,
                createdAt = timestamp,
                updatedAt = timestamp
            )
        )

        val audits = listOf(
            AuditLog(
                id = "audit_seed_narasanna_1",
                treeId = treeId,
                memberUids = members,
                actorUid = ownerUid,
                actorName = chidananda.fullName,
                actionType = "CREATE_PERSON",
                summary = "Built 7-generation Narasanna Heritage graph (${persons.size} members, 5 deduplicated cross-cousin unions, 2 Siddappa marriages)",
                targetPersonId = narasanna.id,
                createdAt = timestamp
            )
        )

        return SeededTreeBundle(
            tree = tree,
            persons = persons,
            unions = unions,
            stories = stories,
            circles = circles,
            audits = audits
        )
    }
}

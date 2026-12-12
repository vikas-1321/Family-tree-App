const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_uid_101";
const BOB_UID = "bob_uid_202";
const CAROL_UID = "carol_uid_303";
const TREE_ID = "tree_sharma_01";
const TREE_CODE = "SHARMA-4829";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastDate(msAgo = 2000) {
  return new Date(Date.now() - msAgo);
}

function makeTreePayload(ownerUid = ALICE_UID, memberUids = [ALICE_UID]) {
  const now = pastDate(5000);
  return {
    ownerUid,
    familyName: "Sharma Family",
    treeCode: TREE_CODE,
    kinshipPack: "KANNADA",
    memberUids,
    createdAt: now,
    updatedAt: now,
  };
}

function makePersonPayload(overrides = {}) {
  const now = pastDate(5000);
  return {
    treeId: TREE_ID,
    memberUids: [ALICE_UID],
    fullName: "Raghavendra Sharma",
    nickname: "Raghu",
    gender: "MALE",
    birthYear: 1962,
    birthDateIso: "1962-11-27",
    deceased: false,
    deathDateIso: "",
    lunarTithi: "Kartika Shukla Ekadashi",
    city: "Bengaluru",
    cityLat: 12.9716,
    cityLng: 77.5946,
    bio: "Retired civil engineer and storyteller.",
    avatarColorHex: "#2D6A4F",
    contactNote: "Call evenings IST",
    privacyMode: "TWO_HOPS",
    sharingCircleIds: [],
    createdByUid: ALICE_UID,
    caretakerUid: ALICE_UID,
    claimedByUid: "",
    previousCaretakerUid: "",
    claimedAtMillis: 0,
    inviteCode: "INV-RAGHU-88",
    generationHint: -1,
    rowVersion: 1,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  const rules = fs.readFileSync("./firestore.rules", "utf8");
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules,
      host: emulatorHost,
      port: emulatorPort,
    },
  });
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

beforeEach(async () => {
  if (testEnv) {
    await testEnv.clearFirestore();
  }
});

test("Unauthenticated users are denied across all collections", async () => {
  const unauth = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauth.collection("trees").get());
  await assertFails(unauth.collection("users").doc(ALICE_UID).get());
  await assertFails(unauth.collection("treeCodes").doc(TREE_CODE).get());
  await assertFails(unauth.collection("trees").doc(TREE_ID).set(makeTreePayload()));
});

test("User settings and private PII are strictly owner-isolated", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastDate();

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice Sharma",
      kinshipPack: "KANNADA",
      homeCity: "Bengaluru",
      activeTreeId: TREE_ID,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  await assertSucceeds(
    alice.collection("users").doc(ALICE_UID).collection("private").doc("contact").set({
      userId: ALICE_UID,
      email: "alice@example.com",
      phone: "+91-9876543210",
      updatedAt: ts,
    })
  );

  // Cross-user read & write denied
  await assertFails(bob.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bob.collection("users").doc(ALICE_UID).collection("private").doc("contact").get()
  );
  // Shadow field denied
  await assertFails(
    alice.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastDate(1000),
    })
  );
});

test("Tree creation, exact treeCode lookup, member join, and unfiltered list denial", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();

  await assertSucceeds(alice.collection("trees").doc(TREE_ID).set(makeTreePayload()));
  await assertSucceeds(
    alice.collection("treeCodes").doc(TREE_CODE).set({
      treeId: TREE_ID,
      familyName: "Sharma Family",
      ownerUid: ALICE_UID,
      createdAt: pastDate(),
    })
  );

  // Exact get on treeCode succeeds; listing treeCodes is denied (prevents scraping)
  await assertSucceeds(bob.collection("treeCodes").doc(TREE_CODE).get());
  await assertFails(bob.collection("treeCodes").get());

  // Unfiltered trees query fails; scoped memberUids query succeeds
  await assertFails(alice.collection("trees").get());
  await assertSucceeds(
    alice.collection("trees").where("memberUids", "array-contains", ALICE_UID).get()
  );

  // Bob cannot read tree before joining
  await assertFails(bob.collection("trees").doc(TREE_ID).get());

  // Bob joins tree via Action 2 (append only self to memberUids)
  await assertSucceeds(
    bob.collection("trees").doc(TREE_ID).update({
      memberUids: [ALICE_UID, BOB_UID],
      updatedAt: pastDate(1000),
    })
  );

  // Bob can now read tree
  await assertSucceeds(bob.collection("trees").doc(TREE_ID).get());
});

test("Person node: caretaker ownership, atomic claim, 24h revoke guardrail, and deceased rule", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const carol = testEnv.authenticatedContext(CAROL_UID).firestore();

  await assertSucceeds(
    alice.collection("trees").doc(TREE_ID).set(makeTreePayload(ALICE_UID, [ALICE_UID, BOB_UID]))
  );

  const personRefAlice = alice.collection("trees").doc(TREE_ID).collection("persons").doc("person_1");
  const personRefBob = bob.collection("trees").doc(TREE_ID).collection("persons").doc("person_1");

  await assertSucceeds(
    personRefAlice.set(makePersonPayload({ memberUids: [ALICE_UID, BOB_UID] }))
  );

  // Reject future timestamp & @DocumentId 'id' field in payload
  await assertFails(
    alice.collection("trees").doc(TREE_ID).collection("persons").doc("person_bad").set(
      makePersonPayload({
        id: "person_bad",
        memberUids: [ALICE_UID, BOB_UID],
      })
    )
  );
  await assertFails(
    alice.collection("trees").doc(TREE_ID).collection("persons").doc("person_future").set(
      makePersonPayload({
        memberUids: [ALICE_UID, BOB_UID],
        createdAt: new Date(Date.now() + 60000),
      })
    )
  );

  // Non-member Carol cannot read or list persons
  await assertFails(
    carol.collection("trees").doc(TREE_ID).collection("persons").doc("person_1").get()
  );
  await assertFails(alice.collection("trees").doc(TREE_ID).collection("persons").get());
  await assertSucceeds(
    alice
      .collection("trees")
      .doc(TREE_ID)
      .collection("persons")
      .where("memberUids", "array-contains", ALICE_UID)
      .get()
  );

  // Bob (member, not caretaker) cannot directly edit unclaimed living node bio
  await assertFails(
    personRefBob.update({
      bio: "Unauthorized edit",
      rowVersion: 2,
      updatedAt: pastDate(1000),
    })
  );

  // Bob claims unclaimed node atomically (Action 2) -> caretaker transfers to Bob!
  await assertSucceeds(
    personRefBob.update({
      claimedByUid: BOB_UID,
      caretakerUid: BOB_UID,
      previousCaretakerUid: ALICE_UID,
      claimedAtMillis: Date.now() - 1000,
      rowVersion: 2,
      updatedAt: pastDate(1000),
    })
  );

  // Alice (previous caretaker) lost direct profile edit access after claim transfer
  await assertFails(
    personRefAlice.update({
      bio: "Alice trying to edit after claim",
      rowVersion: 3,
      updatedAt: pastDate(500),
    })
  );

  // Bob (new claimed owner) CAN edit his own node
  await assertSucceeds(
    personRefBob.update({
      bio: "Updated by Bob himself!",
      rowVersion: 3,
      updatedAt: pastDate(500),
    })
  );

  // Alice exercises 24-Hour Revoke Guardrail (Action 4)
  await assertSucceeds(
    personRefAlice.update({
      claimedByUid: "",
      caretakerUid: ALICE_UID,
      previousCaretakerUid: "",
      claimedAtMillis: 0,
      rowVersion: 4,
      updatedAt: pastDate(200),
    })
  );

  // Deceased Ancestor Rule: member Bob can co-edit deceased ancestor node
  await assertSucceeds(
    alice.collection("trees").doc(TREE_ID).collection("persons").doc("ancestor_1").set(
      makePersonPayload({
        fullName: "Narayana Sharma",
        deceased: true,
        deathDateIso: "2010-03-14",
        memberUids: [ALICE_UID, BOB_UID],
      })
    )
  );
  await assertSucceeds(
    bob.collection("trees").doc(TREE_ID).collection("persons").doc("ancestor_1").update({
      bio: "Beloved grandfather who founded the school.",
      rowVersion: 2,
      updatedAt: pastDate(200),
    })
  );
});

test("Unions, Memories, VoiceStories, SharingCircles, ClaimRequests, and immutable AuditLogs", async () => {
  const alice = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bob = testEnv.authenticatedContext(BOB_UID).firestore();
  const now = pastDate(4000);

  await assertSucceeds(
    alice.collection("trees").doc(TREE_ID).set(makeTreePayload(ALICE_UID, [ALICE_UID, BOB_UID]))
  );

  // Union create & query
  await assertSucceeds(
    alice.collection("trees").doc(TREE_ID).collection("unions").doc("u1").set({
      treeId: TREE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      partnerAId: "p1",
      partnerBId: "p2",
      childIds: ["p3"],
      anniversaryIso: "1988-05-12",
      unionType: "MARRIED",
      createdByUid: ALICE_UID,
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    bob.collection("trees").doc(TREE_ID).collection("unions").where("memberUids", "array-contains", BOB_UID).get()
  );

  // Memory create, full update (including photo replacement), unauthorized delete denial, & creator delete
  const memRefAlice = alice.collection("trees").doc(TREE_ID).collection("memories").doc("m1");
  const memRefBob = bob.collection("trees").doc(TREE_ID).collection("memories").doc("m1");
  await assertSucceeds(
    memRefAlice.set({
      treeId: TREE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      title: "Diwali 2024",
      caption: "Three generations together",
      albumCategory: "FESTIVAL",
      eventDateIso: "2024-11-27",
      lunarTithi: "Ashwina Amavasya",
      photoThumbBase64: "",
      taggedPersonIds: ["p1"],
      sharingCircleId: "",
      createdByUid: ALICE_UID,
      createdByName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    memRefAlice.update({
      title: "Diwali in Mysuru 2024",
      caption: "Updated festive caption",
      albumCategory: "REUNION",
      eventDateIso: "2024-11-28",
      lunarTithi: "Kartika Shukla Pratipada",
      photoThumbBase64: "UklGRg==",
      taggedPersonIds: ["p1", "p2"],
      sharingCircleId: "",
      updatedAt: pastDate(500),
    })
  );
  // Non-creator / non-owner Bob cannot delete Alice's memory
  await assertFails(memRefBob.delete());
  // Creator Alice can delete her memory
  await assertSucceeds(memRefAlice.delete());

  // VoiceStory Ask-an-Elder prompt -> recorded update -> full edit -> unauthorized delete denial -> creator delete
  const storyRefAlice = alice.collection("trees").doc(TREE_ID).collection("voiceStories").doc("v1");
  const storyRefBob = bob.collection("trees").doc(TREE_ID).collection("voiceStories").doc("v1");
  await assertSucceeds(
    storyRefAlice.set({
      treeId: TREE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      promptText: "Tell us about your childhood home.",
      storyTitle: "Mysuru Childhood",
      subjectPersonId: "p1",
      subjectPersonName: "Raghavendra",
      status: "PROMPTED",
      durationSec: 0,
      audioBase64: "",
      transcriptNote: "",
      createdByUid: ALICE_UID,
      createdByName: "Alice",
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    storyRefBob.update({
      status: "RECORDED",
      durationSec: 42,
      audioBase64: "UklGRg==",
      transcriptNote: "Recorded after dinner",
      storyTitle: "Mysuru Mango Orchard",
      updatedAt: pastDate(500),
    })
  );
  // Creator Alice edits story title, prompt, subject, and re-records audio
  await assertSucceeds(
    storyRefAlice.update({
      promptText: "What games did you play in the orchard?",
      storyTitle: "Orchard Summers",
      subjectPersonId: "p2",
      subjectPersonName: "Lakshmi",
      status: "RECORDED",
      durationSec: 28,
      audioBase64: "UklGRh==",
      transcriptNote: "Updated notes after family call",
      updatedAt: pastDate(300),
    })
  );
  // Non-creator / non-owner Bob cannot delete Alice's voice story
  await assertFails(storyRefBob.delete());
  // Creator Alice can delete her voice story
  await assertSucceeds(storyRefAlice.delete());

  // ClaimRequest terminal state lock
  await assertSucceeds(
    bob.collection("trees").doc(TREE_ID).collection("claimRequests").doc("cr1").set({
      treeId: TREE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      personId: "p3",
      personName: "Bob Sharma",
      requesterUid: BOB_UID,
      requesterName: "Bob",
      caretakerUid: ALICE_UID,
      message: "Hi, this is my profile!",
      status: "PENDING",
      createdAt: now,
      updatedAt: now,
    })
  );
  // Caretaker approves
  await assertSucceeds(
    alice.collection("trees").doc(TREE_ID).collection("claimRequests").doc("cr1").update({
      status: "APPROVED",
      updatedAt: pastDate(500),
    })
  );
  // Cannot mutate after terminal state APPROVED
  await assertFails(
    alice.collection("trees").doc(TREE_ID).collection("claimRequests").doc("cr1").update({
      status: "REJECTED",
      updatedAt: pastDate(200),
    })
  );

  // AuditLog is append-only (cannot update or delete)
  await assertSucceeds(
    alice.collection("trees").doc(TREE_ID).collection("auditLogs").doc("log1").set({
      treeId: TREE_ID,
      memberUids: [ALICE_UID, BOB_UID],
      actorUid: ALICE_UID,
      actorName: "Alice",
      actionType: "CREATE_PERSON",
      summary: "Added Raghavendra Sharma",
      targetPersonId: "p1",
      createdAt: now,
    })
  );
  await assertFails(
    alice.collection("trees").doc(TREE_ID).collection("auditLogs").doc("log1").delete()
  );
});

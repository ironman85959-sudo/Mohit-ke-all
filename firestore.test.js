const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_123";
const BOB_UID = "bob_456";
const CHARLIE_UID = "charlie_789";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTs(msAgo = 5000) {
  return new Date(Date.now() - msAgo);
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

test("Unauthenticated users: denied read/write across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").where("discoverable", "==", true).get());
  await assertFails(unauthDb.collection("posts").where("archived", "==", false).get());
  await assertFails(unauthDb.collection("stories").where("closeFriendsOnly", "==", false).get());
  await assertFails(unauthDb.collection("reels").where("published", "==", true).get());
  await assertFails(unauthDb.collection("dreams").where("published", "==", true).get());
  await assertFails(unauthDb.collection("notifs").where("toUserId", "==", ALICE_UID).get());
  await assertFails(
    unauthDb.collection("posts").doc("p1").set({
      userId: ALICE_UID,
      authorName: "Alice",
      authorColor: "#3B4CCA",
      text: "Hello",
      imageUrls: [],
      pollOptions: [],
      pollVotes: {},
      likes: [],
      commentsCount: 0,
      archived: false,
      edited: false,
      createdAt: pastTs(),
      updatedAt: pastTs(),
    })
  );
});

test("Users & private prefs: owner create/update, cross-user isolation, shadow update & timestamp tampering rejected", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTs(10000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      name: "alice",
      bio: "Hello Filtrom",
      color: "#3B4CCA",
      privateProfile: false,
      discoverable: true,
      following: [],
      requested: [],
      approved: [],
      pins: [],
      streak: 1,
      streakDay: 20500,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Reject ghost field shadow update
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Updated",
      isVerified: true,
      updatedAt: pastTs(1000),
    })
  );

  // Reject future timestamp tampering
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      bio: "Tampered",
      updatedAt: new Date(Date.now() + 60000),
    })
  );

  // Reject @DocumentId 'id' inside payload
  await assertFails(
    bobDb.collection("users").doc(BOB_UID).set({
      id: BOB_UID,
      userId: BOB_UID,
      name: "bob",
      color: "#E86A33",
      privateProfile: false,
      discoverable: true,
      following: [],
      requested: [],
      approved: [],
      pins: [],
      streak: 0,
      streakDay: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Private prefs strict owner-only
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("private").doc("prefs").set({
      userId: ALICE_UID,
      blocked: [],
      muted: [],
      restricted: [],
      closeFriends: [],
      savedKeys: [],
      folders: {},
      commentFilterWords: [],
      msgPolicy: "all",
      showOnline: true,
      enableNotif: true,
      updatedAt: ts,
    })
  );

  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("prefs").get()
  );
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).collection("private").doc("prefs").update({
      msgPolicy: "none",
      updatedAt: pastTs(),
    })
  );

  // Filtered users list query succeeds, unfiltered fails
  await assertSucceeds(
    bobDb.collection("users").where("discoverable", "==", true).get()
  );
  await assertFails(bobDb.collection("users").get());
});

test("Posts & Comments: create, engagement updates, archive visibility, parent existence", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const ts = pastTs(10000);

  await assertSucceeds(
    aliceDb.collection("posts").doc("post_1").set({
      userId: ALICE_UID,
      authorName: "alice",
      authorColor: "#3B4CCA",
      text: "First Filtrom post #hello",
      imageUrls: [],
      pollOptions: ["Yes", "No"],
      pollVotes: {},
      likes: [],
      commentsCount: 0,
      archived: false,
      edited: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob can like & vote on poll, cannot edit text
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").update({
      likes: [BOB_UID],
      pollVotes: { [BOB_UID]: 0 },
      updatedAt: pastTs(1000),
    })
  );
  await assertFails(
    bobDb.collection("posts").doc("post_1").update({
      text: "Hijacked",
      updatedAt: pastTs(1000),
    })
  );

  // Filtered post list succeeds, unfiltered fails
  await assertSucceeds(bobDb.collection("posts").where("archived", "==", false).get());
  await assertFails(bobDb.collection("posts").get());

  // Comment requires existing parent post & matching parentDocId
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").collection("comments").doc("c_1").set({
      parentDocId: "post_1",
      userId: BOB_UID,
      authorName: "bob",
      authorColor: "#2563EB",
      text: "Awesome!",
      likes: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("posts").doc("post_1").collection("comments")
      .where("parentDocId", "==", "post_1").get()
  );
  await assertFails(
    bobDb.collection("posts").doc("missing_post").collection("comments").doc("c_2").set({
      parentDocId: "missing_post",
      userId: BOB_UID,
      authorName: "bob",
      authorColor: "#2563EB",
      text: "Orphan",
      likes: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
});

test("Stories & Close Friends isolation + Answers", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastTs(10000);

  await assertSucceeds(
    aliceDb.collection("stories").doc("story_cf").set({
      userId: ALICE_UID,
      authorName: "alice",
      authorColor: "#3B4CCA",
      closeFriendsOnly: true,
      allowedViewers: [BOB_UID],
      pollVotes: {},
      views: [],
      likes: [],
      expiresAtMs: Date.now() + 86400000,
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Bob (allowed) can get and list via allowedViewers, Charlie (not allowed) cannot
  await assertSucceeds(bobDb.collection("stories").doc("story_cf").get());
  await assertSucceeds(
    bobDb.collection("stories").where("allowedViewers", "array-contains", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("stories").doc("story_cf").get());
  await assertFails(charlieDb.collection("stories").get());

  // Answer creation & owner vs author isolation
  await assertSucceeds(
    bobDb.collection("stories").doc("story_cf").collection("answers").doc("ans_1").set({
      storyId: "story_cf",
      storyOwnerId: ALICE_UID,
      userId: BOB_UID,
      authorName: "bob",
      text: "Love this!",
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("stories").doc("story_cf").collection("answers")
      .where("storyOwnerId", "==", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("stories").doc("story_cf").collection("answers")
      .where("storyOwnerId", "==", ALICE_UID).get()
  );
});

test("Reels, Dreams, Updates, Chats, Groups, Notifs, Reports: parity & isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const charlieDb = testEnv.authenticatedContext(CHARLIE_UID).firestore();
  const ts = pastTs(10000);

  // Reel
  await assertSucceeds(
    aliceDb.collection("reels").doc("r1").set({
      userId: ALICE_UID,
      authorName: "alice",
      authorColor: "#3B4CCA",
      videoUrl: "https://example.com/v.mp4",
      caption: "First reel",
      published: true,
      likes: [],
      views: [],
      commentsCount: 0,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(bobDb.collection("reels").where("published", "==", true).get());
  await assertFails(bobDb.collection("reels").get());

  // Dream & update
  await assertSucceeds(
    aliceDb.collection("dreams").doc("d1").set({
      userId: ALICE_UID,
      authorName: "alice",
      authorColor: "#3B4CCA",
      text: "Run a 10K",
      updatesCount: 0,
      supports: [],
      achieved: false,
      published: true,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("dreams").doc("d1").collection("updates").doc("u1").set({
      dreamId: "d1",
      userId: ALICE_UID,
      authorName: "alice",
      text: "Did 5K today",
      cheers: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  // Bob cannot add updates to Alice's dream, can cheer existing update
  await assertFails(
    bobDb.collection("dreams").doc("d1").collection("updates").doc("u2").set({
      dreamId: "d1",
      userId: BOB_UID,
      authorName: "bob",
      text: "Sneaky update",
      cheers: [],
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("dreams").doc("d1").collection("updates").doc("u1").update({
      cheers: [BOB_UID],
      updatedAt: pastTs(500),
    })
  );

  // Chat & DirectMessage member isolation
  await assertSucceeds(
    aliceDb.collection("chats").doc("alice_bob").set({
      members: [ALICE_UID, BOB_UID],
      lastMessage: "Hey!",
      lastSenderId: ALICE_UID,
      ttlSeconds: 0,
      readState: {},
      typingState: {},
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("chats").doc("alice_bob").collection("messages").doc("m1").set({
      chatId: "alice_bob",
      memberUids: [ALICE_UID, BOB_UID],
      senderId: ALICE_UID,
      senderName: "alice",
      text: "Hi Bob",
      viewOnce: false,
      viewOnceOpened: false,
      reactions: {},
      createdAt: ts,
    })
  );
  await assertSucceeds(
    bobDb.collection("chats").doc("alice_bob").collection("messages")
      .where("memberUids", "array-contains", BOB_UID).get()
  );
  await assertFails(charlieDb.collection("chats").doc("alice_bob").get());
  await assertFails(
    charlieDb.collection("chats").doc("alice_bob").collection("messages").doc("m1").get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("alice_bob").collection("messages")
      .where("memberUids", "array-contains", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("chats").doc("alice_bob").collection("messages").get()
  );

  // Group chat
  await assertSucceeds(
    aliceDb.collection("groups").doc("grp_1").set({
      name: "Squad",
      ownerId: ALICE_UID,
      admins: [ALICE_UID],
      members: [ALICE_UID, BOB_UID],
      lastMessage: "Welcome",
      lastSenderId: ALICE_UID,
      callActive: false,
      createdAt: ts,
      updatedAt: ts,
    })
  );
  await assertFails(charlieDb.collection("groups").doc("grp_1").get());

  // Notifs & Reports
  await assertSucceeds(
    bobDb.collection("notifs").doc("n1").set({
      toUserId: ALICE_UID,
      fromUserId: BOB_UID,
      fromName: "bob",
      fromColor: "#2563EB",
      type: "like",
      status: "info",
      seen: false,
      createdAt: ts,
    })
  );
  await assertSucceeds(
    aliceDb.collection("notifs").where("toUserId", "==", ALICE_UID).get()
  );
  await assertFails(
    charlieDb.collection("notifs").where("toUserId", "==", ALICE_UID).get()
  );

  await assertSucceeds(
    aliceDb.collection("reports").doc("rep_1").set({
      reporterId: ALICE_UID,
      kind: "post",
      targetId: "post_1",
      targetUserId: BOB_UID,
      snippet: "bad text",
      reason: "Spam",
      createdAt: ts,
    })
  );
  await assertFails(
    bobDb.collection("reports").where("reporterId", "==", ALICE_UID).get()
  );
});

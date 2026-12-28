// Emulator chahiye: firebase emulators:exec --only firestore "node --test default-rules.test.js"
const { initializeTestEnvironment, assertFails, assertSucceeds } = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

const [host, port] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const UID = "alice_123";
let env;

before(async () => {
  env = await initializeTestEnvironment({
    projectId: "demo-default-rules",
    firestore: { rules: fs.readFileSync("./default-database.rules", "utf8"), host, port: Number(port) },
  });
});
after(async () => env && env.cleanup());
beforeEach(async () => {
  await env.clearFirestore();
  await env.withSecurityRulesDisabled(async (c) => {
    const db = c.firestore();
    await db.doc(`wallets/${UID}`).set({ coins: 5000, owned: [] });
    await db.doc("redeemOffers/o1").set({ rupees: 10, coins: 1400, active: true, expiresAt: 0 });
    await db.doc("redeemRequests/r1").set({ uid: UID, status: "pending", coins: 1400 });
  });
});

const user = () => env.authenticatedContext(UID, { email: "a@example.com", email_verified: true }).firestore();
const admin = () =>
  env.authenticatedContext("admin", { email: "kuttabhai1222@gmail.com", email_verified: true }).firestore();

for (const [who, ctx] of [["user", user], ["admin", admin]]) {
  test(`redeemOffers and redeemRequests are closed for ${who}`, async () => {
    const db = ctx();
    for (const path of ["redeemOffers/o1", "redeemRequests/r1"]) {
      await assertFails(db.doc(path).get());
      await assertFails(db.doc(path).update({ coins: 1 }));
      await assertFails(db.doc(path).delete());
    }
    await assertFails(db.collection("redeemOffers").get());
    await assertFails(db.collection("redeemRequests").where("uid", "==", UID).get());
    await assertFails(db.doc("redeemOffers/new").set({ coins: 1 }));
    await assertFails(db.doc("redeemRequests/new").set({ uid: UID }));
  });
}

test("user can still read own wallet", async () => {
  await assertSucceeds(user().doc(`wallets/${UID}`).get());
});

test("old redeem-style wallet debit is denied", async () => {
  const db = user();
  const batch = db.batch();
  batch.set(db.doc("redeemRequests/r2"), { uid: UID, status: "pending", coins: 1400 });
  batch.update(db.doc(`wallets/${UID}`), { coins: 3600, lastRedeem: "r2" });
  await assertFails(batch.commit());
});

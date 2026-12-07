// Optional: instant FCM push for incoming calls (Firebase Blaze plan chahiye).
// Deploy:  cd functions && npm i && firebase deploy --only functions
// DB_ID: Firestore database id (default "(default)"). Android me R.string.firestore_database_id wahi hai.
const { onDocumentCreated, onDocumentDeleted } = require("firebase-functions/v2/firestore");
const admin = require("firebase-admin");
admin.initializeApp();

const DB_ID = process.env.FIRESTORE_DB_ID || "(default)";

async function tokensOf(uid) {
  const d = await admin.firestore().collection("fcm").doc(uid).get();
  return (d.exists && d.data().tokens) || [];
}

exports.onCallCreated = onDocumentCreated({ document: "calls/{id}", database: DB_ID }, async (event) => {
  const c = event.data && event.data.data();
  if (!c) return;
  const host = await admin.firestore().collection("users").doc(c.host).get();
  let title = (host.exists && host.data().name) || "Filtrom";
  if (c.gid) {
    const g = await admin.firestore().collection("groups").doc(c.gid).get();
    if (g.exists && g.data().name) title = g.data().name;
  }
  for (const uid of c.ring || []) {
    const tokens = await tokensOf(uid);
    if (!tokens.length) continue;
    const res = await admin.messaging().sendEachForMulticast({
      tokens,
      data: { type: "call", callId: event.params.id, kind: c.kind || "audio", title },
      android: { priority: "high", ttl: 45000 },
    });
    // dead tokens hata do
    const dead = [];
    res.responses.forEach((r, i) => {
      if (!r.success && /registration-token-not-registered|invalid-argument/.test(r.error && r.error.code)) dead.push(tokens[i]);
    });
    if (dead.length) await admin.firestore().collection("fcm").doc(uid).update({ tokens: admin.firestore.FieldValue.arrayRemove(...dead) });
  }
});

// Call khatam / cancel: popup hata do
exports.onCallDeleted = onDocumentDeleted({ document: "calls/{id}", database: DB_ID }, async (event) => {
    const c = event.data && event.data.data();
    if (!c) return;
    for (const uid of c.ring || []) {
      const tokens = await tokensOf(uid);
      if (tokens.length) await admin.messaging().sendEachForMulticast({ tokens, data: { type: "cancel", callId: event.params.id }, android: { priority: "high", ttl: 30000 } });
    }
  });

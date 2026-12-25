/**
 * Tahaddi Aloqool — Optional Free-Tier FCM HTTP v1 Push Notification Relay
 *
 * WHY THIS FILE EXISTS (100% Engineering Honesty):
 * Android/Google security strictly forbids embedding an FCM server private key inside the APK.
 * While Tahaddi Aloqool runs 100% free on Firebase Spark (no Cloud Functions v2), foreground &
 * backgrounded-listener alerts work directly via Firestore.
 * To deliver Push Notifications & Incoming Call alerts when the recipient's app is COMPLETELY KILLED
 * by Android, deploy this lightweight relay to ANY free Node.js host (e.g. Render Free / Fly.io) OR
 * Firebase Blaze Cloud Functions, passing a Firebase Service Account JSON via GOOGLE_APPLICATION_CREDENTIALS.
 *
 * ZERO paid billing is enabled automatically.
 */
const http = require("http");

const PORT = process.env.PORT || 8787;
const RELAY_SECRET = process.env.FCM_RELAY_SECRET || "";

async function sendFcmV1(token, payload) {
  let admin;
  try {
    admin = require("firebase-admin");
  } catch (e) {
    throw new Error("Install firebase-admin (`npm install firebase-admin`) before running this relay.");
  }
  if (!admin.apps.length) {
    admin.initializeApp();
  }
  return admin.messaging().send({
    token,
    android: {
      priority: payload.type === "INCOMING_CALL" ? "high" : "high",
      ttl: payload.type === "INCOMING_CALL" ? 35000 : 86400000,
    },
    apns: {
      headers: { "apns-priority": "10" },
      payload: { aps: { sound: "default", "content-available": 1 } },
    },
    data: Object.fromEntries(
      Object.entries(payload).map(([k, v]) => [String(k), String(v ?? "")])
    ),
  });
}

const server = http.createServer(async (req, res) => {
  if (req.method === "GET" && req.url === "/health") {
    res.writeHead(200, { "Content-Type": "application/json" });
    return res.end(JSON.stringify({ ok: true, service: "tahaddi-fcm-relay" }));
  }
  if (req.method === "POST" && req.url === "/push") {
    if (RELAY_SECRET && req.headers["x-relay-secret"] !== RELAY_SECRET) {
      res.writeHead(401);
      return res.end("Unauthorized");
    }
    let body = "";
    req.on("data", (chunk) => (body += chunk));
    req.on("end", async () => {
      try {
        const json = JSON.parse(body || "{}");
        if (!json.fcmToken) throw new Error("Missing fcmToken");
        const id = await sendFcmV1(json.fcmToken, json.data || {});
        res.writeHead(200, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ ok: true, messageId: id }));
      } catch (err) {
        res.writeHead(400, { "Content-Type": "application/json" });
        res.end(JSON.stringify({ ok: false, error: err.message }));
      }
    });
    return;
  }
  res.writeHead(404);
  res.end("Not found");
});

server.listen(PORT, () => {
  console.log(`Tahaddi FCM v1 Push Relay listening on :${PORT}`);
});

const { describe, it, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");
const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");

const PROJECT_ID = "demo-raahsaathi";
const RULES_PATH = "./firestore.rules";

let testEnv;

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
}

function futureTime(offsetMs = 3600000) {
  return new Date(Date.now() + offsetMs);
}

function validUserProfile(userId, overrides = {}) {
  const now = pastTime(5000);
  return {
    userId,
    displayName: "Aarav Sharma",
    email: `${userId}@example.com`,
    role: "member",
    accessibilityMode: "BLIND",
    language: "English",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validSavedPlace(userId, overrides = {}) {
  const now = pastTime(5000);
  return {
    userId,
    name: "Central Metro Station",
    address: "12 MG Road, Bengaluru",
    latitude: 12.9756,
    longitude: 77.6066,
    category: "Transit",
    saved: true,
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

function validObstacleReport(userId, overrides = {}) {
  const now = pastTime(5000);
  return {
    userId,
    reporterName: "Aarav Sharma",
    category: "OPEN_MANHOLE",
    description: "Uncovered drain near north crosswalk entrance.",
    latitude: 12.9716,
    longitude: 77.5946,
    status: "REPORTED_UNVERIFIED",
    visibility: "community",
    createdAt: now,
    updatedAt: now,
    ...overrides,
  };
}

before(async () => {
  testEnv = await initializeTestEnvironment({
    projectId: PROJECT_ID,
    firestore: {
      rules: fs.readFileSync(RULES_PATH, "utf8"),
      host: "127.0.0.1",
      port: 8085,
    },
  });
});

beforeEach(async () => {
  await testEnv.clearFirestore();
});

after(async () => {
  if (testEnv) {
    await testEnv.cleanup();
  }
});

describe("RaahSaathi AI — Zero-Trust Firestore Security Rules", () => {
  describe("Default-Deny & Unauthenticated Blocking", () => {
    it("denies unauthenticated reads and writes across all collections", async () => {
      const unauthDb = testEnv.unauthenticatedContext().firestore();
      await assertFails(unauthDb.collection("users").doc("alice").get());
      await assertFails(
        unauthDb.collection("users").doc("alice").set(validUserProfile("alice"))
      );
      await assertFails(
        unauthDb.collection("users").doc("alice").collection("places").get()
      );
      await assertFails(
        unauthDb
          .collection("obstacle_reports")
          .where("visibility", "==", "community")
          .get()
      );
      await assertFails(
        unauthDb.collection("unknown_collection").doc("x").get()
      );
      await assertFails(
        unauthDb.collection("unknown_collection").doc("x").set({ a: 1 })
      );
    });
  });

  describe("User Profiles (/users/{userId}) & RBAC", () => {
    it("allows a user to create, read, and partially update their own member profile", async () => {
      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      const docRef = aliceDb.collection("users").doc("alice");

      await assertSucceeds(docRef.set(validUserProfile("alice")));
      await assertSucceeds(docRef.get());
      await assertSucceeds(
        docRef.update({
          accessibilityMode: "LOW_VISION",
          language: "Hindi",
          updatedAt: pastTime(1000),
        })
      );
    });

    it("blocks cross-user PII read, list, and write", async () => {
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        await ctx
          .firestore()
          .collection("users")
          .doc("alice")
          .set(validUserProfile("alice"));
      });

      const bobDb = testEnv.authenticatedContext("bob").firestore();
      await assertFails(bobDb.collection("users").doc("alice").get());
      await assertFails(bobDb.collection("users").get());
      await assertFails(
        bobDb.collection("users").doc("alice").update({
          displayName: "Hacked",
          updatedAt: pastTime(1000),
        })
      );
      await assertFails(bobDb.collection("users").doc("alice").delete());
    });

    it("blocks role self-escalation on create and update, and blocks @DocumentId 'id' or ghost fields", async () => {
      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      const docRef = aliceDb.collection("users").doc("alice");

      // Self-escalation on create
      await assertFails(docRef.set(validUserProfile("alice", { role: "admin" })));
      // @DocumentId 'id' injected
      await assertFails(docRef.set(validUserProfile("alice", { id: "alice" })));
      // Ghost field injected
      await assertFails(
        docRef.set(validUserProfile("alice", { isSuperUser: true }))
      );
      // Future timestamp rejected
      await assertFails(
        docRef.set(validUserProfile("alice", { createdAt: futureTime() }))
      );

      // Valid create
      await assertSucceeds(docRef.set(validUserProfile("alice")));

      // Self-escalation on update
      await assertFails(
        docRef.update({ role: "admin", updatedAt: pastTime(1000) })
      );
      // Tampering with immutable createdAt
      await assertFails(
        docRef.update({ createdAt: pastTime(500), updatedAt: pastTime(500) })
      );
      // Tampering with immutable userId
      await assertFails(
        docRef.update({ userId: "bob", updatedAt: pastTime(500) })
      );
    });

    it("allows bootstrapped verified admin email to create admin profile and manage users", async () => {
      const adminDb = testEnv
        .authenticatedContext("admin_uid", {
          email: "sakrammahullur12@gmail.com",
          email_verified: true,
        })
        .firestore();

      await assertSucceeds(
        adminDb
          .collection("users")
          .doc("admin_uid")
          .set(
            validUserProfile("admin_uid", {
              email: "sakrammahullur12@gmail.com",
              role: "admin",
            })
          )
      );
      await assertSucceeds(adminDb.collection("users").get());
    });

    it("denies unverified email claiming admin address", async () => {
      const fakeAdminDb = testEnv
        .authenticatedContext("fake_admin", {
          email: "sakrammahullur12@gmail.com",
          email_verified: false,
        })
        .firestore();

      await assertFails(
        fakeAdminDb
          .collection("users")
          .doc("fake_admin")
          .set(validUserProfile("fake_admin", { role: "admin" }))
      );
    });
  });

  describe("Private Saved Places (/users/{userId}/places/{placeId})", () => {
    it("allows owner CRUD and partial saved toggle while blocking cross-user access", async () => {
      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      const bobDb = testEnv.authenticatedContext("bob").firestore();
      const placeRef = aliceDb
        .collection("users")
        .doc("alice")
        .collection("places")
        .doc("metro_1");

      await assertSucceeds(placeRef.set(validSavedPlace("alice")));
      await assertSucceeds(
        aliceDb.collection("users").doc("alice").collection("places").get()
      );
      await assertSucceeds(
        placeRef.update({ saved: false, updatedAt: pastTime(1000) })
      );

      // Cross-user isolation
      await assertFails(
        bobDb.collection("users").doc("alice").collection("places").get()
      );
      await assertFails(
        bobDb
          .collection("users")
          .doc("alice")
          .collection("places")
          .doc("metro_1")
          .get()
      );
      await assertFails(
        bobDb
          .collection("users")
          .doc("alice")
          .collection("places")
          .doc("metro_1")
          .delete()
      );

      // Invalid latitude rejected
      await assertFails(
        aliceDb
          .collection("users")
          .doc("alice")
          .collection("places")
          .doc("bad_coords")
          .set(validSavedPlace("alice", { latitude: 120.0 }))
      );

      await assertSucceeds(placeRef.delete());
    });
  });

  describe("Community Obstacle Reports (/obstacle_reports/{reportId})", () => {
    it("enforces filtered community list queries and rejects unfiltered list for non-admins", async () => {
      await testEnv.withSecurityRulesDisabled(async (ctx) => {
        await ctx
          .firestore()
          .collection("obstacle_reports")
          .doc("r1")
          .set(validObstacleReport("alice"));
        await ctx
          .firestore()
          .collection("obstacle_reports")
          .doc("r_private")
          .set(validObstacleReport("alice", { visibility: "private" }));
      });

      const bobDb = testEnv.authenticatedContext("bob").firestore();
      // Filtered community query succeeds
      await assertSucceeds(
        bobDb
          .collection("obstacle_reports")
          .where("visibility", "==", "community")
          .get()
      );
      // Unfiltered query fails for regular user
      await assertFails(bobDb.collection("obstacle_reports").get());
      // Private report from alice denied to bob
      await assertFails(
        bobDb.collection("obstacle_reports").doc("r_private").get()
      );
    });

    it("enforces tiered updates, terminal RESOLVED lock, and blocks self-verification", async () => {
      const aliceDb = testEnv.authenticatedContext("alice").firestore();
      const bobDb = testEnv.authenticatedContext("bob").firestore();
      const adminDb = testEnv
        .authenticatedContext("admin_uid", {
          email: "sakrammahullur12@gmail.com",
          email_verified: true,
        })
        .firestore();

      // Non-admin cannot create a pre-verified report
      await assertFails(
        aliceDb
          .collection("obstacle_reports")
          .doc("self_verify")
          .set(validObstacleReport("alice", { status: "VERIFIED" }))
      );
      // Non-admin cannot forge another user's userId
      await assertFails(
        aliceDb
          .collection("obstacle_reports")
          .doc("spoofed")
          .set(validObstacleReport("bob"))
      );

      // Valid unverified report creation by alice
      await assertSucceeds(
        aliceDb
          .collection("obstacle_reports")
          .doc("r1")
          .set(validObstacleReport("alice"))
      );

      // Owner cannot self-escalate status to VERIFIED
      await assertFails(
        aliceDb.collection("obstacle_reports").doc("r1").update({
          status: "VERIFIED",
          updatedAt: pastTime(2000),
        })
      );

      // Contributor (bob) cannot edit description or delete alice's report
      await assertFails(
        bobDb.collection("obstacle_reports").doc("r1").update({
          description: "Hijacked description",
          updatedAt: pastTime(2000),
        })
      );
      await assertFails(bobDb.collection("obstacle_reports").doc("r1").delete());

      // Admin CAN verify the report
      await assertSucceeds(
        adminDb.collection("obstacle_reports").doc("r1").update({
          status: "VERIFIED",
          updatedAt: pastTime(2000),
        })
      );

      // Contributor (bob) CAN mark community report RESOLVED
      await assertSucceeds(
        bobDb.collection("obstacle_reports").doc("r1").update({
          status: "RESOLVED",
          updatedAt: pastTime(1500),
        })
      );

      // Terminal state lock: once RESOLVED, neither contributor nor owner can reopen it
      await assertFails(
        bobDb.collection("obstacle_reports").doc("r1").update({
          status: "OUTDATED",
          updatedAt: pastTime(1000),
        })
      );
      await assertFails(
        aliceDb.collection("obstacle_reports").doc("r1").update({
          status: "REPORTED_UNVERIFIED",
          updatedAt: pastTime(1000),
        })
      );

      // Owner CAN delete their own report
      await assertSucceeds(
        aliceDb.collection("obstacle_reports").doc("r1").delete()
      );
    });
  });
});

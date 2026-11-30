const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const crypto = require("node:crypto");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const SCHOOL_ID = "primary_school";

const SUPER_ADMIN_UID = "super_admin_google_uid";
const SUPER_ADMIN_2_UID = "super_admin_second_device_uid";
const ADMIN_UID = "admin_google_uid";
const STUDENT_1_UID = "student_1_google_uid";
const STUDENT_2_UID = "student_2_google_uid";
const OUTSIDER_UID = "outsider_google_uid";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

const SAMPLE_SALT = "a1b2c3d4e5f60718293a4b5c6d7e8f90";
const SAMPLE_HASH = "8d1ce7dc640d532fe417b45ba96758dbb02926b89353384294b83920f0699790";

function sha256Hex(input) {
  return crypto.createHash("sha256").update(input, "utf8").digest("hex");
}

function lookupKey(prefix, normalizedValue) {
  return sha256Hex(`lookup_v1:${prefix}:${normalizedValue.trim().toLowerCase()}`);
}

function superAdminClaimDigest(password) {
  return sha256Hex(`sa_claim_v1:${password}`);
}

function memberClaimDigest(password) {
  return sha256Hex(`member_claim_v1:${password}`);
}

async function seedWorkspace() {
  const saDb = testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore();
  const created = new Date(Date.now() - 10_000);
  const saClaim = superAdminClaimDigest("SuperSecret123");
  const adminClaim = memberClaimDigest("AdminPass123");
  const stu1Claim = memberClaimDigest("Stu1Pass123");
  const stu2Claim = memberClaimDigest("Stu2Pass123");

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}`).set({
      schoolId: SCHOOL_ID,
      name: "School Chat",
      ownerUid: SUPER_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/settings/super_admin_claim`).set({
      schoolId: SCHOOL_ID,
      claimDigest: saClaim,
      createdAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/members/${SUPER_ADMIN_UID}`).set({
      authUid: SUPER_ADMIN_UID,
      schoolId: SCHOOL_ID,
      role: "SUPER_ADMIN",
      actorId: "super_admin",
      actorIds: ["super_admin"],
      enrolledClassIds: [],
      displayName: "Super Admin",
      portalClaimDigest: saClaim,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc("school_registry/default").set({
      schoolId: SCHOOL_ID,
      ownerUid: SUPER_ADMIN_UID,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/settings/permissions`).set({
      userId: SCHOOL_ID,
      chatEnabled: true,
      superAdminMicEnabled: true,
      adminCanSendMessages: true,
      adminMicEnabled: true,
      adminMediaEnabled: true,
      adminCanManageStudents: true,
      studentsCanChat: false,
      studentsMicEnabled: true,
      studentsMediaEnabled: true,
      developerContact: "support@schoolchat.app",
      chatDisabledReason: "",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/admins/admin_1`).set({
      userId: SCHOOL_ID,
      name: "Priya Sharma",
      email: "priya@school.edu",
      phone: "9876543210",
      passwordSalt: SAMPLE_SALT,
      passwordHash: SAMPLE_HASH,
      claimDigest: adminClaim,
      active: true,
      canSendMessages: true,
      canUseMic: true,
      canSendMedia: true,
      canManageStudents: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/classes/all_classes`).set({
      userId: SCHOOL_ID,
      name: "Circular",
      section: "",
      description: "School-wide circular for all students",
      adminId: "super_admin",
      adminName: "School Admin",
      lastMessageText: "Circular announcements appear here.",
      lastMessageSender: "School Chat",
      studentCount: 0,
      sortOrder: 0,
      lastMessageAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/classes/class_1`).set({
      userId: SCHOOL_ID,
      name: "Class 1",
      section: "A",
      description: "Primary grade group",
      adminId: "super_admin",
      adminName: "School Admin",
      lastMessageText: "Group created",
      lastMessageSender: "School Chat",
      studentCount: 1,
      sortOrder: 1,
      lastMessageAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/classes/class_2`).set({
      userId: SCHOOL_ID,
      name: "Class 2",
      section: "A",
      description: "Second grade group",
      adminId: "super_admin",
      adminName: "School Admin",
      lastMessageText: "Group created",
      lastMessageSender: "School Chat",
      studentCount: 1,
      sortOrder: 2,
      lastMessageAt: created,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/students/stu_1`).set({
      userId: SCHOOL_ID,
      classId: "class_1",
      className: "Class 1",
      name: "Aarav Verma",
      email: "aarav@school.edu",
      phone: "9111111111",
      passwordSalt: SAMPLE_SALT,
      passwordHash: SAMPLE_HASH,
      claimDigest: stu1Claim,
      addedByAdminName: "Priya Sharma",
      canSendMessages: true,
      canSendVoice: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/students/stu_2`).set({
      userId: SCHOOL_ID,
      classId: "class_2",
      className: "Class 2",
      name: "Diya Nair",
      email: "diya@school.edu",
      phone: "9222222222",
      passwordSalt: SAMPLE_SALT,
      passwordHash: SAMPLE_HASH,
      claimDigest: stu2Claim,
      addedByAdminName: "Priya Sharma",
      canSendMessages: true,
      canSendVoice: true,
      createdAt: created,
      updatedAt: created,
    })
  );

  const stu1PhoneKey = lookupKey("phone", "9111111111");
  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/login_directory/${stu1PhoneKey}`).set({
      schoolId: SCHOOL_ID,
      entries: [
        {
          role: "STUDENT",
          actorId: "stu_1",
          displayName: "Aarav Verma",
          identifier: "9111111111",
          classId: "class_1",
          className: "Class 1",
          passwordSalt: SAMPLE_SALT,
          passwordHash: SAMPLE_HASH,
          active: true,
        },
      ],
      updatedAt: created,
    })
  );

  return {
    saDb,
    created,
    saClaim,
    adminClaim,
    stu1Claim,
    stu2Claim,
    stu1PhoneKey,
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

test("Unauthenticated users cannot read or write any school workspace, registry, directory, or chat data", async () => {
  await seedWorkspace();
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  const now = new Date(Date.now() - 1000);

  await assertFails(unauthDb.doc("school_registry/default").get());
  await assertFails(unauthDb.collection("school_registry").get());
  await assertFails(unauthDb.doc(`schools/${SCHOOL_ID}`).get());
  await assertFails(unauthDb.collection(`schools/${SCHOOL_ID}/members`).get());
  await assertFails(unauthDb.collection(`schools/${SCHOOL_ID}/login_directory`).get());
  await assertFails(unauthDb.collection(`schools/${SCHOOL_ID}/admins`).get());
  await assertFails(unauthDb.collection(`schools/${SCHOOL_ID}/classes`).get());
  await assertFails(unauthDb.collection(`schools/${SCHOOL_ID}/students`).get());
  await assertFails(unauthDb.doc(`schools/${SCHOOL_ID}/settings/permissions`).get());
  await assertFails(unauthDb.collection(`schools/${SCHOOL_ID}/classes/class_1/messages`).get());
  await assertFails(
    unauthDb.doc(`schools/${SCHOOL_ID}/classes/class_1`).set({
      userId: SCHOOL_ID,
      name: "Class 1",
      section: "A",
      description: "Hacked",
      adminId: "super_admin",
      adminName: "Super Admin",
      lastMessageText: "",
      lastMessageSender: "",
      studentCount: 0,
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Super Admin second-device claim requires valid portalClaimDigest; super_admin_claim is write-only", async () => {
  const { saClaim } = await seedWorkspace();
  const secondSaDb = testEnv.authenticatedContext(SUPER_ADMIN_2_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // super_admin_claim must NEVER be readable even by Super Admin
  await assertFails(
    testEnv.authenticatedContext(SUPER_ADMIN_UID).firestore()
      .doc(`schools/${SCHOOL_ID}/settings/super_admin_claim`)
      .get()
  );
  await assertFails(outsiderDb.doc(`schools/${SCHOOL_ID}/settings/super_admin_claim`).get());

  // Outsider trying to claim SUPER_ADMIN without valid portalClaimDigest fails
  await assertFails(
    outsiderDb.doc(`schools/${SCHOOL_ID}/members/${OUTSIDER_UID}`).set({
      authUid: OUTSIDER_UID,
      schoolId: SCHOOL_ID,
      role: "SUPER_ADMIN",
      actorId: "super_admin",
      actorIds: ["super_admin"],
      enrolledClassIds: [],
      displayName: "Attacker",
      portalClaimDigest: sha256Hex("wrong_password"),
      updatedAt: now,
    })
  );

  // Second device with valid portalClaimDigest succeeds and gains Super Admin access
  await assertSucceeds(
    secondSaDb.doc(`schools/${SCHOOL_ID}/members/${SUPER_ADMIN_2_UID}`).set({
      authUid: SUPER_ADMIN_2_UID,
      schoolId: SCHOOL_ID,
      role: "SUPER_ADMIN",
      actorId: "super_admin",
      actorIds: ["super_admin"],
      enrolledClassIds: [],
      displayName: "Super Admin",
      portalClaimDigest: saClaim,
      updatedAt: now,
    })
  );
  await assertSucceeds(secondSaDb.collection(`schools/${SCHOOL_ID}/admins`).get());
});

test("Multi-device Admin joins via claimDigest, manages classes & students, sends media, and cannot escalate to Super Admin settings", async () => {
  const { adminClaim, created } = await seedWorkspace();
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Forged admin membership without claimDigest fails
  await assertFails(
    adminDb.doc(`schools/${SCHOOL_ID}/members/${ADMIN_UID}`).set({
      authUid: ADMIN_UID,
      schoolId: SCHOOL_ID,
      role: "ADMIN",
      actorId: "admin_1",
      actorIds: ["admin_1"],
      enrolledClassIds: [],
      displayName: "Priya Sharma",
      credentialDigest: sha256Hex("wrong_pass"),
      updatedAt: now,
    })
  );

  // Valid admin membership claim succeeds
  await assertSucceeds(
    adminDb.doc(`schools/${SCHOOL_ID}/members/${ADMIN_UID}`).set({
      authUid: ADMIN_UID,
      schoolId: SCHOOL_ID,
      role: "ADMIN",
      actorId: "admin_1",
      actorIds: ["admin_1"],
      enrolledClassIds: [],
      displayName: "Priya Sharma",
      credentialDigest: adminClaim,
      updatedAt: now,
    })
  );

  // Admin can create Class 3, update it, add a student, update login_directory, send text/photo/voice, and delete Class 3
  await assertSucceeds(
    adminDb.doc(`schools/${SCHOOL_ID}/classes/class_3`).set({
      userId: SCHOOL_ID,
      name: "Class 3",
      section: "B",
      description: "Science batch",
      adminId: "admin_1",
      adminName: "Priya Sharma",
      lastMessageText: "Group created",
      lastMessageSender: "Priya Sharma",
      studentCount: 0,
      sortOrder: 3,
      lastMessageAt: now,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.doc(`schools/${SCHOOL_ID}/students/stu_3`).set({
      userId: SCHOOL_ID,
      classId: "class_3",
      className: "Class 3",
      name: "Rohan Das",
      email: "",
      phone: "9333333333",
      passwordSalt: SAMPLE_SALT,
      passwordHash: SAMPLE_HASH,
      claimDigest: memberClaimDigest("RohanPass"),
      addedByAdminName: "Priya Sharma",
      canSendMessages: true,
      canSendVoice: true,
      createdAt: now,
      updatedAt: now,
    })
  );

  await assertSucceeds(
    adminDb.doc(`schools/${SCHOOL_ID}/classes/class_3/messages/msg_a1`).set({
      userId: SCHOOL_ID,
      classId: "class_3",
      senderId: "admin_1",
      senderName: "Priya Sharma",
      senderRole: "ADMIN",
      text: "Class 3 starts at 9 AM",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin cannot impersonate Super Admin senderRole
  await assertFails(
    adminDb.doc(`schools/${SCHOOL_ID}/classes/class_3/messages/msg_spoof`).set({
      userId: SCHOOL_ID,
      classId: "class_3",
      senderId: "super_admin",
      senderName: "Super Admin",
      senderRole: "SUPER_ADMIN",
      text: "Spoofed notice",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Admin cannot alter global permissions or create/delete other admins or delete Circular (all_classes)
  await assertFails(
    adminDb.doc(`schools/${SCHOOL_ID}/settings/permissions`).update({
      studentsCanChat: true,
      updatedAt: now,
    })
  );
  await assertFails(
    adminDb.doc(`schools/${SCHOOL_ID}/admins/admin_2`).set({
      userId: SCHOOL_ID,
      name: "Rogue Admin",
      email: "rogue@school.edu",
      phone: "",
      passwordSalt: SAMPLE_SALT,
      passwordHash: SAMPLE_HASH,
      active: true,
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertFails(adminDb.doc(`schools/${SCHOOL_ID}/classes/all_classes`).delete());

  // Admin CAN delete regular class_3
  await assertSucceeds(adminDb.doc(`schools/${SCHOOL_ID}/classes/class_3`).delete());
});

test("Multi-device Student joins safely, reads ONLY own student PII and enrolled/Circular messages, and respects chat locks", async () => {
  const { saDb, adminClaim, stu1Claim, stu1PhoneKey, created } = await seedWorkspace();
  const stu1Db = testEnv.authenticatedContext(STUDENT_1_UID).firestore();
  const now = new Date(Date.now() - 1000);

  // Before member binding: student can look up single hashed login_directory key via get(), never list()
  await assertSucceeds(stu1Db.doc(`schools/${SCHOOL_ID}/login_directory/${stu1PhoneKey}`).get());
  await assertFails(stu1Db.collection(`schools/${SCHOOL_ID}/login_directory`).get());

  // Joining with wrong credentialDigest fails
  await assertFails(
    stu1Db.doc(`schools/${SCHOOL_ID}/members/${STUDENT_1_UID}`).set({
      authUid: STUDENT_1_UID,
      schoolId: SCHOOL_ID,
      role: "STUDENT",
      actorId: "stu_1",
      actorIds: ["stu_1"],
      enrolledClassIds: ["class_1"],
      displayName: "Aarav Verma",
      credentialDigest: sha256Hex("wrong_stu_pass"),
      updatedAt: now,
    })
  );

  // Valid student membership claim succeeds
  await assertSucceeds(
    stu1Db.doc(`schools/${SCHOOL_ID}/members/${STUDENT_1_UID}`).set({
      authUid: STUDENT_1_UID,
      schoolId: SCHOOL_ID,
      role: "STUDENT",
      actorId: "stu_1",
      actorIds: ["stu_1"],
      enrolledClassIds: ["class_1"],
      displayName: "Aarav Verma",
      credentialDigest: stu1Claim,
      updatedAt: now,
    })
  );

  // Zero-trust Student PII isolation:
  // Student 1 CAN get own doc stu_1, CANNOT get stu_2, CANNOT list /students or /admins
  await assertSucceeds(stu1Db.doc(`schools/${SCHOOL_ID}/students/stu_1`).get());
  await assertFails(stu1Db.doc(`schools/${SCHOOL_ID}/students/stu_2`).get());
  await assertFails(stu1Db.collection(`schools/${SCHOOL_ID}/students`).get());
  await assertFails(stu1Db.collection(`schools/${SCHOOL_ID}/admins`).get());
  await assertFails(stu1Db.collection(`schools/${SCHOOL_ID}/members`).get());

  // Admin claims membership and Super Admin & Admin post messages in Circular, Class 1, and Class 2
  const adminDb = testEnv.authenticatedContext(ADMIN_UID).firestore();
  await assertSucceeds(
    adminDb.doc(`schools/${SCHOOL_ID}/members/${ADMIN_UID}`).set({
      authUid: ADMIN_UID,
      schoolId: SCHOOL_ID,
      role: "ADMIN",
      actorId: "admin_1",
      actorIds: ["admin_1"],
      enrolledClassIds: [],
      displayName: "Priya Sharma",
      credentialDigest: adminClaim,
      updatedAt: now,
    })
  );

  const circularMsgRef = saDb.doc(`schools/${SCHOOL_ID}/classes/all_classes/messages/msg_circ_1`);
  const class1MsgRef = adminDb.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_c1_1`);
  const class2MsgRef = adminDb.doc(`schools/${SCHOOL_ID}/classes/class_2/messages/msg_c2_1`);

  await assertSucceeds(
    circularMsgRef.set({
      userId: SCHOOL_ID,
      classId: "all_classes",
      senderId: "super_admin",
      senderName: "Super Admin",
      senderRole: "SUPER_ADMIN",
      text: "School circular notice",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    class1MsgRef.set({
      userId: SCHOOL_ID,
      classId: "class_1",
      senderId: "admin_1",
      senderName: "Priya Sharma",
      senderRole: "ADMIN",
      text: "Class 1 homework",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );
  await assertSucceeds(
    class2MsgRef.set({
      userId: SCHOOL_ID,
      classId: "class_2",
      senderId: "admin_1",
      senderName: "Priya Sharma",
      senderRole: "ADMIN",
      text: "Private Class 2 notice",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Student 1 CAN read Circular & Class 1 messages and mark seenByStudentIds
  await assertSucceeds(stu1Db.collection(`schools/${SCHOOL_ID}/classes/all_classes/messages`).get());
  await assertSucceeds(stu1Db.collection(`schools/${SCHOOL_ID}/classes/class_1/messages`).get());
  await assertSucceeds(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_c1_1`).update({
      seenByStudentIds: ["stu_1"],
      updatedAt: now,
    })
  );
  await assertSucceeds(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/all_classes/messages/msg_circ_1`).update({
      seenByStudentIds: ["stu_1"],
      updatedAt: now,
    })
  );

  // Student 1 CANNOT read Class 2 messages or chunks
  await assertFails(stu1Db.collection(`schools/${SCHOOL_ID}/classes/class_2/messages`).get());
  await assertFails(stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_2`).get());

  // While studentsCanChat == false, Student 1 cannot send messages
  await assertFails(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_stu_blocked`).set({
      userId: SCHOOL_ID,
      classId: "class_1",
      senderId: "stu_1",
      senderName: "Aarav Verma",
      senderRole: "STUDENT",
      text: "Blocked while studentsCanChat is false",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Super Admin enables studentsCanChat -> Student 1 can send to Class 1 & update Class 1 preview, NOT to Class 2
  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/settings/permissions`).update({
      studentsCanChat: true,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_stu_ok`).set({
      userId: SCHOOL_ID,
      classId: "class_1",
      senderId: "stu_1",
      senderName: "Aarav Verma",
      senderRole: "STUDENT",
      text: "Understood, thank you!",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_1`).update({
      lastMessageText: "Understood, thank you!",
      lastMessageSender: "Aarav Verma",
      lastMessageAt: now,
      updatedAt: now,
    })
  );
  await assertFails(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_2/messages/msg_stu_wrong_class`).set({
      userId: SCHOOL_ID,
      classId: "class_2",
      senderId: "stu_1",
      senderName: "Aarav Verma",
      senderRole: "STUDENT",
      text: "Cannot post to unenrolled class",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Individual mute disables voice/messages even when global studentsCanChat is ON
  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/students/stu_1`).update({
      canSendVoice: false,
      updatedAt: now,
    })
  );
  await assertFails(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_stu_voice_denied`).set({
      userId: SCHOOL_ID,
      classId: "class_1",
      senderId: "stu_1",
      senderName: "Aarav Verma",
      senderRole: "STUDENT",
      text: "",
      imageBase64: "",
      audioBase64: "dGVzdF9tNGFfYXVkaW8=",
      audioDurationMs: 2500,
      seenByStudentIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );

  // Global chatEnabled == false blocks ALL roles including Super Admin
  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/settings/permissions`).update({
      chatEnabled: false,
      updatedAt: now,
    })
  );
  await assertFails(
    saDb.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_locked_sa`).set({
      userId: SCHOOL_ID,
      classId: "class_1",
      senderId: "super_admin",
      senderName: "Super Admin",
      senderRole: "SUPER_ADMIN",
      text: "Blocked by global kill switch",
      imageBase64: "",
      seenByStudentIds: [],
      createdAt: now,
      updatedAt: now,
    })
  );
});

test("Long-duration chunked video messages up to 106 MB allow enrolled Student download and block Outsider & unenrolled Student", async () => {
  const { saDb, stu1Claim, stu2Claim, created } = await seedWorkspace();
  const stu1Db = testEnv.authenticatedContext(STUDENT_1_UID).firestore();
  const stu2Db = testEnv.authenticatedContext(STUDENT_2_UID).firestore();
  const outsiderDb = testEnv.authenticatedContext(OUTSIDER_UID).firestore();
  const now = new Date(Date.now() - 1000);

  await assertSucceeds(
    stu1Db.doc(`schools/${SCHOOL_ID}/members/${STUDENT_1_UID}`).set({
      authUid: STUDENT_1_UID,
      schoolId: SCHOOL_ID,
      role: "STUDENT",
      actorId: "stu_1",
      actorIds: ["stu_1"],
      enrolledClassIds: ["class_1"],
      displayName: "Aarav Verma",
      credentialDigest: stu1Claim,
      updatedAt: now,
    })
  );
  await assertSucceeds(
    stu2Db.doc(`schools/${SCHOOL_ID}/members/${STUDENT_2_UID}`).set({
      authUid: STUDENT_2_UID,
      schoolId: SCHOOL_ID,
      role: "STUDENT",
      actorId: "stu_2",
      actorIds: ["stu_2"],
      enrolledClassIds: ["class_2"],
      displayName: "Diya Nair",
      credentialDigest: stu2Claim,
      updatedAt: now,
    })
  );

  const sampleChunkB64 = Buffer.from([0, 0, 0, 24, 102, 116, 121, 112]).toString("base64");
  const chunkRef = saDb.doc(
    `schools/${SCHOOL_ID}/classes/class_1/messages/msg_vid_106/chunks/chunk_00000`
  );
  await assertSucceeds(
    chunkRef.set({
      userId: SCHOOL_ID,
      classId: "class_1",
      messageId: "msg_vid_106",
      chunkIndex: 0,
      dataBase64: sampleChunkB64,
      sizeBytes: 8,
      createdAt: created,
    })
  );

  // Parent chunked video message (12 minutes long, 106 MB max limit) succeeds
  await assertSucceeds(
    saDb.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_vid_106`).set({
      userId: SCHOOL_ID,
      classId: "class_1",
      senderId: "super_admin",
      senderName: "Super Admin",
      senderRole: "SUPER_ADMIN",
      text: "",
      imageBase64: "",
      videoThumbnailBase64: "thumb_b64",
      videoDurationMs: 720000,
      videoSizeBytes: 111149056,
      videoChunkCount: 160,
      videoStorageMode: "chunked",
      seenByStudentIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Over 106 MB rejected by rules
  await assertFails(
    saDb.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_vid_over_106`).set({
      userId: SCHOOL_ID,
      classId: "class_1",
      senderId: "super_admin",
      senderName: "Super Admin",
      senderRole: "SUPER_ADMIN",
      text: "",
      imageBase64: "",
      videoDurationMs: 720000,
      videoSizeBytes: 111149057,
      videoChunkCount: 161,
      videoStorageMode: "chunked",
      seenByStudentIds: [],
      createdAt: created,
      updatedAt: created,
    })
  );

  // Enrolled Student 1 CAN read video chunks in Class 1; Student 2 (Class 2) & Outsider CANNOT
  await assertSucceeds(
    stu1Db.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_vid_106/chunks/chunk_00000`).get()
  );
  await assertFails(
    stu2Db.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_vid_106/chunks/chunk_00000`).get()
  );
  await assertFails(
    outsiderDb.doc(`schools/${SCHOOL_ID}/classes/class_1/messages/msg_vid_106/chunks/chunk_00000`).get()
  );

  // Chunks are immutable (update rejected), Super Admin can delete chunk
  await assertFails(chunkRef.update({ sizeBytes: 10 }));
  await assertSucceeds(chunkRef.delete());
});

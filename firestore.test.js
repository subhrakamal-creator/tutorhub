const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const TEACHER_UID = "teacher_ananya_01";
const STUDENT_UID = "student_rohan_02";
const OTHER_UID = "other_user_03";

const [emulatorHost, emulatorPortStr] = (process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085").split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

function pastTime(offsetMs = 5000) {
  return new Date(Date.now() - offsetMs);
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

test("Unauthenticated requests are denied across all collections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(TEACHER_UID).get());
  await assertFails(unauthDb.collection("courses").where("status", "==", "PUBLISHED").get());
  await assertFails(unauthDb.collection("payments").where("studentId", "==", STUDENT_UID).get());
});

test("User profile: owner-only PII isolation, schema validation, and immutable createdAt", async () => {
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const studentDb = testEnv.authenticatedContext(STUDENT_UID).firestore();
  const ts = pastTime(10000);

  await assertSucceeds(
    teacherDb.collection("users").doc(TEACHER_UID).set({
      userId: TEACHER_UID,
      displayName: "Ananya Sharma",
      email: "ananya@example.com",
      role: "TEACHER",
      upiId: "ananya@okicici",
      bio: "IIT Physics Mentor",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Another user cannot read private profile containing email
  await assertFails(studentDb.collection("users").doc(TEACHER_UID).get());

  // Invalid UPI ID rejected
  await assertFails(
    teacherDb.collection("users").doc(TEACHER_UID).update({
      upiId: "not-a-valid-upi",
      updatedAt: pastTime(1000),
    })
  );

  // Valid partial update succeeds
  await assertSucceeds(
    teacherDb.collection("users").doc(TEACHER_UID).update({
      role: "STUDENT",
      updatedAt: pastTime(1000),
    })
  );

  // Immutable createdAt mutation rejected
  await assertFails(
    teacherDb.collection("users").doc(TEACHER_UID).update({
      createdAt: pastTime(500),
      updatedAt: pastTime(500),
    })
  );
});

test("Courses & Lessons: teacher creation, catalog query alignment, and cross-teacher denial", async () => {
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const studentDb = testEnv.authenticatedContext(STUDENT_UID).firestore();
  const ts = pastTime(10000);

  await assertSucceeds(
    teacherDb.collection("courses").doc("course_physics_1").set({
      teacherId: TEACHER_UID,
      teacherName: "Ananya Sharma",
      teacherUpiId: "ananya@okicici",
      title: "JEE Mechanics Live Cohort",
      subject: "Physics",
      description: "Complete rotational mechanics with live problem solving.",
      feeInr: 1499,
      scheduleLabel: "Mon, Wed, Fri • 6:30 PM IST",
      meetingUrl: "https://meet.example.com/physics-101",
      coverKey: "math",
      status: "PUBLISHED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Ghost @DocumentId `id` field rejected
  await assertFails(
    teacherDb.collection("courses").doc("course_ghost").set({
      id: "course_ghost",
      teacherId: TEACHER_UID,
      teacherName: "Ananya Sharma",
      teacherUpiId: "ananya@okicici",
      title: "Ghost Course",
      subject: "Physics",
      description: "Should fail because id field is forbidden.",
      feeInr: 499,
      scheduleLabel: "Daily • 5:00 PM IST",
      coverKey: "math",
      status: "PUBLISHED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Filtered student catalog query succeeds; unfiltered query fails
  await assertSucceeds(studentDb.collection("courses").where("status", "==", "PUBLISHED").get());
  await assertFails(studentDb.collection("courses").get());

  // Teacher adds published lesson
  await assertSucceeds(
    teacherDb
      .collection("courses")
      .doc("course_physics_1")
      .collection("lessons")
      .doc("lesson_1")
      .set({
        courseId: "course_physics_1",
        teacherId: TEACHER_UID,
        title: "Rotational Inertia & Torque",
        summary: "Live derivation and 15 practice problems.",
        durationMinutes: 60,
        orderIndex: 1,
        sessionType: "LIVE",
        sessionLink: "https://meet.example.com/physics-101-l1",
        published: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Student cannot create or modify lessons
  await assertFails(
    studentDb
      .collection("courses")
      .doc("course_physics_1")
      .collection("lessons")
      .doc("lesson_2")
      .set({
        courseId: "course_physics_1",
        teacherId: STUDENT_UID,
        title: "Hijacked Lesson",
        summary: "Unauthorized",
        durationMinutes: 30,
        orderIndex: 2,
        sessionType: "LIVE",
        published: true,
        createdAt: ts,
        updatedAt: ts,
      })
  );

  // Student filtered published lesson query succeeds
  await assertSucceeds(
    studentDb
      .collection("courses")
      .doc("course_physics_1")
      .collection("lessons")
      .where("published", "==", true)
      .get()
  );
});

test("UPI Payments: prevents fee tampering/forged verification, allows UTR submission and teacher verification", async () => {
  const teacherDb = testEnv.authenticatedContext(TEACHER_UID).firestore();
  const studentDb = testEnv.authenticatedContext(STUDENT_UID).firestore();
  const otherDb = testEnv.authenticatedContext(OTHER_UID).firestore();
  const ts = pastTime(10000);

  await assertSucceeds(
    teacherDb.collection("courses").doc("course_kt_1").set({
      teacherId: TEACHER_UID,
      teacherName: "Ananya Sharma",
      teacherUpiId: "ananya@okicici",
      title: "Kotlin & Jetpack Compose",
      subject: "Computer Science",
      description: "Build real Android apps from scratch with Compose.",
      feeInr: 999,
      scheduleLabel: "Sat, Sun • 11:00 AM IST",
      coverKey: "coding",
      status: "PUBLISHED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Forging VERIFIED status on paid course create must fail
  await assertFails(
    studentDb.collection("payments").doc("pay_forged").set({
      courseId: "course_kt_1",
      courseTitle: "Kotlin & Jetpack Compose",
      studentId: STUDENT_UID,
      studentName: "Rohan Verma",
      teacherId: TEACHER_UID,
      teacherName: "Ananya Sharma",
      payeeUpiId: "ananya@okicici",
      amountInr: 999,
      txnRef: "TH-FORGED1",
      status: "VERIFIED",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Tampering fee amountInr below course fee must fail
  await assertFails(
    studentDb.collection("payments").doc("pay_tamper").set({
      courseId: "course_kt_1",
      courseTitle: "Kotlin & Jetpack Compose",
      studentId: STUDENT_UID,
      studentName: "Rohan Verma",
      teacherId: TEACHER_UID,
      teacherName: "Ananya Sharma",
      payeeUpiId: "ananya@okicici",
      amountInr: 1,
      txnRef: "TH-TAMPER1",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Valid PENDING UPI payment intent creation succeeds
  await assertSucceeds(
    studentDb.collection("payments").doc("pay_valid_1").set({
      courseId: "course_kt_1",
      courseTitle: "Kotlin & Jetpack Compose",
      studentId: STUDENT_UID,
      studentName: "Rohan Verma",
      teacherId: TEACHER_UID,
      teacherName: "Ananya Sharma",
      payeeUpiId: "ananya@okicici",
      amountInr: 999,
      txnRef: "TH-100201",
      status: "PENDING",
      createdAt: ts,
      updatedAt: ts,
    })
  );

  // Unrelated third user cannot read or touch payment
  await assertFails(otherDb.collection("payments").doc("pay_valid_1").get());
  await assertFails(otherDb.collection("payments").where("studentId", "==", STUDENT_UID).get());

  // Student cannot self-verify directly
  await assertFails(
    studentDb.collection("payments").doc("pay_valid_1").update({
      status: "VERIFIED",
      updatedAt: pastTime(2000),
    })
  );

  // Student submits 12-digit UTR -> SUBMITTED succeeds
  await assertSucceeds(
    studentDb.collection("payments").doc("pay_valid_1").update({
      status: "SUBMITTED",
      utrNumber: "433812345678",
      upiResponse: "Status=SUCCESS&txnId=433812345678",
      updatedAt: pastTime(2000),
    })
  );

  // Teacher verifies payment -> VERIFIED succeeds
  await assertSucceeds(
    teacherDb.collection("payments").doc("pay_valid_1").update({
      status: "VERIFIED",
      teacherNote: "Verified on GPay ledger",
      updatedAt: pastTime(1000),
    })
  );

  // Terminal state lock: once VERIFIED, cannot be changed to REJECTED
  await assertFails(
    teacherDb.collection("payments").doc("pay_valid_1").update({
      status: "REJECTED",
      teacherNote: "Reversed",
      updatedAt: pastTime(500),
    })
  );
});

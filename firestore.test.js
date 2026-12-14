const {
  initializeTestEnvironment,
  assertFails,
  assertSucceeds,
} = require("@firebase/rules-unit-testing");
const { test, before, after, beforeEach } = require("node:test");
const fs = require("node:fs");

let testEnv;
const PROJECT_ID = process.env.GCP_PROJECT || "demo-no-project";
const ALICE_UID = "alice_student_01";
const BOB_UID = "bob_student_02";

const [emulatorHost, emulatorPortStr] = (
  process.env.FIRESTORE_EMULATOR_HOST || "127.0.0.1:8085"
).split(":");
const emulatorPort = parseInt(emulatorPortStr, 10);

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

const pastTs = (offsetMs = 2000) => new Date(Date.now() - offsetMs);

test("Unauthenticated user cannot read or write student profile or subcollections", async () => {
  const unauthDb = testEnv.unauthenticatedContext().firestore();
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).get());
  await assertFails(unauthDb.collection("users").doc(ALICE_UID).collection("syllabus_subjects").get());
  await assertFails(
    unauthDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Alice",
      examCategory: "NEET_UG",
      academicYear: "2026-27",
      syllabusConfirmed: false,
      createdAt: pastTs(),
      updatedAt: pastTs(),
    })
  );
});

test("Owner can create and update StudentProfile; cross-user and ghost fields fail", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTs(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).set({
      userId: ALICE_UID,
      displayName: "Aarav Sharma",
      examCategory: "NEET_UG",
      board: "",
      stream: "",
      academicYear: "2026-27",
      examDateMillis: Date.now() + 86400000 * 150,
      syllabusConfirmed: false,
      defaultWeeklyHours: 35.0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Partial update preserving createdAt
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).update({
      syllabusConfirmed: true,
      defaultWeeklyHours: 40.0,
      updatedAt: pastTs(1000),
    })
  );

  // Reject ghost field
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      isAdmin: true,
      updatedAt: pastTs(1000),
    })
  );

  // Reject immutable createdAt modification
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).update({
      createdAt: pastTs(500),
      updatedAt: pastTs(500),
    })
  );

  // Reject cross-user access
  await assertFails(bobDb.collection("users").doc(ALICE_UID).get());
  await assertFails(
    bobDb.collection("users").doc(ALICE_UID).update({
      displayName: "Hijacked",
      updatedAt: pastTs(1000),
    })
  );
});

test("Permanent syllabus hierarchy (subjects, chapters, topics) CRUD and isolation", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const bobDb = testEnv.authenticatedContext(BOB_UID).firestore();
  const created = pastTs(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_subjects").doc("sub_phy").set({
      userId: ALICE_UID,
      name: "Physics",
      examCategory: "NEET_UG",
      estimatedHours: 180.0,
      weightageNote: "45 questions in NEET UG",
      orderIndex: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_chapters").doc("chap_lom").set({
      userId: ALICE_UID,
      subjectId: "sub_phy",
      subjectName: "Physics",
      name: "Laws of Motion",
      difficulty: "MODERATE",
      estimatedHours: 14.0,
      weightageNote: "2-3 questions",
      dependencies: ["Kinematics"],
      orderIndex: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_topics").doc("top_newton").set({
      userId: ALICE_UID,
      subjectId: "sub_phy",
      subjectName: "Physics",
      chapterId: "chap_lom",
      chapterName: "Laws of Motion",
      name: "Newton's Second Law & Free Body Diagrams",
      subtopics: ["Momentum", "Impulse", "Pulley systems"],
      status: "NOT_STARTED",
      estimatedMinutes: 90,
      targetQuestions: 50,
      attemptedQuestions: 0,
      correctQuestions: 0,
      incorrectQuestions: 0,
      unattemptedQuestions: 0,
      pyqsTarget: 15,
      pyqsCompleted: 0,
      revisionStage: 0,
      confidenceScore: 3,
      orderIndex: 0,
      createdAt: created,
      updatedAt: created,
    })
  );

  // Update topic status and question practice counts
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_topics").doc("top_newton").update({
      status: "COMPLETED",
      attemptedQuestions: 40,
      correctQuestions: 32,
      incorrectQuestions: 8,
      revisionStage: 1,
      nextRevisionDateKey: "2026-12-15",
      updatedAt: pastTs(1000),
    })
  );

  // Owner list queries succeed
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_subjects").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_chapters").get());
  await assertSucceeds(aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_topics").get());

  // Cross-user list/read denied
  await assertFails(bobDb.collection("users").doc(ALICE_UID).collection("syllabus_topics").get());

  // Reject `@DocumentId` id field leakage
  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("syllabus_subjects").doc("sub_bad").set({
      id: "sub_bad",
      userId: ALICE_UID,
      name: "Chemistry",
      examCategory: "NEET_UG",
      estimatedHours: 120,
      orderIndex: 1,
      createdAt: created,
      updatedAt: created,
    })
  );
});

test("Roadmap, Timetable, StudySessions, Tests (terminal lock), WeeklyPlans (no delete), and SleepLogs", async () => {
  const aliceDb = testEnv.authenticatedContext(ALICE_UID).firestore();
  const created = pastTs(5000);

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("roadmap_phases").doc("phase_1").set({
      userId: ALICE_UID,
      phaseNumber: 1,
      title: "Phase 1 – Concept Building",
      description: "Complete core syllabus with lectures and NCERT.",
      startDateKey: "2026-12-14",
      endDateKey: "2027-02-28",
      estimatedHours: 320,
      focusSubjects: ["Physics", "Chemistry", "Biology"],
      keyMilestones: ["Finish Mechanics", "Finish Human Physiology"],
      strategySummary: "Daily concept building + 40 MCQs",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("timetable_tasks").doc("task_1").set({
      userId: ALICE_UID,
      weekStartKey: "2026-12-14",
      dateKey: "2026-12-14",
      startTime: "08:00",
      endTime: "09:00",
      subjectName: "Physics",
      chapterName: "Laws of Motion",
      topicName: "Newton's Second Law",
      activityType: "LECTURE",
      estimatedMinutes: 60,
      priority: "HIGH",
      status: "PENDING",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("study_sessions").doc("sess_1").set({
      userId: ALICE_UID,
      mode: "STOPWATCH",
      dateKey: "2026-12-14",
      weekStartKey: "2026-12-14",
      subjectName: "Physics",
      startedAtEpochMs: Date.now() - 3600000,
      endedAtEpochMs: Date.now() - 1000,
      durationSeconds: 3599,
      lapSeconds: [1200, 2400],
      createdAt: created,
      updatedAt: created,
    })
  );

  // AcademicTest: create, submit as COMPLETED, then verify terminal lock blocks answer/mark tampering
  const testRef = aliceDb.collection("users").doc(ALICE_UID).collection("tests").doc("test_1");
  await assertSucceeds(
    testRef.set({
      userId: ALICE_UID,
      title: "Laws of Motion Chapter Test",
      testType: "CHAPTER_TEST",
      examCategory: "NEET_UG",
      subjectName: "Physics",
      chaptersIncluded: ["Laws of Motion"],
      totalQuestions: 10,
      maxMarks: 40,
      durationMinutes: 15,
      positiveMarks: 4,
      negativeMarks: 1,
      scheduledDateKey: "2026-12-14",
      status: "SCHEDULED",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertSucceeds(
    testRef.update({
      status: "COMPLETED",
      marksObtained: 31,
      correctCount: 8,
      incorrectCount: 1,
      unattemptedCount: 1,
      accuracyPercent: 88.9,
      weakTopics: ["Pulley constraints"],
      recommendedRevision: "Revise constrained motion within 24 hours.",
      updatedAt: pastTs(1000),
    })
  );

  // Terminal state lock: modifying marksObtained after COMPLETED fails
  await assertFails(
    testRef.update({
      marksObtained: 40,
      updatedAt: pastTs(500),
    })
  );

  // WeeklyPlan: create, update, and verify permanent history cannot be deleted
  const weekRef = aliceDb.collection("users").doc(ALICE_UID).collection("weekly_plans").doc("week_2026_12_14");
  await assertSucceeds(
    weekRef.set({
      userId: ALICE_UID,
      weekStartKey: "2026-12-14",
      plannedTotalHours: 30,
      dailyPlannedHours: { MON: 4, TUE: 4, WED: 4, THU: 4, FRI: 4, SAT: 5, SUN: 5 },
      plannedQuestionsCount: 300,
      actualHours: 0,
      aiReportGenerated: false,
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(weekRef.delete());

  // SleepLog: create & reject tampered future timestamp
  await assertSucceeds(
    aliceDb.collection("users").doc(ALICE_UID).collection("sleep_logs").doc("sleep_2026_12_14").set({
      userId: ALICE_UID,
      dateKey: "2026-12-14",
      bedtime: "23:00",
      wakeTime: "06:30",
      durationMinutes: 450,
      napMinutes: 20,
      qualityRating: 4,
      wakingMood: "Refreshed",
      dreamOrRestNotes: "Woke up energized before morning Physics block.",
      createdAt: created,
      updatedAt: created,
    })
  );

  await assertFails(
    aliceDb.collection("users").doc(ALICE_UID).collection("sleep_logs").doc("sleep_future").set({
      userId: ALICE_UID,
      dateKey: "2026-12-15",
      bedtime: "23:00",
      wakeTime: "06:30",
      durationMinutes: 450,
      qualityRating: 4,
      createdAt: new Date(Date.now() + 60000),
      updatedAt: new Date(Date.now() + 60000),
    })
  );
});

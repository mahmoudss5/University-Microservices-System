// Last-seat race: two students try to take the LAST seat of a course at the same moment.
//
// Expected result in every round:
//   - exactly one student is enrolled (HTTP 200/201)
//   - the other one is rejected with 409 "Course is full"
//   - the course ends with enrolledCount == maxStudents == 1
//
// The test is self-contained: setup() logs in as a teacher, creates one fresh course with
// maxStudents = 1 per round, and registers RACERS new students. Both VUs wait for the same
// start timestamp and then fire their enrollment request at the same instant.
//
// Run (from performance/academic):
//   k6 run last-seat-race.js
// Options: BASE_URL, TEACHER_EMAIL, TEACHER_PASSWORD, DEPARTMENT_NAME, RACERS (default 2),
//          ROUNDS (default 10), CLEANUP (default true)

import http from "k6/http";
import { check, sleep } from "k6";
import { Counter } from "k6/metrics";

const BASE_URL = (__ENV.BASE_URL || "http://localhost:8080").replace(/\/$/, "");
const TEACHER_EMAIL = __ENV.TEACHER_EMAIL || "sara.teacher@university.test";
const TEACHER_PASSWORD = __ENV.TEACHER_PASSWORD || "test1234";
const DEPARTMENT_NAME = __ENV.DEPARTMENT_NAME || "Computer_Science";
const RACERS = Math.max(2, Number(__ENV.RACERS || 2));
const ROUNDS = Math.max(1, Number(__ENV.ROUNDS || 10));
const CLEANUP = (__ENV.CLEANUP || "true") !== "false";
const ROUND_GAP_MS = 1500; // time between rounds, so each round is a clean race
const SNAPSHOT_WAIT_SECONDS = 90; // IAM -> Academic user sync (Kafka, or the 60s bootstrapper)

const raceSuccesses = new Counter("race_successes");
const raceFullRejections = new Counter("race_full_rejections");
const raceUnexpected = new Counter("race_unexpected_responses");
const roundsConsistent = new Counter("race_rounds_consistent");
const roundsOversold = new Counter("race_rounds_oversold");
const roundsInconsistent = new Counter("race_rounds_inconsistent");

export const options = {
  scenarios: {
    last_seat_race: {
      executor: "per-vu-iterations",
      exec: "race",
      vus: RACERS,
      iterations: ROUNDS,
      maxDuration: `${Math.ceil((ROUNDS * ROUND_GAP_MS) / 1000) + 60}s`,
    },
  },
  setupTimeout: `${SNAPSHOT_WAIT_SECONDS + 60}s`,
  thresholds: {
    // one winner per round, everyone else gets "Course is full"
    race_successes: [`count==${ROUNDS}`],
    race_full_rejections: [`count==${ROUNDS * (RACERS - 1)}`],
    race_unexpected_responses: ["count==0"],
    // checked after the race against the course itself
    race_rounds_oversold: ["count==0"],
    race_rounds_inconsistent: ["count==0"],
  },
};

const json = { "Content-Type": "application/json" };
const auth = (token) => ({ ...json, Authorization: `Bearer ${token}` });

function login(email, password) {
  const res = http.post(`${BASE_URL}/api/auth/login`, JSON.stringify({ email, password }), { headers: json });
  check(res, { "login 200": (r) => r.status === 200 });
  if (res.status !== 200) throw new Error(`Login failed for ${email}: ${res.status} ${res.body}`);
  return res.json();
}

function registerStudent(runId, index) {
  const username = `race_${runId}_${index}`;
  const res = http.post(
    `${BASE_URL}/api/auth/register`,
    JSON.stringify({ username, email: `${username}@race.test`, password: "race-pass-123" }),
    { headers: json },
  );
  check(res, { "register student 200/201": (r) => r.status === 200 || r.status === 201 });
  if (res.status !== 200 && res.status !== 201) {
    throw new Error(`Register ${username} failed: ${res.status} ${res.body}`);
  }
  const body = res.json();
  return { id: body.userId, token: body.token, username };
}

function createOneSeatCourse(teacherToken, runId, round) {
  const today = new Date();
  const end = new Date(today.getTime() + 90 * 24 * 3600 * 1000);
  const res = http.post(
    `${BASE_URL}/api/courses`,
    JSON.stringify({
      name: `Last seat race ${runId} #${round}`,
      description: "Disposable course created by the k6 last-seat race test",
      courseCode: `RACE${runId}${round}`.slice(0, 20),
      startDate: today.toISOString().slice(0, 10),
      endDate: end.toISOString().slice(0, 10),
      departmentName: DEPARTMENT_NAME,
      creditHours: 1,
      maxStudents: 1,
    }),
    { headers: auth(teacherToken) },
  );
  check(res, { "create course 200": (r) => r.status === 200 });
  if (res.status !== 200) throw new Error(`Create course failed: ${res.status} ${res.body}`);
  return res.json("id");
}

// Enrolling into a course id that doesn't exist has no side effects. The service checks the
// student snapshot first, so the error message tells us whether Academic already knows the student.
function waitForSnapshot(student) {
  for (let i = 0; i < SNAPSHOT_WAIT_SECONDS; i++) {
    const res = http.post(
      `${BASE_URL}/api/enrolled-courses`,
      JSON.stringify({ studentId: student.id, courseId: 999999999 }),
      { headers: auth(student.token), tags: { name: "snapshot_probe" } },
    );
    if (!String(res.body || "").includes("user snapshot")) return;
    sleep(1);
  }
  throw new Error(`Student ${student.id} never reached Academic's user snapshot`);
}

function getCourse(token, courseId) {
  const res = http.get(`${BASE_URL}/api/courses/${courseId}`, { headers: auth(token) });
  return res.status === 200 ? res.json() : null;
}

export function setup() {
  roundsOversold.add(0);
  roundsInconsistent.add(0);
  raceUnexpected.add(0);

  const runId = String(Date.now()).slice(-7);
  const teacher = login(TEACHER_EMAIL, TEACHER_PASSWORD);

  const students = [];
  for (let i = 0; i < RACERS; i++) students.push(registerStudent(runId, i));
  students.forEach(waitForSnapshot);

  const courseIds = [];
  for (let r = 0; r < ROUNDS; r++) {
    const courseId = createOneSeatCourse(teacher.token, runId, r);
    const course = getCourse(teacher.token, courseId);
    if (!course || course.maxStudents - course.enrolledCount !== 1) {
      throw new Error(`Course ${courseId} does not have exactly one free seat`);
    }
    courseIds.push(courseId);
  }

  // Every VU fires round r at exactly startAt + r * ROUND_GAP_MS
  const startAt = Date.now() + 3000;
  console.log(`run ${runId}: ${RACERS} students racing for 1 seat in ${ROUNDS} courses: ${courseIds.join(",")}`);
  return { runId, teacherToken: teacher.token, students, courseIds, startAt };
}

export function race(data) {
  const round = __ITER;
  const student = data.students[__VU - 1];
  const courseId = data.courseIds[round];

  // Line all VUs up on the same instant
  const waitMs = data.startAt + round * ROUND_GAP_MS - Date.now();
  if (waitMs > 0) sleep(waitMs / 1000);

  const res = http.post(
    `${BASE_URL}/api/enrolled-courses`,
    JSON.stringify({ studentId: student.id, courseId }),
    { headers: auth(student.token), tags: { name: "enroll_last_seat" } },
  );

  if (res.status === 200 || res.status === 201) {
    raceSuccesses.add(1);
  } else if (res.status === 409) {
    raceFullRejections.add(1);
  } else {
    raceUnexpected.add(1);
    console.warn(`round ${round} student ${student.id}: unexpected ${res.status} ${res.body}`);
  }
  check(res, { "enroll got 2xx or 409 (Course is full)": (r) => [200, 201, 409].includes(r.status) });
}

export function teardown(data) {
  data.courseIds.forEach((courseId, round) => {
    const course = getCourse(data.teacherToken, courseId);
    const enrolled = http.get(`${BASE_URL}/api/enrolled-courses/course/${courseId}`, {
      headers: auth(data.teacherToken),
    });
    const enrollments = enrolled.status === 200 ? enrolled.json() : [];

    if (!course) {
      roundsInconsistent.add(1);
      console.warn(`round ${round}: could not read course ${courseId}`);
    } else if (course.enrolledCount > course.maxStudents || enrollments.length > course.maxStudents) {
      roundsOversold.add(1);
      console.warn(`round ${round}: OVERSOLD course ${courseId} enrolledCount=${course.enrolledCount} enrollments=${enrollments.length}`);
    } else if (course.enrolledCount !== enrollments.length) {
      roundsInconsistent.add(1);
      console.warn(`round ${round}: course ${courseId} enrolledCount=${course.enrolledCount} but enrollments=${enrollments.length}`);
    } else {
      roundsConsistent.add(1);
    }

    if (CLEANUP) {
      enrollments.forEach((e) =>
        http.del(`${BASE_URL}/api/enrolled-courses/drop?studentId=${e.studentId}&courseId=${courseId}`, null, {
          headers: auth(data.teacherToken),
        }),
      );
      http.del(`${BASE_URL}/api/courses/${courseId}`, null, { headers: auth(data.teacherToken) });
    }
  });
}

export function handleSummary(data) {
  const count = (name) => (data.metrics[name] ? data.metrics[name].values.count : 0);
  const thresholdsOk = Object.values(data.metrics)
    .filter((m) => m.thresholds)
    .every((m) => Object.values(m.thresholds).every((t) => t.ok));
  const report = {
    test: "last-seat race",
    rounds: ROUNDS,
    racersPerRound: RACERS,
    successes: count("race_successes"),
    fullRejections: count("race_full_rejections"),
    unexpectedResponses: count("race_unexpected_responses"),
    roundsConsistent: count("race_rounds_consistent"),
    roundsOversold: count("race_rounds_oversold"),
    roundsInconsistent: count("race_rounds_inconsistent"),
    passed: thresholdsOk,
  };
  return {
    stdout:
      `\nLast-seat race: ${report.passed ? "PASSED" : "FAILED"}\n` +
      `  rounds=${report.rounds} racers/round=${report.racersPerRound}\n` +
      `  winners=${report.successes} (expected ${ROUNDS})  "course is full"=${report.fullRejections} (expected ${ROUNDS * (RACERS - 1)})  unexpected=${report.unexpectedResponses}\n` +
      `  rounds consistent=${report.roundsConsistent} oversold=${report.roundsOversold} inconsistent=${report.roundsInconsistent}\n`,
    "results/last-seat-summary.json": JSON.stringify(report, null, 2),
  };
}

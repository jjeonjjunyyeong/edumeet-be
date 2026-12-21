import http from 'k6/http';
import exec from 'k6/execution';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:18080';
const PASSWORD = 'perf1234!';
const CLASS_COUNT = 20;
const STUDENTS_PER_CLASS = 30;
const ASSIGNMENTS_PER_CLASS = 30;

export const options = {
    scenarios: {
        seed: { executor: 'shared-iterations', vus: 1, iterations: 1, maxDuration: '3h' },
    },
};

const pad = (n, width) => String(n).padStart(width, '0');

function expectStatus(res, status, what) {
    if (res.status !== status || !res.body) {
        exec.test.abort(`${what}: ${res.status} ${res.body}`);
    }
}

function post(path, body, token) {
    const headers = { 'Content-Type': 'application/json' };
    if (token) {
        headers.Authorization = `Bearer ${token}`;
    }
    return http.post(`${BASE_URL}${path}`, JSON.stringify(body), { headers });
}

function login(email) {
    const res = post('/api/v1/members/login', { email, password: PASSWORD });
    expectStatus(res, 200, `로그인 ${email}`);
    return res.json('accessToken');
}

function createAssignments(classId, token) {
    const ownerEmail = `owner${pad(classId, 2)}@perf.edumeet.local`;
    const ids = [];
    for (let a = 1; a <= ASSIGNMENTS_PER_CLASS; a++) {
        const res = post(
            `/api/v1/class/${classId}/assignments`,
            {
                title: `과제 ${pad(a, 2)}`,
                description: `클래스 ${classId}의 ${a}번째 과제`,
                createdByEmail: ownerEmail,
                createdByName: `방장${pad(classId, 2)}`,
                attachmentFiles: [],
            },
            token,
        );
        expectStatus(res, 201, `과제 생성 ${classId}-${a}`);
        ids.push(res.json());
    }
    return ids;
}

function submitAll(classId, student, assignmentIds) {
    const email = `student${pad(student, 3)}@perf.edumeet.local`;
    const token = login(email);
    for (const assignmentId of assignmentIds) {
        const res = post(
            `/api/v1/class/${classId}/submissions/assignment/${assignmentId}`,
            {
                classMemberEmail: email,
                classMemberName: `학생${pad(student, 3)}`,
                content: `${assignmentId}번 과제 제출`,
                attachmentFiles: [1, 2].map((ord) => ({
                    uuid: `00000000-0000-4000-9000-${pad(assignmentId, 5)}${pad(student, 3)}${pad(ord, 4)}`,
                    fileName: `submission-${assignmentId}-${student}-${ord}.pdf`,
                    ord,
                    img: false,
                    fileSize: 102400,
                    contentType: 'application/pdf',
                    domain: 'submission',
                    uploadedBy: email,
                })),
            },
            token,
        );
        expectStatus(res, 201, `제출 ${assignmentId} ${email}`);
    }
}

export default function () {
    for (let classId = 1; classId <= CLASS_COUNT; classId++) {
        const assignmentIds = createAssignments(classId, login(`owner${pad(classId, 2)}@perf.edumeet.local`));
        for (let i = 1; i <= STUDENTS_PER_CLASS; i++) {
            submitAll(classId, (classId - 1) * STUDENTS_PER_CLASS + i, assignmentIds);
        }
    }
}

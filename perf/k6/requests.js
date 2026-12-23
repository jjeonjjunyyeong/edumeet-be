import http from 'k6/http';
import exec from 'k6/execution';
import { check } from 'k6';
import { Counter } from 'k6/metrics';

const BASE_URL = __ENV.BASE_URL || 'http://127.0.0.1:18080';
const CLASS = '/api/v1/class/1';
const OWNER = 'owner01@perf.edumeet.local';
const STUDENT = 'student001@perf.edumeet.local';

const completed = new Counter('completed');

const randomBetween = (min, max) => min + Math.floor(Math.random() * (max - min + 1));

// 글 1~50은 첨부가 없고 51~100은 2개씩 있다
export const PATHS = {
    '1': () => `${CLASS}/boards/${randomBetween(1, 100)}`,
    '1a': () => `${CLASS}/boards/${randomBetween(1, 50)}`,
    '1b': () => `${CLASS}/boards/${randomBetween(51, 100)}`,
    '2a': () => `${CLASS}/boards?page=1&size=10`,
    '2b': () => `${CLASS}/boards?page=500&size=10`,
    '2c': () => `${CLASS}/boards?page=1&size=10&type=tc&keyword=${encodeURIComponent('후기')}`,
    '3': () => `${CLASS}/boards/1/replies/hierarchical?page=1&size=10`,
    '4a': () => `${CLASS}/assignments`,
    '4b': () => `${CLASS}/assignments/1`,
    '4c': () => `${CLASS}/submissions/student/${STUDENT}/assignments`,
    '5': () => '/api/v1/members/me',
    '6': () => '/api/v1/members/search?keyword=ki',
};

export function login(scenario) {
    const res = http.post(
        `${BASE_URL}/api/v1/members/login`,
        JSON.stringify({ email: scenario === '4c' ? STUDENT : OWNER, password: 'perf1234!' }),
        { headers: { 'Content-Type': 'application/json' } },
    );
    if (res.status !== 200 || !res.body) {
        exec.test.abort(`로그인: ${res.status} ${res.body}`);
    }
    return res.json('accessToken');
}

// 토큰이 붙은 요청의 예외는 본문이 빈 200으로 나오므로 본문까지 본다
export function get(path, token) {
    const res = http.get(`${BASE_URL}${path}`, { headers: { Authorization: `Bearer ${token}` } });
    const ok = check(res, { '200이고 본문이 있다': (r) => r.status === 200 && !!r.body });
    return ok ? res : null;
}

// 측정 시간이 끝난 뒤에 완료된 요청을 처리량에 넣으면 느린 요청일수록 부풀려진다
export function getWithin(seconds, path, token) {
    get(path, token);
    if (Date.now() - exec.scenario.startTime <= seconds * 1000) {
        completed.add(1);
    }
}

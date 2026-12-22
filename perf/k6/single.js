import { PATHS, getWithin, login } from './requests.js';

const SCENARIO = __ENV.SCENARIO;
const SECONDS = Number(__ENV.SECONDS || 60);

if (!PATHS[SCENARIO]) {
    throw new Error(`SCENARIO는 ${Object.keys(PATHS).join(', ')} 중 하나`);
}

export const options = {
    scenarios: {
        measure: { executor: 'constant-vus', vus: 20, duration: `${SECONDS}s` },
    },
    // setup의 로그인을 빼고 집계하려고 시나리오 이름으로 거른다
    thresholds: {
        // 1b는 동시 조회에서 데드락이 나므로(#48) 멈추지 않고 오류율을 적는다
        'checks{scenario:measure}': [SCENARIO === '1b' ? 'rate>=0' : 'rate==1'],
        'http_req_duration{scenario:measure}': ['p(95)>=0'],
        'completed{scenario:measure}': ['count>=0'],
    },
};

export const setup = () => login(SCENARIO);

export default function (token) {
    getWithin(SECONDS, PATHS[SCENARIO](), token);
}

// p50(ms) p95(ms) 처리량(req/s) 오류율(%)
export function handleSummary({ metrics }) {
    const duration = metrics['http_req_duration{scenario:measure}'].values;
    const count = metrics['completed{scenario:measure}'].values.count;
    const errors = (1 - metrics['checks{scenario:measure}'].values.rate) * 100;
    const row = [duration.med, duration['p(95)'], count / SECONDS, errors].map((v) => v.toFixed(1));
    return { stdout: `${row.join('\t')}\n` };
}

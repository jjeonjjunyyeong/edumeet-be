import exec from 'k6/execution';
import { sleep } from 'k6';
import { Trend } from 'k6/metrics';
import { PATHS, get, getWithin, login } from './requests.js';

const STAGES = (__ENV.STAGES || '10,50,100,200').split(',').map(Number);
const SECONDS = Number(__ENV.SECONDS || 60);
// k6의 요청 제한 시간과 같게 두어 느린 요청이 잘리지 않게 한다
const GRACEFUL_STOP = 60;
const MIX = ['1', '2a', '3', '4a'];

const active = new Trend('pool_active');
const pending = new Trend('pool_pending');

const scenarios = {};
const thresholds = {};
STAGES.forEach((vus, i) => {
    // 앞 단계의 남은 요청이 끝난 뒤 다음 단계를 시작한다
    const common = {
        executor: 'constant-vus',
        startTime: `${i * (SECONDS + GRACEFUL_STOP)}s`,
        duration: `${SECONDS}s`,
        gracefulStop: `${GRACEFUL_STOP}s`,
    };
    scenarios[`load_${vus}`] = { ...common, vus, exec: 'load' };
    scenarios[`pool_${vus}`] = { ...common, vus: 1, exec: 'pool' };
    thresholds[`checks{scenario:load_${vus}}`] = ['rate>=0'];
    thresholds[`http_req_duration{scenario:load_${vus}}`] = ['p(95)>=0'];
    thresholds[`completed{scenario:load_${vus}}`] = ['count>=0'];
    thresholds[`pool_active{scenario:pool_${vus}}`] = ['max>=0'];
    thresholds[`pool_pending{scenario:pool_${vus}}`] = ['max>=0'];
});

export const options = { scenarios, thresholds };

export const setup = () => login('8');

export function load(token) {
    const turn = exec.vu.idInTest + exec.vu.iterationInScenario;
    getWithin(SECONDS, PATHS[MIX[turn % MIX.length]](), token);
}

export function pool(token) {
    for (const [name, trend] of [['active', active], ['pending', pending]]) {
        const res = get(`/actuator/metrics/hikaricp.connections.${name}`, token);
        if (res) {
            trend.add(res.json('measurements.0.value'));
        }
    }
    sleep(1);
}

// 동시 사용자 p50(ms) p95(ms) 처리량(req/s) 오류율(%) 사용 중 커넥션(최대) 대기(중앙값) 대기(최대)
export function handleSummary({ metrics }) {
    const rows = STAGES.map((vus) => {
        const values = (name) => metrics[name].values;
        const duration = values(`http_req_duration{scenario:load_${vus}}`);
        return [
            duration.med,
            duration['p(95)'],
            values(`completed{scenario:load_${vus}}`).count / SECONDS,
            (1 - values(`checks{scenario:load_${vus}}`).rate) * 100,
            values(`pool_active{scenario:pool_${vus}}`).max,
            values(`pool_pending{scenario:pool_${vus}}`).med,
            values(`pool_pending{scenario:pool_${vus}}`).max,
        ].reduce((row, v) => `${row}\t${v.toFixed(1)}`, String(vus));
    });
    return { stdout: `${rows.join('\n')}\n` };
}

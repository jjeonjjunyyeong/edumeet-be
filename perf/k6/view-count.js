import { get, login } from './requests.js';

export const options = {
    scenarios: {
        views: { executor: 'shared-iterations', vus: 50, iterations: 1000 },
    },
    thresholds: { checks: ['rate==1'], iterations: ['count==1000'] },
};

export const setup = () => login('9');

export default function (token) {
    get('/api/v1/class/1/boards/1', token);
}

export const handleSummary = () => ({});

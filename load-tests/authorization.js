import http from 'k6/http';
import exec from 'k6/execution';
import { Rate, Trend } from 'k6/metrics';
import { authorizationRequest, createFixture, decision } from './requests.js';

const authorizationClientMs = new Trend('authorization_client_ms', true);
const unexpectedDecision = new Rate('unexpected_authorization_decision');
const rate = Number(__ENV.RPS || 100);
const accountCount = Number(__ENV.ACCOUNTS || 16);

export const options = {
  scenarios: {
    authorization: {
      executor: 'constant-arrival-rate',
      rate,
      timeUnit: '1s',
      duration: __ENV.DURATION || '30s',
      preAllocatedVUs: Number(__ENV.VUS || Math.max(10, Math.ceil(rate * 0.1))),
    },
  },
  thresholds: {
    authorization_client_ms: [`p(99)<${Number(__ENV.P99_MS || 50)}`],
    'http_req_failed{kind:authorization}': ['rate<0.001'],
    unexpected_authorization_decision: ['rate==0'],
    dropped_iterations: ['count==0'],
  },
  summaryTrendStats: ['avg', 'max', 'p(50)', 'p(95)', 'p(99)'],
};

export function setup() {
  if (!Number.isInteger(accountCount) || accountCount < 1 || accountCount > 1000) {
    throw new Error('ACCOUNTS must be an integer between 1 and 1000');
  }
  const run = `BENCH-${Date.now()}`;
  const cards = Array.from({ length: accountCount }, (_, account) => createFixture(`${run}-${account}`).cardId);
  return { run, cards };
}

export default function authorize({ run, cards }) {
  const iteration = exec.scenario.iterationInTest;
  const card = cards[iteration % cards.length];
  const request = authorizationRequest(`auth_${run}_${iteration}`, card, 100);
  const startedAt = Date.now();
  const response = http.request(request.method, request.url, request.body, request.params);
  authorizationClientMs.add(Date.now() - startedAt);
  unexpectedDecision.add(decision(response) !== 'APPROVED');
}

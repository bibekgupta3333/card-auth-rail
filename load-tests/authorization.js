import http from 'k6/http';
import exec from 'k6/execution';
import { Rate, Trend } from 'k6/metrics';
import { authorizationRequest, createFixtures, decision } from './requests.js';

const authorizationClientMs = new Trend('authorization_client_ms', true);
const unexpectedDecision = new Rate('unexpected_authorization_decision');
const rate = positiveInteger('RPS', 100, 10000);
const accountCount = positiveInteger('ACCOUNTS', 16, 5000);
const duration = __ENV.DURATION || '30s';
const measurementSeconds = durationSeconds(duration, 'DURATION');
const warmup = __ENV.WARMUP || '10s';
const warmupSeconds = durationSeconds(warmup, 'WARMUP');
const warmupRate = positiveInteger('WARMUP_RPS', Math.min(rate, 250), rate);
const limitMs = positiveInteger('P99_MS', 50);
const allocatedVus = positiveInteger('VUS', Math.max(10, Math.ceil(rate * Math.max(150, 3 * limitMs) / 1000)));
const expectedIterations = Math.floor(rate * measurementSeconds);
const drainSeconds = 6;

if (!expectedIterations) {
  throw new Error('DURATION and RPS must schedule at least one authorization.');
}

const measuredScenario = {
  executor: 'constant-arrival-rate',
  rate,
  timeUnit: '1s',
  duration,
  preAllocatedVUs: allocatedVus,
  gracefulStop: `${drainSeconds}s`,
  startTime: warmupSeconds > 0 ? `${Math.round((warmupSeconds + drainSeconds) * 1000)}ms` : '0s',
};

export const options = {
  setupTimeout: '5m',
  batch: 16,
  batchPerHost: 16,
  scenarios: {
    ...(warmupSeconds > 0 ? {
      warmup: {
        ...measuredScenario,
        rate: warmupRate,
        duration: warmup,
        preAllocatedVUs: Math.min(allocatedVus, Math.max(10, Math.ceil(warmupRate * 0.15))),
        startTime: '0s',
      },
    } : {}),
    authorization: measuredScenario,
  },
  thresholds: {
    authorization_client_ms: [`p(99)<${limitMs}`],
    'http_req_duration{scenario:authorization,kind:authorization}': [`p(99)<${limitMs}`],
    'http_req_failed{scenario:authorization,kind:authorization}': ['rate<0.001'],
    unexpected_authorization_decision: ['rate==0'],
    'iterations{scenario:authorization}': [`count>=${expectedIterations}`],
    'dropped_iterations{scenario:authorization}': ['count==0'],
  },
  summaryTrendStats: ['avg', 'max', 'p(50)', 'p(95)', 'p(99)'],
};

export function setup() {
  const run = `BENCH-${Date.now()}`;
  const suffixes = Array.from({ length: accountCount }, (_, account) => `${run}-${account}`);
  const cards = createFixtures(suffixes).map(fixture => fixture.cardId);
  console.log(`Authorization run ${run}: ${expectedIterations} planned at ${rate}/s for ${duration}, ${accountCount} accounts, ${allocatedVus} preallocated VUs, warm-up ${warmup} at ${warmupRate}/s`);
  return { run, cards };
}

export default function authorize({ run, cards }) {
  const scenario = exec.scenario.name;
  const iteration = exec.scenario.iterationInTest;
  const card = cards[iteration % cards.length];
  const request = authorizationRequest(`auth_${run}_${scenario}_${iteration}`, card, 100);
  request.params.timeout = '5s';
  const startedAt = Date.now();
  const response = http.request(request.method, request.url, request.body, request.params);
  if (scenario === 'authorization') {
    authorizationClientMs.add(Date.now() - startedAt);
    unexpectedDecision.add(decision(response) !== 'APPROVED');
  }
}

function positiveInteger(name, fallback, max = Number.MAX_SAFE_INTEGER) {
  const value = Number(__ENV[name] || fallback);
  if (!Number.isSafeInteger(value) || value < 1 || value > max) {
    throw new Error(`${name} must be an integer between 1 and ${max}.`);
  }
  return value;
}

function durationSeconds(value, name) {
  const units = { h: 3600, m: 60, s: 1, ms: 0.001 };
  const parts = Array.from(value.matchAll(/(\d+(?:\.\d+)?)(ms|h|m|s)/g));
  if (!parts.length || parts.map(part => part[0]).join('') !== value) {
    throw new Error(`${name} must be a duration such as 30s or 1m30s.`);
  }
  return parts.reduce((seconds, [, quantity, unit]) => seconds + Number(quantity) * units[unit], 0);
}

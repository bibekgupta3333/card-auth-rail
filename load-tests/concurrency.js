import { check } from 'k6';
import http from 'k6/http';
import exec from 'k6/execution';
import { authorizationRequest, createFixture, decision, responseField, send } from './requests.js';

const races = Number(__ENV.RACES || 20);

export const options = {
  scenarios: {
    races: {
      executor: 'shared-iterations',
      vus: Math.min(4, races),
      iterations: races,
      maxDuration: '60s',
    },
  },
  thresholds: { checks: ['rate==1'], iterations: [`count==${races}`] },
};

export function setup() {
  return { run: `RACE-${Date.now()}` };
}

export default function race({ run }) {
  const suffix = `${run}-${exec.scenario.iterationInTest}`;
  const { accountId, cardId } = createFixture(suffix, 10000);
  const a = authorizationRequest(`auth_${suffix}_A`, cardId, 8000);
  const b = authorizationRequest(`auth_${suffix}_B`, cardId, 8000);
  const [first, second] = http.batch([a, b]);
  const approved = [first, second].filter((response) => decision(response) === 'APPROVED');
  const declines = [first, second].filter((response) => decision(response) === 'DECLINED');
  check([approved, declines], {
    'exactly one reservation during the race': ([winners, losers]) => winners.length === 1 && losers.length === 1,
  });

  const winner = decision(first) === 'APPROVED' ? a : b;
  const original = decision(first) === 'APPROVED' ? first : second;
  const replay = http.request(winner.method, winner.url, winner.body, winner.params);
  const altered = { ...JSON.parse(winner.body), amountMinor: 7000 };
  const conflict = http.request(winner.method, winner.url, JSON.stringify(altered), winner.params);
  const balance = send('GET', `/accounts/${accountId}/balance`);
  check(replay, {
    'identical replay returns the original approval': (response) => decision(response) === 'APPROVED'
      && responseField(response, 'authorizationId') === responseField(original, 'authorizationId')
      && responseField(response, 'reservedAmountMinor') === 8000,
  });
  check(conflict, { 'id reuse with a new amount returns 409': (response) => response.status === 409 });
  check(balance, {
    'exactly $20 remains available': (response) => response.status === 200
      && responseField(response, 'availableBalanceMinor') === 2000,
  });
}

import http from 'k6/http';

const baseUrl = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

export function createFixture(suffix, postedBalanceMinor = 1_000_000_000_000) {
  const accountId = `SYN-ACCOUNT-${suffix}`;
  const cardId = `SYN-CARD-${suffix}`;
  expectStatus('create account', send('POST', '/accounts', {
    accountId,
    postedBalanceMinor,
    currency: 'USD',
  }), 201);
  expectStatus('create card', send('POST', '/cards', { cardId, accountId }), 201);
  expectStatus('set policy', send('PUT', `/cards/${cardId}/policy`, {
    transactionLimitMinor: 1_000_000_000_000,
    dailyLimitMinor: 1_000_000_000_000,
    monthlyLimitMinor: 1_000_000_000_000,
    allowedCountries: ['US'],
    velocityLimit: 100000,
    fraudThreshold: 101,
  }), 200);
  return { accountId, cardId };
}

export function authorizationRequest(authorizationId, cardId, amountMinor) {
  return request('POST', '/authorizations', {
    authorizationId,
    cardId,
    merchantId: 'merchant_benchmark',
    merchantCategoryCode: '5734',
    amountMinor,
    currency: 'USD',
    country: 'US',
  }, 'authorization');
}

export function send(method, path, body) {
  const entry = request(method, path, body, 'fixture');
  return http.request(entry.method, entry.url, entry.body, entry.params);
}

export function decision(response) {
  if (response.status !== 200) return null;
  return responseField(response, 'decision');
}

export function responseField(response, path) {
  try {
    return response.json(path);
  } catch {
    return null;
  }
}

function request(method, path, body, kind) {
  return {
    method,
    url: `${baseUrl}/api/v1${path}`,
    body: body === undefined ? null : JSON.stringify(body),
    params: {
      headers: body === undefined ? {} : { 'Content-Type': 'application/json' },
      tags: { name: `${method} ${kind}`, kind },
    },
  };
}

function expectStatus(action, response, status) {
  if (response.status !== status) {
    throw new Error(`${action} returned ${response.status}: ${response.body}`);
  }
}

import http from 'k6/http';

const baseUrl = (__ENV.BASE_URL || 'http://localhost:8080').replace(/\/$/, '');

export function createFixture(suffix, postedBalanceMinor) {
  return createFixtures([suffix], postedBalanceMinor)[0];
}

export function createFixtures(suffixes, postedBalanceMinor = 1_000_000_000_000) {
  const fixtures = suffixes.map(suffix => ({
    accountId: `SYN-ACCOUNT-${suffix}`,
    cardId: `SYN-CARD-${suffix}`,
  }));
  for (let offset = 0; offset < fixtures.length; offset += 16) {
    const batch = fixtures.slice(offset, offset + 16);
    provision('create account', 201, batch.map(fixture => request('POST', '/accounts', {
      accountId: fixture.accountId,
      postedBalanceMinor,
      currency: 'USD',
    }, 'fixture')));
    provision('create card', 201, batch.map(fixture => request('POST', '/cards', fixture, 'fixture')));
    provision('set policy', 200, batch.map(fixture => request('PUT', `/cards/${fixture.cardId}/policy`, {
      transactionLimitMinor: 1_000_000_000_000,
      dailyLimitMinor: 1_000_000_000_000,
      monthlyLimitMinor: 1_000_000_000_000,
      allowedCountries: ['US'],
      velocityLimit: 100000,
      fraudThreshold: 101,
    }, 'fixture')));
  }
  return fixtures;
}

function provision(action, status, requests) {
  for (const response of http.batch(requests)) {
    expectStatus(action, response, status);
  }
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

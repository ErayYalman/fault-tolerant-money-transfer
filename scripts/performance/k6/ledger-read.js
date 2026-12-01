import http from 'k6/http';
import { check } from 'k6';
import { Rate, Trend } from 'k6/metrics';
import encoding from 'k6/encoding';

const TARGET = (__ENV.TARGET || 'A').toUpperCase();

const TARGETS = {
  A: 'http://localhost:8081',
  B: 'http://localhost:8082',
};

const BASE_URL = __ENV.BASE_URL || TARGETS[TARGET];

const CLIENT_ID = __ENV.K6_CLIENT_ID || 'reconciliation-service';
const CLIENT_SECRET = __ENV.K6_CLIENT_SECRET;

const TOKEN_URL =
  __ENV.K6_TOKEN_URL ||
  'http://localhost:8180/realms/money-transfer/protocol/openid-connect/token';

const FROM = __ENV.FROM || '2020-01-01T00:00:00Z';
const TO = __ENV.TO || '2100-01-01T00:00:00Z';

const PAGE_SIZE = Number(__ENV.PAGE_SIZE || 500);

const ledgerDuration = new Trend('ledger_duration', true);
const ledgerErrors = new Rate('ledger_errors');

// Her VU kendi token'ını alır ve süresi dolmadan yeniler.
let accessToken;
let tokenExpiresAt = 0;

if (!BASE_URL) {
  throw new Error('TARGET must be A or B, or BASE_URL must be provided.');
}

if (!CLIENT_SECRET) {
  throw new Error('K6_CLIENT_SECRET environment variable is required.');
}

export const options = {
  scenarios: {
    ledger_read: {
      executor: 'constant-vus',
      vus: Number(__ENV.VUS || 1),
      duration: __ENV.DURATION || '30s',
    },
  },

  summaryTrendStats: [
    'avg',
    'min',
    'med',
    'max',
    'p(90)',
    'p(95)',
    'p(99)',
  ],

  thresholds: {
    checks: ['rate>0.99'],
    ledger_errors: ['rate<0.01'],
  },
};

function getAccessToken() {
  const credentials = encoding.b64encode(
    `${CLIENT_ID}:${CLIENT_SECRET}`,
  );

  const response = http.post(
    TOKEN_URL,
    'grant_type=client_credentials',
    {
      headers: {
        Authorization: `Basic ${credentials}`,
        'Content-Type': 'application/x-www-form-urlencoded',
      },
      tags: {
        name: 'oauth_token',
      },
      timeout: '10s',
    },
  );

  const tokenRequestSucceeded = check(response, {
    'Keycloak token request succeeds': (r) => r.status === 200,
  });

  if (!tokenRequestSucceeded) {
    console.error(
      `Keycloak token request failed. HTTP status: ${response.status}`,
    );
    return null;
  }

  const body = response.json();

  if (!body.access_token) {
    console.error('Keycloak response does not contain access_token.');
    return null;
  }

  accessToken = body.access_token;

  const expiresIn = Number(body.expires_in || 300);

  tokenExpiresAt =
    Date.now() + Math.max(1, expiresIn - 30) * 1000;

  return accessToken;
}

export default function () {
  if (!accessToken || Date.now() >= tokenExpiresAt) {
    if (!getAccessToken()) {
      ledgerErrors.add(true, { target: TARGET });
      return;
    }
  }

  const query =
    `from=${encodeURIComponent(FROM)}` +
    `&to=${encodeURIComponent(TO)}` +
    `&page=0` +
    `&size=${PAGE_SIZE}`;

  const response = http.get(
    `${BASE_URL}/internal/ledger?${query}`,
    {
      headers: {
        Authorization: `Bearer ${accessToken}`,
        Accept: 'application/json',
      },
      tags: {
        name: 'ledger_query',
        target: TARGET,
      },
      timeout: '10s',
    },
  );

  const succeeded = response.status === 200;

  ledgerDuration.add(response.timings.duration, {
    target: TARGET,
  });

  ledgerErrors.add(!succeeded, {
    target: TARGET,
  });

  check(
    response,
    {
      'ledger endpoint returns HTTP 200': (r) => r.status === 200,
    },
    {
      target: TARGET,
    },
  );
}
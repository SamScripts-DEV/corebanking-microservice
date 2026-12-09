import http from 'k6/http';
import { check } from 'k6';
import { ACCOUNTS_URL } from './lib/endpoints.js';
import { seedCustomersWithAccounts } from './lib/seed.js';

const SEEDED_CUSTOMERS = 3;
const INITIAL_BALANCE = 1000;
const OK = 200;

export const options = {
  vus: 1,
  iterations: SEEDED_CUSTOMERS,
  setupTimeout: '2m',
  thresholds: {
    checks: ['rate==1.0'],
  },
};

export function setup() {
  return seedCustomersWithAccounts(SEEDED_CUSTOMERS, INITIAL_BALANCE);
}

export default function (seededAccounts) {
  const { accountNumber } = seededAccounts[__ITER % seededAccounts.length];
  const response = http.get(`${ACCOUNTS_URL}/${accountNumber}`, {
    tags: { name: 'get account' },
  });
  check(response, {
    'account is readable': (r) => r.status === OK,
    'balance matches the seed': (r) => Number(r.json('availableBalance')) === INITIAL_BALANCE,
  });
}

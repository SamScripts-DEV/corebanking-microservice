import http from 'k6/http';
import { check } from 'k6';
import { Counter } from 'k6/metrics';
import { approvalThresholds, SUMMARY_TREND_STATS, summarizeRound } from './lib/approval-criteria.js';
import { ACCOUNTS_URL, JSON_HEADERS, TRANSACTIONS_URL } from './lib/endpoints.js';
import { seedCustomersWithAccounts } from './lib/seed.js';
import { WARMUP_DURATION, warmupScenario, warmUpWith } from './lib/warmup.js';

const SCENARIO = 'hotspot';
const HOT_ACCOUNT_BALANCE = 300;
const WITHDRAWAL_AMOUNT = 1;
const WITHDRAWAL_ATTEMPTS = 500;
const CONCURRENT_USERS = 20;
const AFFORDABLE_WITHDRAWALS = Math.min(
  WITHDRAWAL_ATTEMPTS,
  HOT_ACCOUNT_BALANCE / WITHDRAWAL_AMOUNT,
);
const WARMUP_CUSTOMERS = 5;
const WARMUP_BALANCE = 1000;
const WARMUP_USERS = 10;
const CREATED = 201;
const UNPROCESSABLE_CONTENT = 422;
const INSUFFICIENT_FUNDS_CODE = 'INSUFFICIENT_FUNDS';
const CENTS_PER_UNIT = 100;
const VERIFICATION_TAGS = { phase: 'verification' };

const COMPLETED_METRIC = 'hotspot_withdrawals_completed';
const REJECTED_METRIC = 'hotspot_withdrawals_rejected_for_funds';
const UNEXPECTED_METRIC = 'hotspot_withdrawals_unexpected';
const completedWithdrawals = new Counter(COMPLETED_METRIC);
const rejectedWithdrawals = new Counter(REJECTED_METRIC);
const unexpectedWithdrawals = new Counter(UNEXPECTED_METRIC);

export const options = {
  setupTimeout: '5m',
  summaryTrendStats: SUMMARY_TREND_STATS,
  scenarios: {
    warmup: warmupScenario(WARMUP_USERS, 'warmUp'),
    [SCENARIO]: {
      executor: 'shared-iterations',
      startTime: WARMUP_DURATION,
      vus: CONCURRENT_USERS,
      iterations: WITHDRAWAL_ATTEMPTS,
      maxDuration: '3m',
    },
  },
  thresholds: {
    ...approvalThresholds(SCENARIO),
    [`checks{scenario:${SCENARIO}}`]: ['rate==1.0'],
    'checks{phase:verification}': ['rate==1.0'],
  },
};

export function setup() {
  const [hotAccount] = seedCustomersWithAccounts(1, HOT_ACCOUNT_BALANCE);
  const warmupAccounts = seedCustomersWithAccounts(WARMUP_CUSTOMERS, WARMUP_BALANCE);
  return { hotAccount, warmupAccounts };
}

export function warmUp({ warmupAccounts }) {
  warmUpWith(warmupAccounts);
}

function isRejectedForFunds(response) {
  return (
    response.status === UNPROCESSABLE_CONTENT && response.json('code') === INSUFFICIENT_FUNDS_CODE
  );
}

export default function ({ hotAccount }) {
  const response = http.post(
    TRANSACTIONS_URL,
    JSON.stringify({ accountNumber: hotAccount.accountNumber, amount: -WITHDRAWAL_AMOUNT }),
    {
      headers: JSON_HEADERS,
      tags: { name: 'withdrawal' },
      responseCallback: http.expectedStatuses(CREATED, UNPROCESSABLE_CONTENT),
    },
  );
  const rejectedForFunds = isRejectedForFunds(response);
  if (response.status === CREATED) {
    completedWithdrawals.add(1);
  } else if (rejectedForFunds) {
    rejectedWithdrawals.add(1);
  } else {
    unexpectedWithdrawals.add(1);
  }
  check(response, {
    'withdrawal is applied or rejected for funds': (r) => r.status === CREATED || rejectedForFunds,
  });
}

function toCents(amount) {
  return Math.round(Number(amount) * CENTS_PER_UNIT);
}

export function teardown({ hotAccount }) {
  const account = http.get(`${ACCOUNTS_URL}/${hotAccount.accountNumber}`, {
    tags: { ...VERIFICATION_TAGS, name: 'final balance' },
  });
  const history = http.get(`${TRANSACTIONS_URL}?accountNumber=${hotAccount.accountNumber}&size=1`, {
    tags: { ...VERIFICATION_TAGS, name: 'applied withdrawals' },
  });
  const balanceCents = toCents(account.json('availableBalance'));
  const appliedWithdrawals = history.json('page.totalElements');
  check(
    account,
    {
      'final balance equals initial minus applied withdrawals': () =>
        balanceCents ===
        toCents(HOT_ACCOUNT_BALANCE) - appliedWithdrawals * toCents(WITHDRAWAL_AMOUNT),
      'balance never goes negative': () => balanceCents >= 0,
      'every affordable withdrawal was applied': () =>
        appliedWithdrawals === AFFORDABLE_WITHDRAWALS,
    },
    VERIFICATION_TAGS,
  );
}

export function handleSummary(data) {
  return summarizeRound(data, SCENARIO, {
    counters: [COMPLETED_METRIC, REJECTED_METRIC, UNEXPECTED_METRIC],
  });
}

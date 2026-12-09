import { sleep } from 'k6';
import { approvalThresholds, SUMMARY_TREND_STATS, summarizeRound } from './lib/approval-criteria.js';
import { BANKING_OPERATIONS, performBankingOperation } from './lib/banking-operations.js';
import { seedCustomersWithAccounts } from './lib/seed.js';
import { WARMUP_DURATION, warmupScenario } from './lib/warmup.js';

const SCENARIO = 'realistic';
const SEEDED_CUSTOMERS = 50;
const INITIAL_BALANCE = 1000;
const ACCOUNTS_PER_CUSTOMER = 3;
const WARMUP_USERS = 20;
const PEAK_USERS = 40;
const RAMP_UP_SECONDS = 30;
const STEADY_SECONDS = 180;
const RAMP_DOWN_SECONDS = 30;
const MEASURED_SECONDS = RAMP_UP_SECONDS + STEADY_SECONDS + RAMP_DOWN_SECONDS;
const MIN_THINK_SECONDS = 1;
const MAX_THINK_SECONDS = 3;

export const options = {
  setupTimeout: '5m',
  summaryTrendStats: SUMMARY_TREND_STATS,
  scenarios: {
    warmup: warmupScenario(WARMUP_USERS),
    [SCENARIO]: {
      executor: 'ramping-vus',
      startTime: WARMUP_DURATION,
      startVUs: 0,
      stages: [
        { duration: `${RAMP_UP_SECONDS}s`, target: PEAK_USERS },
        { duration: `${STEADY_SECONDS}s`, target: PEAK_USERS },
        { duration: `${RAMP_DOWN_SECONDS}s`, target: 0 },
      ],
      gracefulRampDown: '10s',
    },
  },
  thresholds: {
    ...approvalThresholds(SCENARIO, { operations: BANKING_OPERATIONS }),
    [`checks{scenario:${SCENARIO}}`]: ['rate>0.99'],
  },
};

export function setup() {
  return seedCustomersWithAccounts(SEEDED_CUSTOMERS, INITIAL_BALANCE, ACCOUNTS_PER_CUSTOMER);
}

export default function (seededAccounts) {
  performBankingOperation(seededAccounts);
  sleep(MIN_THINK_SECONDS + Math.random() * (MAX_THINK_SECONDS - MIN_THINK_SECONDS));
}

export function handleSummary(data) {
  return summarizeRound(data, SCENARIO, { measuredSeconds: MEASURED_SECONDS });
}

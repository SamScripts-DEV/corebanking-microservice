import exec from 'k6/execution';
import { approvalThresholds, SUMMARY_TREND_STATS, summarizeRound } from './lib/approval-criteria.js';
import { performBankingOperation } from './lib/banking-operations.js';
import { seedCustomersWithAccounts } from './lib/seed.js';
import { WARMUP_DURATION, warmupScenario, warmUpWith } from './lib/warmup.js';

const SCENARIO = 'stress';
const SEEDED_CUSTOMERS = 50;
const INITIAL_BALANCE = 1000;
const ACCOUNTS_PER_CUSTOMER = 3;
const WARMUP_USERS = 20;
const LOAD_LEVELS = [25, 50, 75, 100, 150, 200];
const LEVEL_SECONDS = 40;
const MEASURED_SECONDS = LOAD_LEVELS.length * LEVEL_SECONDS;
const PRE_ALLOCATED_USERS = 20;
const MAX_USERS = 120;
const MILLIS_PER_SECOND = 1000;

export const options = {
  setupTimeout: '5m',
  summaryTrendStats: SUMMARY_TREND_STATS,
  scenarios: {
    warmup: warmupScenario(WARMUP_USERS, 'warmUp'),
    [SCENARIO]: {
      executor: 'ramping-arrival-rate',
      startTime: WARMUP_DURATION,
      startRate: LOAD_LEVELS[0],
      timeUnit: '1s',
      preAllocatedVUs: PRE_ALLOCATED_USERS,
      maxVUs: MAX_USERS,
      stages: LOAD_LEVELS.flatMap((level) => [
        { target: level, duration: '0s' },
        { target: level, duration: `${LEVEL_SECONDS}s` },
      ]),
    },
  },
  thresholds: approvalThresholds(SCENARIO, { loadLevels: LOAD_LEVELS }),
};

export function setup() {
  return seedCustomersWithAccounts(SEEDED_CUSTOMERS, INITIAL_BALANCE, ACCOUNTS_PER_CUSTOMER);
}

export function warmUp(seededAccounts) {
  warmUpWith(seededAccounts);
}

function currentLoadLevel() {
  const elapsedSeconds = (Date.now() - exec.scenario.startTime) / MILLIS_PER_SECOND;
  const levelIndex = Math.min(Math.floor(elapsedSeconds / LEVEL_SECONDS), LOAD_LEVELS.length - 1);
  return LOAD_LEVELS[levelIndex];
}

export default function (seededAccounts) {
  performBankingOperation(seededAccounts, { load: String(currentLoadLevel()) });
}

export function handleSummary(data) {
  return summarizeRound(data, SCENARIO, {
    measuredSeconds: MEASURED_SECONDS,
    counters: ['dropped_iterations'],
  });
}

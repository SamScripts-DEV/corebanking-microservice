import { sleep } from 'k6';
import { performBankingOperation } from './banking-operations.js';

export const WARMUP_DURATION = '60s';
const WARMUP_GRACEFUL_STOP = '5s';
const WARMUP_PAUSE_SECONDS = 1;

export function warmupScenario(users, exec = 'default') {
  return {
    executor: 'constant-vus',
    exec,
    vus: users,
    duration: WARMUP_DURATION,
    gracefulStop: WARMUP_GRACEFUL_STOP,
  };
}

export function warmUpWith(seededAccounts) {
  performBankingOperation(seededAccounts);
  sleep(WARMUP_PAUSE_SECONDS);
}

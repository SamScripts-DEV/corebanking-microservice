import http from 'k6/http';
import { check } from 'k6';
import { ACCOUNTS_URL, JSON_HEADERS, REPORTS_URL, TRANSACTIONS_URL } from './endpoints.js';

const OK = 200;
const CREATED = 201;
const MOVEMENT_AMOUNT = 10;
const DEPOSIT_PROBABILITY = 0.5;
const HISTORY_PAGE_SIZE = 20;
const REPORT_DAYS = 30;
const MILLIS_PER_DAY = 24 * 60 * 60 * 1000;
const ISO_DATE_LENGTH = 10;

const BALANCE_SHARE = 0.5;
const HISTORY_SHARE = 0.2;
const MOVEMENT_SHARE = 0.2;

export const BANKING_OPERATIONS = ['balance', 'history', 'movement', 'report'];

function isoDate(epochMillis) {
  return new Date(epochMillis).toISOString().slice(0, ISO_DATE_LENGTH);
}

function checkBalance({ accountNumber }, extraTags) {
  const response = http.get(`${ACCOUNTS_URL}/${accountNumber}`, {
    tags: { ...extraTags, name: 'balance' },
  });
  check(response, { 'balance is readable': (r) => r.status === OK });
}

function checkHistory({ accountNumber }, extraTags) {
  const response = http.get(
    `${TRANSACTIONS_URL}?accountNumber=${accountNumber}&size=${HISTORY_PAGE_SIZE}`,
    { tags: { ...extraTags, name: 'history' } },
  );
  check(response, { 'history is readable': (r) => r.status === OK });
}

function registerMovement({ accountNumber }, extraTags) {
  const amount = Math.random() < DEPOSIT_PROBABILITY ? MOVEMENT_AMOUNT : -MOVEMENT_AMOUNT;
  const response = http.post(TRANSACTIONS_URL, JSON.stringify({ accountNumber, amount }), {
    headers: JSON_HEADERS,
    tags: { ...extraTags, name: 'movement' },
  });
  check(response, { 'movement is registered': (r) => r.status === CREATED });
}

function requestReport({ customerId }, extraTags) {
  const now = Date.now();
  const period = `${isoDate(now - REPORT_DAYS * MILLIS_PER_DAY)},${isoDate(now)}`;
  const response = http.get(`${REPORTS_URL}?clienteId=${customerId}&fecha=${period}`, {
    tags: { ...extraTags, name: 'report' },
  });
  check(response, { 'report is generated': (r) => r.status === OK });
}

export function performBankingOperation(seededAccounts, extraTags = {}) {
  const account = seededAccounts[Math.floor(Math.random() * seededAccounts.length)];
  const draw = Math.random();
  if (draw < BALANCE_SHARE) {
    checkBalance(account, extraTags);
  } else if (draw < BALANCE_SHARE + HISTORY_SHARE) {
    checkHistory(account, extraTags);
  } else if (draw < BALANCE_SHARE + HISTORY_SHARE + MOVEMENT_SHARE) {
    registerMovement(account, extraTags);
  } else {
    requestReport(account, extraTags);
  }
}

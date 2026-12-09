import http from 'k6/http';
import { sleep } from 'k6';
import { ACCOUNTS_URL, CUSTOMERS_URL, JSON_HEADERS } from './endpoints.js';
import { randomAccountNumber, randomIdentification } from './random-ids.js';

const CREATED = 201;
const CONFLICT = 409;
const UNPROCESSABLE_CONTENT = 422;
const NOT_SYNCHRONIZED_CODE = 'CUSTOMER_NOT_SYNCHRONIZED';
const MAX_UNIQUE_ATTEMPTS = 3;
const SYNC_POLL_SECONDS = 0.5;
const MAX_SYNC_POLLS = 60;
const GENDERS = ['MALE', 'FEMALE'];
const MIN_AGE = 18;
const AGE_SPREAD = 60;
const SEED_ACCOUNT_TYPE = 'SAVINGS';
const HANDLED_SEED_STATUSES = http.expectedStatuses(CREATED, CONFLICT, UNPROCESSABLE_CONTENT);

function postSeed(url, body, name) {
  return http.post(url, JSON.stringify(body), {
    headers: JSON_HEADERS,
    tags: { phase: 'seed', name },
    responseCallback: HANDLED_SEED_STATUSES,
  });
}

function unexpected(what, response) {
  return new Error(`${what} failed with ${response.status}: ${response.body}`);
}

function registerCustomer(index) {
  for (let attempt = 1; attempt <= MAX_UNIQUE_ATTEMPTS; attempt++) {
    const response = postSeed(
      CUSTOMERS_URL,
      {
        name: `Load Customer ${index}`,
        gender: GENDERS[index % GENDERS.length],
        age: MIN_AGE + (index % AGE_SPREAD),
        identification: randomIdentification(),
        address: 'Otavalo sn y principal',
        phone: '0982547850',
        password: '1234',
      },
      'seed customer',
    );
    if (response.status === CREATED) {
      return response.json('customerId');
    }
    if (response.status !== CONFLICT) {
      throw unexpected('Customer seed', response);
    }
  }
  throw new Error('Customer seed kept colliding on identification');
}

function isNotSynchronized(response) {
  return response.status === UNPROCESSABLE_CONTENT && response.json('code') === NOT_SYNCHRONIZED_CODE;
}

function openAccount(customerId, initialBalance) {
  let collisions = 0;
  for (let poll = 0; poll < MAX_SYNC_POLLS; poll++) {
    const accountNumber = randomAccountNumber();
    const response = postSeed(
      ACCOUNTS_URL,
      { accountNumber, type: SEED_ACCOUNT_TYPE, initialBalance, customerId },
      'seed account',
    );
    if (response.status === CREATED) {
      return accountNumber;
    }
    if (response.status === CONFLICT && ++collisions < MAX_UNIQUE_ATTEMPTS) {
      continue;
    }
    if (!isNotSynchronized(response)) {
      throw unexpected('Account seed', response);
    }
    sleep(SYNC_POLL_SECONDS);
  }
  throw new Error(`Customer ${customerId} was not synchronized in time`);
}

export function seedCustomersWithAccounts(count, initialBalance, accountsPerCustomer = 1) {
  const customerIds = Array.from({ length: count }, (_, index) => registerCustomer(index));
  return customerIds.flatMap((customerId) =>
    Array.from({ length: accountsPerCustomer }, () => ({
      customerId,
      accountNumber: openAccount(customerId, initialBalance),
    })),
  );
}

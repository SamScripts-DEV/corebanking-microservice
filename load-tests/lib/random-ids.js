const DECIMAL_BASE = 10;
const MAX_DIGIT = 9;
const PROVINCE_COUNT = 24;
const PROVINCE_DIGITS = 2;
const MAX_THIRD_DIGIT = 5;
const SEQUENCE_DIGITS = 6;
const CHECK_COEFFICIENTS = [2, 1, 2, 1, 2, 1, 2, 1, 2];
const ACCOUNT_NUMBER_DIGITS = 10;

function randomInt(minInclusive, maxInclusive) {
  return minInclusive + Math.floor(Math.random() * (maxInclusive - minInclusive + 1));
}

function randomDigits(length) {
  let digits = '';
  for (let position = 0; position < length; position++) {
    digits += randomInt(0, MAX_DIGIT);
  }
  return digits;
}

function checkDigit(nineDigits) {
  const sum = [...nineDigits].reduce((total, digit, position) => {
    const product = Number(digit) * CHECK_COEFFICIENTS[position];
    return total + (product > MAX_DIGIT ? product - MAX_DIGIT : product);
  }, 0);
  return (DECIMAL_BASE - (sum % DECIMAL_BASE)) % DECIMAL_BASE;
}

export function randomIdentification() {
  const province = String(randomInt(1, PROVINCE_COUNT)).padStart(PROVINCE_DIGITS, '0');
  const nineDigits = `${province}${randomInt(0, MAX_THIRD_DIGIT)}${randomDigits(SEQUENCE_DIGITS)}`;
  return `${nineDigits}${checkDigit(nineDigits)}`;
}

export function randomAccountNumber() {
  return `${randomInt(1, MAX_DIGIT)}${randomDigits(ACCOUNT_NUMBER_DIGITS - 1)}`;
}

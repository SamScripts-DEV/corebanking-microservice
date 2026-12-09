const CUSTOMER_API_URL = __ENV.CUSTOMER_API_URL || 'http://localhost:8081';
const ACCOUNT_API_URL = __ENV.ACCOUNT_API_URL || 'http://localhost:8082';

export const CUSTOMERS_URL = `${CUSTOMER_API_URL}/api/clientes`;
export const ACCOUNTS_URL = `${ACCOUNT_API_URL}/api/cuentas`;
export const TRANSACTIONS_URL = `${ACCOUNT_API_URL}/api/movimientos`;
export const REPORTS_URL = `${ACCOUNT_API_URL}/api/reportes`;

export const JSON_HEADERS = { 'Content-Type': 'application/json' };

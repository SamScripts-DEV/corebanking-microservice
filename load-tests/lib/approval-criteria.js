const P95_LIMIT_MS = 500;
const P99_LIMIT_MS = 1000;
const MAX_ERROR_RATE = 0.01;
const RESULTS_DIR = '/results';
const ROUND = __ENV.ROUND || 'adhoc';
const PERCENT = 100;

export const SUMMARY_TREND_STATS = ['avg', 'min', 'med', 'max', 'p(90)', 'p(95)', 'p(99)'];

function latencyAndErrorCriteria(filter) {
  return {
    [`http_req_duration{${filter}}`]: [`p(95)<${P95_LIMIT_MS}`, `p(99)<${P99_LIMIT_MS}`],
    [`http_req_failed{${filter}}`]: [`rate<${MAX_ERROR_RATE}`],
  };
}

export function approvalThresholds(scenario, { operations = [], loadLevels = [] } = {}) {
  const thresholds = {
    ...latencyAndErrorCriteria(`scenario:${scenario}`),
    [`http_reqs{scenario:${scenario}}`]: ['count>0'],
  };
  for (const operation of operations) {
    thresholds[`http_req_duration{scenario:${scenario},name:${operation}}`] = [
      `p(95)<${P95_LIMIT_MS}`,
    ];
  }
  for (const level of loadLevels) {
    Object.assign(thresholds, latencyAndErrorCriteria(`scenario:${scenario},load:${level}`));
  }
  return thresholds;
}

function metricValues(data, name) {
  return data.metrics[name]?.values ?? {};
}

function milliseconds(value) {
  return value === undefined ? 'n/a' : `${value.toFixed(1)} ms`;
}

function throughput(requestCount, measuredSeconds) {
  return measuredSeconds === undefined
    ? 'throughput n/a'
    : `${(requestCount / measuredSeconds).toFixed(1)} req/s over ${measuredSeconds} s`;
}

function thresholdLines(data) {
  return Object.entries(data.metrics).flatMap(([name, metric]) =>
    Object.entries(metric.thresholds ?? {}).map(
      ([expression, result]) => `${result.ok ? 'PASS' : 'FAIL'} ${name} ${expression}`,
    ),
  );
}

export function summarizeRound(data, scenario, { measuredSeconds, counters = [] } = {}) {
  const latency = metricValues(data, `http_req_duration{scenario:${scenario}}`);
  const requestCount = metricValues(data, `http_reqs{scenario:${scenario}}`).count ?? 0;
  const failed = metricValues(data, `http_req_failed{scenario:${scenario}}`);
  const lines = [
    `Round ${ROUND} - ${scenario}`,
    `p95 ${milliseconds(latency['p(95)'])} | p99 ${milliseconds(latency['p(99)'])} | max ${milliseconds(latency.max)}`,
    `requests ${requestCount} | ${throughput(requestCount, measuredSeconds)} | errors ${((failed.rate ?? 0) * PERCENT).toFixed(2)} %`,
    ...counters.map((name) => `${name} ${metricValues(data, name).count ?? 0}`),
    ...thresholdLines(data),
  ];
  return {
    stdout: `${lines.join('\n')}\n`,
    [`${RESULTS_DIR}/${ROUND}-${scenario}.json`]: JSON.stringify(data, null, 2),
  };
}

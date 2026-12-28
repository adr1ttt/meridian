// Full orders from start to finish, with every payment request sent five times.
import http from 'k6/http';
import exec from 'k6/execution';
import { check } from 'k6';
import { Counter, Trend } from 'k6/metrics';
import { API, admin, customers, headers, placeOrder, setAvailable, waitWhile } from './lib.js';

const MUG = '5e1f0000-0000-4000-8000-000000000013';
const orderTime = new Trend('order_to_confirmation', true);
const confirmed = new Counter('orders_confirmed');
const charges = new Counter('charges');
const VUS = 40;

export const options = {
  scenarios: { checkout: { executor: 'constant-vus', vus: VUS, duration: '30s', gracefulStop: '30s' } },
  thresholds: { checks: ['rate==1'] },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

export function setup() {
  setAvailable(admin(), MUG, 100000);
  return customers(VUS);
}

export default function (tokens) {
  const token = tokens[exec.vu.idInTest - 1];
  const started = Date.now();
  const order = placeOrder(token, MUG, `order-${exec.vu.iterationInScenario}`);
  const ready = waitWhile(token, order, ['PENDING', 'STOCK_RESERVED']);
  check(ready, { 'order can be paid': (status) => status === 'AWAITING_PAYMENT' });

  const request = ['POST', `${API}/api/payments/${order}`, JSON.stringify({ cardToken: 'tok_visa' }),
    headers(token, { 'Idempotency-Key': 'pay' })];
  http.batch([request, request, request, request, request]);

  const done = waitWhile(token, order, ['AWAITING_PAYMENT']);
  check(done, { 'order is confirmed': (status) => status === 'CONFIRMED' });
  if (done === 'CONFIRMED') confirmed.add(1);
  orderTime.add(Date.now() - started);

  const attempts = http.get(`${API}/api/payments/${order}`, headers(token)).json('attempts');
  check(attempts, { 'charged once': (list) => list.length === 1 && list[0].status === 'SUCCEEDED' });
  charges.add(attempts.length);
}

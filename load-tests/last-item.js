// 100 customers go for the last unit at the same moment. Exactly one may get it.
import exec from 'k6/execution';
import { Counter } from 'k6/metrics';
import { admin, customers, placeOrder, setAvailable, waitWhile } from './lib.js';

const SUNDIAL = '5e1f0000-0000-4000-8000-000000000008';
const won = new Counter('orders_won');
const soldOut = new Counter('orders_sold_out');

export const options = {
  scenarios: { rush: { executor: 'per-vu-iterations', vus: 100, iterations: 1, maxDuration: '90s' } },
  thresholds: { orders_won: ['count==1'], orders_sold_out: ['count==99'] },
};

export function setup() {
  setAvailable(admin(), SUNDIAL, 1);
  return customers(100);
}

export default function (tokens) {
  const token = tokens[exec.vu.idInTest - 1];
  const order = placeOrder(token, SUNDIAL, 'rush');
  const status = waitWhile(token, order, ['PENDING']);
  if (status === 'CANCELLED') soldOut.add(1);
  else if (status !== 'TIMEOUT') won.add(1);
}

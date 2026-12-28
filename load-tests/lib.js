import http from 'k6/http';
import { sleep } from 'k6';

export const API = __ENV.API || 'http://localhost:8080';

const address = { name: 'Load Test', line1: '1 Test Street', city: 'Lisbon', postcode: '1100', country: 'Portugal' };

export function headers(token, extra = {}) {
  return { headers: { 'Content-Type': 'application/json', Authorization: `Bearer ${token}`, ...extra } };
}

function post(path, body, params) {
  return http.post(`${API}${path}`, JSON.stringify(body), params);
}

export function admin() {
  const body = { email: 'admin@meridian.test', password: 'meridian-demo' };
  return post('/api/auth/login', body, { headers: { 'Content-Type': 'application/json' } }).json('tokens.accessToken');
}

/** Registers fresh customers and returns their tokens. */
export function customers(count) {
  const run = Date.now();
  const requests = Array.from({ length: count }, (_, i) => ({
    method: 'POST',
    url: `${API}/api/auth/register`,
    body: JSON.stringify({ name: `Buyer ${i}`, email: `buyer-${run}-${i}@example.com`, password: 'load-test-1' }),
    params: { headers: { 'Content-Type': 'application/json' } },
  }));
  return http.batch(requests).map((response) => {
    if (response.status !== 201) throw new Error(`Registration answered ${response.status}: ${response.body}`);
    return response.json('tokens.accessToken');
  });
}

/** Leaves exactly this many units for sale, on top of what open orders from earlier runs still hold. */
export function setAvailable(token, productId, units) {
  const [level] = http.get(`${API}/api/inventory/levels?ids=${productId}`, headers(token)).json();
  const onHand = level.reserved + units;
  const response = http.put(`${API}/api/inventory/${productId}`, JSON.stringify({ onHand }), headers(token));
  if (response.status !== 200) throw new Error(`Setting stock answered ${response.status}: ${response.body}`);
}

export function placeOrder(token, productId, key) {
  const body = { items: [{ productId, quantity: 1 }], address };
  const response = post('/api/orders', body, headers(token, { 'Idempotency-Key': key }));
  if (response.status !== 202) throw new Error(`Placing an order answered ${response.status}: ${response.body}`);
  return response.json('id');
}


/** Polls until the order leaves the given states, and returns its status. */
export function waitWhile(token, orderId, states, seconds = 60) {
  for (let i = 0; i < seconds * 4; i++) {
    const response = http.get(`${API}/api/orders/${orderId}`, headers(token));
    if (response.status === 200 && !states.includes(response.json('status'))) return response.json('status');
    sleep(0.25);
  }
  return 'TIMEOUT';
}

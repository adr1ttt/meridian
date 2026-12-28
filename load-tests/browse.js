// 1,000 people browsing the shop at once.
import http from 'k6/http';
import { check, sleep } from 'k6';
import { API } from './lib.js';

const slugs = ['dome-lamp', 'desk-globe', 'round-teapot', 'moon-vase', 'tall-mug', 'arch-desk-clock'];
const categories = ['lighting', 'time', 'desk', 'table', 'home'];
const pick = (list) => list[Math.floor(Math.random() * list.length)];

export const options = {
  scenarios: {
    browse: {
      executor: 'ramping-vus',
      stages: [
        { duration: '15s', target: 1000 },
        { duration: '30s', target: 1000 },
        { duration: '5s', target: 0 },
      ],
    },
  },
  thresholds: { http_req_failed: ['rate<0.01'] },
  summaryTrendStats: ['avg', 'med', 'p(95)', 'p(99)', 'max'],
};

export default function () {
  const list = http.get(`${API}/api/products?category=${pick(categories)}`, { tags: { name: 'list' } });
  check(list, { 'list loads': (r) => r.status === 200 });
  sleep(1);
  const product = http.get(`${API}/api/products/${pick(slugs)}`, { tags: { name: 'product' } });
  check(product, { 'product loads': (r) => r.status === 200 });
  sleep(1);
}

import test from 'node:test';
import assert from 'node:assert/strict';
import { openForum } from './forum.mjs';

async function forum(t) {
  let clock = 1_800_000_000_000;
  const { server } = openForum({ adminToken: 'boss', now: () => clock });
  await new Promise((ok) => server.listen(0, ok));
  t.after(() => server.close());
  const base = `http://127.0.0.1:${server.address().port}/v1/`;
  const call = async (method, path, body, who, ip = '10.0.0.1') => {
    const r = await fetch(base + path, { method, body: body && JSON.stringify(body), headers: {
      ...(who ? { authorization: 'Bearer ' + who } : {}), 'x-forwarded-for': ip } });
    return { status: r.status, ...(await r.json()) };
  };
  return { call, wait: (ms = 9000) => { clock += ms; } };
}
const A = 'a'.repeat(43), B = 'b'.repeat(43), C = 'c'.repeat(43);
const piece = { subject: 'article:2026-12-30-gemini', subjectTitle: 'Gemini code stolen' };

test('the first comment opens the article thread and the next one joins it', async (t) => {
  const { call } = await forum(t);
  assert.equal((await call('GET', 'subject?id=' + piece.subject)).thread, null);
  const first = await call('POST', 'comments', { ...piece, body: 'Weights or not?', name: 'Ada' }, A);
  assert.equal(first.status, 200);
  const second = await call('POST', 'comments', { ...piece, body: 'They should say', name: 'Bo' }, B);
  assert.equal(second.id, first.id);
  assert.deepEqual(second.posts.map((p) => [p.name, p.mine]), [['Ada', false], ['Bo', true]]);
  const list = (await call('GET', 'threads')).threads;
  assert.equal(list.length, 1);
  assert.equal(list[0].replies, 2);
});

test('anyone can start a thread on any subject, and replies count without the opening post', async (t) => {
  const { call } = await forum(t);
  const made = await call('POST', 'threads', { title: 'Best local model for 24 GB?', body: 'Asking for a Mac', name: 'Ada' }, A);
  assert.equal(made.replies, 0);
  assert.equal((await call('GET', 'threads?sort=open')).threads.length, 1);
  assert.equal((await call('POST', `threads/${made.id}/replies`, { body: 'Try a 27B', name: 'Bo' }, B)).replies, 1);
  assert.equal((await call('GET', 'threads?sort=open')).threads.length, 0);
  assert.equal((await call('GET', 'threads?sort=mine', null, B)).threads.length, 1);
  assert.equal((await call('GET', 'threads?sort=mine', null, C)).threads.length, 0);
  const about = await call('POST', 'threads', { title: 'About Claude', body: 'x', name: 'Cy', subject: 'entity:claude', subjectTitle: 'Claude' }, C);
  assert.equal((await call('GET', 'threads?subject=entity:claude')).threads[0].id, about.id);
});

test('names are unique, reserved names are refused and keys are never returned', async (t) => {
  const { call, wait } = await forum(t);
  await call('POST', 'comments', { ...piece, body: 'one', name: 'Ada' }, A);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'two', name: 'a.da' }, B)).status, 409);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'two', name: 'AI Brief' }, B)).status, 409);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'two' }, B)).status, 400);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'two', name: 'Bo' })).status, 401);
  wait();
  const again = await call('POST', 'comments', { ...piece, body: 'three' }, A);
  assert.equal(again.posts.at(-1).name, 'Ada');
  assert.ok(!JSON.stringify(again).includes(A));
});

test('spam brakes: speed, repeats, links and length', async (t) => {
  const { call, wait } = await forum(t);
  await call('POST', 'comments', { ...piece, body: 'one', name: 'Ada' }, A);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'two' }, A)).status, 429);
  wait();
  assert.equal((await call('POST', 'comments', { ...piece, body: 'one' }, A)).status, 409);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'http://a http://b http://c' }, A)).status, 400);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'x'.repeat(4001) }, A)).status, 400);
  assert.equal((await call('POST', 'comments', { subject: "article:'; DROP", subjectTitle: 'x', body: 'x' }, A)).status, 400);
});

test('three networks reporting a post hides it; one network cannot', async (t) => {
  const { call } = await forum(t);
  const made = await call('POST', 'comments', { ...piece, body: 'bad', name: 'Ada' }, A);
  const post = made.posts[0].id;
  for (const who of [B, C, A]) await call('POST', 'reports', { post, reason: 'spam' }, who, '10.0.0.9');
  assert.equal((await call('GET', 'threads')).threads.length, 1);
  await call('POST', 'reports', { post }, B, '10.0.0.10');
  await call('POST', 'reports', { post }, B, '10.0.0.11');
  assert.equal((await call('GET', 'threads')).threads.length, 0);
  assert.equal((await call('GET', 'admin/queue', null, 'wrong')).status, 403);
  assert.equal((await call('GET', 'admin/queue', null, 'boss')).queue[0].reports, 3);
  await call('POST', 'admin/hide', { post, hidden: false }, 'boss');
  assert.equal((await call('GET', 'threads')).threads.length, 1);
});

test('you can delete your own post or everything you wrote, and nobody else can', async (t) => {
  const { call, wait } = await forum(t);
  const made = await call('POST', 'comments', { ...piece, body: 'mine', name: 'Ada' }, A);
  assert.equal((await call('DELETE', 'posts/' + made.posts[0].id, null, B)).status, 404);
  assert.equal((await call('DELETE', 'posts/' + made.posts[0].id, null, A)).status, 200);
  assert.equal((await call('GET', 'threads')).threads.length, 0);
  wait();
  await call('POST', 'threads', { title: 'Hello there', body: 'x' }, A);
  assert.equal((await call('DELETE', 'me', null, A)).status, 200);
  assert.equal((await call('GET', 'threads')).threads.length, 0);
  assert.equal((await call('POST', 'comments', { ...piece, body: 'new', name: 'Ada' }, B)).status, 200);
});

test('a banned member cannot post or come back by deleting the account', async (t) => {
  const { call, wait } = await forum(t);
  const made = await call('POST', 'comments', { ...piece, body: 'bad', name: 'Ada' }, A);
  await call('POST', 'admin/ban', { post: made.posts[0].id }, 'boss');
  await call('DELETE', 'me', null, A);
  wait();
  assert.equal((await call('POST', 'comments', { ...piece, body: 'back', name: 'Ada2' }, A)).status, 403);
});

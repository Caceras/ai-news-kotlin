// AI Brief forum: one file, no dependencies. Node's own HTTP server and SQLite.
// Stores a hash of the phone's random key, the chosen name and what was posted. Nothing else.
import { createServer } from 'node:http';
import { createHash, randomBytes, timingSafeEqual } from 'node:crypto';
import { DatabaseSync } from 'node:sqlite';

const LIMITS = { title: 120, body: 4000, name: 24, links: 2, page: 30, hourly: 20, gapMs: 8000, newPerAddress: 8 };
const HIDE_AFTER_REPORTS = 3;
// Names a reader could mistake for the publication.
const RESERVED = /^(ai\s*brief|admin\w*|moderator|mod|staff|editor\w*|official|system|support|quill|volt|moss|latch|fika)$/i;
const SUBJECT = /^(article|entity):[a-z0-9][a-z0-9./-]{0,139}$/;
const REASONS = new Set(['spam', 'abuse', 'illegal', 'other']);

class Refused extends Error {
  constructor(status, message) { super(message); this.status = status; }
}
const refuse = (status, message) => { throw new Refused(status, message); };
const hash = (value) => createHash('sha256').update(value).digest('hex');

function clean(value, label, max, min = 1, lines = false) {
  if (typeof value !== 'string') refuse(400, `${label} is missing`);
  // No control or direction-changing characters, and no walls of blank lines.
  let text = value.normalize('NFC').replace(/[\u0000-\u0009\u000b-\u001f\u007f\u200b-\u200f\u202a-\u202e\u2066-\u2069]/g, '');
  text = lines ? text.replace(/\n{3,}/g, '\n\n').trim() : text.replace(/\s+/g, ' ').trim();
  if (text.length < min) refuse(400, `${label} is too short`);
  if (text.length > max) refuse(400, `${label} is too long`);
  return text;
}

export function openForum({ file = ':memory:', adminToken = '', now = () => Date.now() } = {}) {
  const db = new DatabaseSync(file);
  db.exec(`
    PRAGMA journal_mode = WAL; PRAGMA foreign_keys = ON; PRAGMA busy_timeout = 4000;
    CREATE TABLE IF NOT EXISTS users(id TEXT PRIMARY KEY, name TEXT NOT NULL, folded TEXT NOT NULL UNIQUE,
      created INTEGER NOT NULL, banned INTEGER NOT NULL DEFAULT 0);
    CREATE TABLE IF NOT EXISTS threads(id TEXT PRIMARY KEY, title TEXT NOT NULL, subject TEXT, subject_title TEXT,
      created INTEGER NOT NULL, last INTEGER NOT NULL);
    CREATE UNIQUE INDEX IF NOT EXISTS one_per_article ON threads(subject) WHERE subject LIKE 'article:%';
    CREATE INDEX IF NOT EXISTS recent ON threads(last DESC);
    CREATE TABLE IF NOT EXISTS posts(id TEXT PRIMARY KEY, thread TEXT NOT NULL REFERENCES threads(id),
      user TEXT NOT NULL REFERENCES users(id), body TEXT NOT NULL, created INTEGER NOT NULL,
      hidden INTEGER NOT NULL DEFAULT 0);
    CREATE INDEX IF NOT EXISTS by_thread ON posts(thread, created);
    CREATE INDEX IF NOT EXISTS by_user ON posts(user, created);
    CREATE TABLE IF NOT EXISTS reports(post TEXT NOT NULL REFERENCES posts(id) ON DELETE CASCADE, user TEXT NOT NULL,
      reason TEXT NOT NULL, created INTEGER NOT NULL, PRIMARY KEY(post, user));
  `);
  const get = (sql, ...args) => db.prepare(sql).get(...args);
  const all = (sql, ...args) => db.prepare(sql).all(...args);
  const run = (sql, ...args) => db.prepare(sql).run(...args);
  const id = () => randomBytes(9).toString('base64url');
  const arrivals = new Map();

  function transaction(work) {
    db.exec('BEGIN IMMEDIATE');
    try { const out = work(); db.exec('COMMIT'); return out; } catch (error) { db.exec('ROLLBACK'); throw error; }
  }

  const userOf = (key) => (typeof key === 'string' && /^[A-Za-z0-9_-]{32,128}$/.test(key) ? hash(key) : null);

  function member(key, name, address) {
    const user = userOf(key) ?? refuse(401, 'This phone has no forum key yet');
    const known = get('SELECT * FROM users WHERE id = ?', user);
    if (known?.banned) refuse(403, 'This name can no longer post');
    if (known && (name === undefined || name === known.name)) return known;
    const chosen = clean(name, 'Name', LIMITS.name, 2);
    if (!/^[\p{L}\p{N}][\p{L}\p{N} ._-]*$/u.test(chosen)) refuse(400, 'Use letters and numbers in your name');
    if (RESERVED.test(chosen)) refuse(409, 'That name is reserved. Pick another one');
    const folded = chosen.normalize('NFKD').replace(/[\p{M}\s._-]/gu, '').toLowerCase();
    const holder = get('SELECT id FROM users WHERE folded = ?', folded);
    if (holder && holder.id !== user) refuse(409, 'That name is taken. Pick another one');
    if (known) run('UPDATE users SET name = ?, folded = ? WHERE id = ?', chosen, folded, user);
    else {
      const day = Math.floor(now() / 864e5) + ':' + hash(address ?? '');
      const count = (arrivals.get(day) ?? 0) + 1;
      if (count > LIMITS.newPerAddress) refuse(429, 'Too many new names from this network today');
      if (arrivals.size > 5000) arrivals.clear();
      arrivals.set(day, count);
      run('INSERT INTO users(id, name, folded, created) VALUES(?,?,?,?)', user, chosen, folded, now());
    }
    return get('SELECT * FROM users WHERE id = ?', user);
  }

  function mayPost(user, body) {
    const last = get('SELECT created, body FROM posts WHERE user = ? ORDER BY created DESC LIMIT 1', user.id);
    if (last && now() - last.created < LIMITS.gapMs) refuse(429, 'Wait a few seconds before you post again');
    if (last && last.body === body) refuse(409, 'You already posted that');
    const hour = get('SELECT count(*) n FROM posts WHERE user = ? AND created > ?', user.id, now() - 36e5).n;
    if (hour >= LIMITS.hourly) refuse(429, 'That is a lot of posts. Try again in an hour');
    if ((body.match(/https?:\/\//gi) ?? []).length > LIMITS.links) refuse(400, `Use at most ${LIMITS.links} links`);
  }

  const rows = `SELECT t.id, t.title, t.subject, t.subject_title subjectTitle, t.created, t.last,
      (SELECT count(*) FROM posts p WHERE p.thread = t.id AND p.hidden = 0) posts,
      (SELECT u.name FROM posts p JOIN users u ON u.id = p.user WHERE p.thread = t.id AND p.hidden = 0 ORDER BY p.created LIMIT 1) name,
      (SELECT substr(u.id, 1, 16) FROM posts p JOIN users u ON u.id = p.user WHERE p.thread = t.id AND p.hidden = 0 ORDER BY p.created LIMIT 1) author
    FROM threads t`;
  // An article's comments all count as comments. A thread somebody started has an opening post, then replies.
  const summary = (t) => ({ id: t.id, title: t.title, subject: t.subject, subjectTitle: t.subjectTitle, created: t.created,
    last: t.last, name: t.name, author: t.author, replies: t.subject?.startsWith('article:') ? t.posts : t.posts - 1 });

  function threads({ sort = 'latest', subject, before, key }) {
    const where = ['posts > 0'], args = [];
    if (subject) { where.push('subject = ?'); args.push(subject); }
    if (before && sort === 'latest') { where.push('last < ?'); args.push(Number(before) || 0); }
    if (sort === 'mine') {
      where.push('id IN (SELECT thread FROM posts WHERE user = ? AND hidden = 0)');
      args.push(userOf(key) ?? '');
    }
    if (sort === 'open') where.push("posts = 1 AND (subject IS NULL OR subject NOT LIKE 'article:%')");
    // Popular fades with age, so last month's big thread makes room.
    const order = sort === 'popular' ? `(posts * 1.0) / (1 + (${Number(now())} - last) / 172800000.0) DESC, last DESC` : 'last DESC';
    return all(`SELECT * FROM (${rows}) WHERE ${where.join(' AND ')} ORDER BY ${order} LIMIT ${LIMITS.page}`, ...args).map(summary);
  }

  function thread(which, key, bySubject = false) {
    const t = get(`SELECT * FROM (${rows}) WHERE ${bySubject ? 'subject' : 'id'} = ?`, which);
    if (!t || !t.posts) return null;
    const me = userOf(key);
    const posts = all(`SELECT p.id, p.body, p.created, u.name, substr(u.id, 1, 16) author, u.id = ? mine FROM posts p
      JOIN users u ON u.id = p.user WHERE p.thread = ? AND p.hidden = 0 ORDER BY p.created LIMIT 500`, me ?? '', t.id)
      .map((p) => ({ ...p, mine: !!p.mine }));
    return { ...summary(t), posts };
  }

  function insertPost(threadId, user, body) {
    const post = id();
    run('INSERT INTO posts(id, thread, user, body, created) VALUES(?,?,?,?,?)', post, threadId, user.id, body, now());
    run('UPDATE threads SET last = ? WHERE id = ?', now(), threadId);
    return post;
  }

  function start(input, key, address) {
    const title = clean(input.title, 'Title', LIMITS.title, 4);
    const body = clean(input.body, 'Text', LIMITS.body, 1, true);
    const subject = input.subject ?? null;
    if (subject !== null && (!SUBJECT.test(subject) || subject.startsWith('article:'))) refuse(400, 'Unknown subject');
    return transaction(() => {
      const user = member(key, input.name, address);
      mayPost(user, body);
      const t = id();
      run('INSERT INTO threads(id, title, subject, subject_title, created, last) VALUES(?,?,?,?,?,?)', t, title, subject,
        subject ? clean(input.subjectTitle, 'Subject', LIMITS.title) : null, now(), now());
      insertPost(t, user, body);
      return thread(t, key);
    });
  }

  /** The first comment on an article opens its thread. */
  function comment(input, key, address) {
    if (!SUBJECT.test(input.subject ?? '') || !input.subject.startsWith('article:')) refuse(400, 'Unknown article');
    const title = clean(input.subjectTitle, 'Title', LIMITS.title);
    const body = clean(input.body, 'Text', LIMITS.body, 1, true);
    return transaction(() => {
      const user = member(key, input.name, address);
      mayPost(user, body);
      let t = get('SELECT id FROM threads WHERE subject = ?', input.subject)?.id;
      if (!t) {
        t = id();
        run('INSERT INTO threads(id, title, subject, subject_title, created, last) VALUES(?,?,?,?,?,?)', t, title,
          input.subject, title, now(), now());
      }
      insertPost(t, user, body);
      return thread(t, key);
    });
  }

  function reply(threadId, input, key, address) {
    const body = clean(input.body, 'Text', LIMITS.body, 1, true);
    return transaction(() => {
      if (!thread(threadId)) refuse(404, 'This discussion is gone');
      const user = member(key, input.name, address);
      mayPost(user, body);
      insertPost(threadId, user, body);
      return thread(threadId, key);
    });
  }

  function report(input, key, address) {
    // Reporting works without a name, so a reader never has to join to flag something.
    const user = userOf(key) ?? refuse(401, 'This phone has no forum key yet');
    if (!get('SELECT id FROM posts WHERE id = ?', input.post ?? '')) refuse(404, 'This post is gone');
    const reason = REASONS.has(input.reason) ? input.reason : 'other';
    // One network counts once, so a single person cannot take a post down alone.
    run('INSERT OR IGNORE INTO reports(post, user, reason, created) VALUES(?,?,?,?)', input.post, hash('r' + address), reason, now());
    const n = get('SELECT count(*) n FROM reports WHERE post = ?', input.post).n;
    if (n >= HIDE_AFTER_REPORTS) run('UPDATE posts SET hidden = 1 WHERE id = ? AND hidden = 0', input.post);
    return { ok: true, by: user.slice(0, 16) };
  }

  function erase(postId, key) {
    const user = userOf(key) ?? refuse(401, 'This phone has no forum key yet');
    if (!run('DELETE FROM posts WHERE id = ? AND user = ?', postId, user).changes) refuse(404, 'This post is not yours or is gone');
    run('DELETE FROM threads WHERE id NOT IN (SELECT thread FROM posts)');
    return { ok: true };
  }

  function eraseMember(key) {
    const user = userOf(key) ?? refuse(401, 'This phone has no forum key yet');
    return transaction(() => {
      run('DELETE FROM posts WHERE user = ?', user);
      run('DELETE FROM threads WHERE id NOT IN (SELECT thread FROM posts)');
      // A banned key stays known, so deleting the account does not lift the ban.
      run('DELETE FROM users WHERE id = ? AND banned = 0', user);
      return { ok: true };
    });
  }

  function admin(token) {
    const a = Buffer.from(hash(token ?? '')), b = Buffer.from(hash(adminToken));
    if (!adminToken || !timingSafeEqual(a, b)) refuse(403, 'Not allowed');
  }
  const moderate = {
    queue: () => all(`SELECT p.id, p.body, p.hidden, u.name, t.title, count(*) reports, group_concat(r.reason) reasons
      FROM reports r JOIN posts p ON p.id = r.post JOIN users u ON u.id = p.user JOIN threads t ON t.id = p.thread
      GROUP BY p.id ORDER BY reports DESC LIMIT 100`),
    hide: ({ post, hidden = true }) => {
      run('UPDATE posts SET hidden = ? WHERE id = ?', hidden ? 1 : 0, post);
      run('DELETE FROM reports WHERE post = ?', post);
      return { ok: true };
    },
    ban: ({ post }) => {
      run('UPDATE users SET banned = 1 WHERE id = (SELECT user FROM posts WHERE id = ?)', post);
      run('UPDATE posts SET hidden = 1 WHERE user = (SELECT user FROM posts WHERE id = ?)', post);
      return { ok: true };
    },
  };

  async function read(request) {
    let size = 0; const parts = [];
    for await (const part of request) {
      if ((size += part.length) > 32768) refuse(413, 'That is too long');
      parts.push(part);
    }
    try {
      const value = JSON.parse(Buffer.concat(parts).toString('utf8'));
      return value && typeof value === 'object' ? value : refuse(400, 'Unreadable request');
    } catch (error) { if (error instanceof Refused) throw error; refuse(400, 'Unreadable request'); }
  }

  async function handle(request) {
    const url = new URL(request.url, 'http://forum');
    const path = url.pathname.replace(/\/+$/, '');
    const q = Object.fromEntries(url.searchParams);
    const key = /^Bearer (\S+)$/.exec(request.headers.authorization ?? '')?.[1];
    // The proxy in front appends the real address last.
    const address = (request.headers['x-forwarded-for'] ?? '').split(',').pop().trim() || request.socket?.remoteAddress || '';
    const [, , area, item, action] = path.split('/');
    if (path === '/health') { get('SELECT 1'); return { ok: true }; }
    if (!path.startsWith('/v1/')) refuse(404, 'Not found');
    if (request.method === 'GET') {
      if (area === 'threads' && !item) return { threads: threads({ ...q, key }) };
      if (area === 'threads') return thread(item, key) ?? refuse(404, 'This discussion is gone');
      if (area === 'subject') return { thread: SUBJECT.test(q.id ?? '') ? thread(q.id, key, true) : null };
      if (area === 'admin' && item === 'queue') { admin(key); return { queue: moderate.queue() }; }
    }
    if (request.method === 'POST') {
      const input = await read(request);
      if (area === 'threads' && !item) return start(input, key, address);
      if (area === 'threads' && action === 'replies') return reply(item, input, key, address);
      if (area === 'comments') return comment(input, key, address);
      if (area === 'reports') return report(input, key, address);
      if (area === 'admin' && (item === 'hide' || item === 'ban')) { admin(key); return moderate[item](input); }
    }
    if (request.method === 'DELETE') {
      if (area === 'posts' && item) return erase(item, key);
      if (area === 'me') return eraseMember(key);
    }
    refuse(404, 'Not found');
  }

  const server = createServer(async (request, response) => {
    let status = 200, body;
    try { body = await handle(request); } catch (error) {
      status = error instanceof Refused ? error.status : 500;
      body = { error: status === 500 ? 'Something went wrong. Try again' : error.message };
      if (status === 500) console.error(error);
    }
    response.writeHead(status, { 'content-type': 'application/json; charset=utf-8', 'cache-control': 'no-store', 'x-content-type-options': 'nosniff' });
    response.end(JSON.stringify(body));
  });
  server.requestTimeout = 15000;
  return { server, db };
}

if (process.argv[1] && import.meta.url === new URL(process.argv[1], 'file:').href) {
  const { server, db } = openForum({ file: process.env.FORUM_DB ?? '/data/forum.db', adminToken: process.env.FORUM_ADMIN_TOKEN ?? '' });
  server.listen(8080, () => console.log('AI Brief forum on 8080'));
  for (const signal of ['SIGTERM', 'SIGINT']) process.on(signal, () => server.close(() => { db.close(); process.exit(0); }));
}

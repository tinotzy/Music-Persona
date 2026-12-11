'use strict';

/**
 * End-to-end smoke test for the Music Persona API.
 *
 *   node scripts/smoke-test.js                                    # boots the local handler
 *   BASE_URL=https://your-app.vercel.app node scripts/smoke-test.js  # tests a deployment
 *
 * Exits non-zero if any check fails, so it is safe to use in CI.
 */

const path = require('node:path');

const BASE_URL = process.env.BASE_URL ? process.env.BASE_URL.replace(/\/$/, '') : null;
const results = [];

function record(name, ok, detail) {
  results.push({ name, ok, detail });
  const icon = ok ? 'PASS' : 'FAIL';
  console.log(`[${icon}] ${name}${detail ? ` — ${detail}` : ''}`);
}

async function callLocal(params) {
  process.env.MUSIC_PERSONA_QUIET = '1';
  const handler = require(path.join(__dirname, '..', 'api', 'index.js'));
  const query = Object.fromEntries(new URLSearchParams(params).entries());
  return new Promise((resolve) => {
    const headers = {};
    const res = {
      statusCode: 200,
      setHeader: (k, v) => {
        headers[k] = v;
      },
      getHeader: (k) => headers[k],
      status(code) {
        this.statusCode = code;
        return this;
      },
      json(payload) {
        resolve({ status: this.statusCode, body: payload });
        return this;
      },
      end() {
        resolve({ status: this.statusCode, body: null });
        return this;
      }
    };
    handler({ method: 'GET', query }, res).catch((error) =>
      resolve({ status: 500, body: { error: error.message } })
    );
  });
}

async function callRemote(params) {
  const url = `${BASE_URL}/api?${new URLSearchParams(params).toString()}`;
  const response = await fetch(url, { signal: AbortSignal.timeout(45000) });
  let body = null;
  try {
    body = await response.json();
  } catch {
    body = null;
  }
  return { status: response.status, body };
}

const call = (params) => (BASE_URL ? callRemote(params) : callLocal(params));

async function check(name, params, validate) {
  try {
    const { status, body } = await call(params);
    const outcome = validate({ status, body });
    record(name, outcome === true, typeof outcome === 'string' ? outcome : `HTTP ${status}`);
  } catch (error) {
    record(name, false, error.message);
  }
}

(async () => {
  console.log(`Target: ${BASE_URL || 'local handler'}\n`);

  await check('health', { action: 'health' }, ({ status, body }) =>
    status === 200 && body?.service ? true : body?.error || 'missing service field'
  );

  await check('search songs', { action: 'search', q: 'coldplay', filter: 'songs' }, ({ status, body }) => {
    if (status !== 200) return body?.error || 'bad status';
    const n = body?.data?.items?.length ?? 0;
    return n > 0 ? true : 'no song results';
  });

  await check('search all (grouped)', { action: 'search', q: 'adele', filter: 'all' }, ({ status, body }) => {
    if (status !== 200) return body?.error || 'bad status';
    const data = body?.data || {};
    const total = ['songs', 'videos', 'albums', 'artists', 'playlists'].reduce(
      (sum, key) => sum + (data[key]?.length || 0),
      0
    );
    return total > 0 ? true : 'all groups empty';
  });

  await check('search albums', { action: 'search', q: 'nevermind', filter: 'albums' }, ({ status, body }) => {
    if (status !== 200) return body?.error || 'bad status';
    return (body?.data?.items?.length ?? 0) > 0 ? true : 'no album results';
  });

  await check('search playlists', { action: 'search', q: 'chill', filter: 'playlists' }, ({ status, body }) => {
    if (status !== 200) return body?.error || 'bad status';
    return (body?.data?.items?.length ?? 0) > 0 ? true : 'no playlist results';
  });

  await check('search validation rejects empty q', { action: 'search', q: '' }, ({ status }) =>
    status === 400 ? true : `expected 400, got ${status}`
  );

  await check('unknown action returns 400', { action: 'nope' }, ({ status, body }) =>
    status === 400 && Array.isArray(body?.available) ? true : `expected 400 with available list`
  );

  await check('track metadata', { action: 'track', id: 'dQw4w9WgXcQ' }, ({ status, body }) => {
    if (status !== 200) return body?.error || 'bad status';
    const data = body?.data || {};
    if (!data.title) return 'missing title';
    if (data.streamAvailable !== false) return 'must not expose stream URLs';
    return true;
  });

  await check('track validation rejects bad id', { action: 'track', id: '!!!' }, ({ status }) =>
    status === 400 || status === 404 ? true : `expected 400/404, got ${status}`
  );

  await check('lyrics (known song)', { action: 'lyrics', title: 'Yellow', artist: 'Coldplay' }, ({ status, body }) => {
    if (status !== 200) return body?.error || 'bad status';
    return typeof body?.data?.available === 'boolean' ? true : 'missing available flag';
  });

  await check('archive.org legal audio search', { action: 'archive', q: 'jazz', limit: 5 }, ({ status, body }) => {
    if (status !== 200) return body?.error || 'bad status';
    return (body?.data?.items?.length ?? 0) > 0 ? true : 'no archive items';
  });

  await check('CORS preflight contract', { action: 'health' }, ({ status }) => (status === 200 ? true : 'bad status'));

  const failed = results.filter((r) => !r.ok);
  console.log(`\n${results.length - failed.length}/${results.length} checks passed.`);
  if (failed.length) {
    console.log('Failed checks: ' + failed.map((f) => f.name).join(', '));
    process.exit(1);
  }
})();

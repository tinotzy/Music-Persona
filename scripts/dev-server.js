'use strict';

/**
 * Minimal local emulation of the Vercel Serverless runtime so `api/index.js` can be
 * exercised without `vercel dev`. Node 18+ (`node --watch` friendly).
 *
 *   node scripts/dev-server.js            # http://127.0.0.1:3000
 *   PORT=8080 node scripts/dev-server.js
 */

const http = require('node:http');
const handler = require('../api/index.js');

const port = Number.parseInt(process.env.PORT || '3000', 10);
const host = process.env.HOST || '0.0.0.0';

function makeResponse(res) {
  res.status = (code) => {
    res.statusCode = code;
    return res;
  };
  res.json = (payload) => {
    if (!res.getHeader('Content-Type')) res.setHeader('Content-Type', 'application/json; charset=utf-8');
    res.end(JSON.stringify(payload));
    return res;
  };
  return res;
}

const server = http.createServer(async (req, res) => {
  const url = new URL(req.url, `http://${req.headers.host || 'localhost'}`);
  req.query = Object.fromEntries(url.searchParams.entries());
  makeResponse(res);
  try {
    await handler(req, res);
  } catch (error) {
    if (!res.headersSent) res.status(500).json({ status: 500, error: error.message });
    else res.end();
  }
});

server.listen(port, host, () => {
  console.log(`Music Persona API (local) listening on http://${host}:${port}/api?action=health`);
});

// Sits in front of the screen streamer inside a live session.
//
// The tunnel points here, on port 8000. Anything that is not a control call is
// passed straight through to ws-scrcpy on 8001, including the WebSocket upgrade,
// so the stream keeps working exactly as before. The control calls are real adb
// commands against the running emulator, not a UI pretend.

const http = require('http');
const net = require('net');
const { execFile } = require('child_process');

const PORT = Number(process.env.LIVE_PORT || 8000);
const UPSTREAM = Number(process.env.STREAM_PORT || 8001);
const PKG = process.env.LIVE_PKG || '';

const KEYS = {
  back: 'KEYCODE_BACK',
  home: 'KEYCODE_HOME',
  recents: 'KEYCODE_APP_SWITCH',
  volumedown: 'KEYCODE_VOLUME_DOWN',
  volumeup: 'KEYCODE_VOLUME_UP',
  paste: 'KEYCODE_PASTE',
};

function adb(args, cb) {
  execFile('adb', args, { maxBuffer: 32 * 1024 * 1024, encoding: 'buffer' }, cb);
}

function json(res, code, body) {
  res.writeHead(code, { 'content-type': 'application/json', 'cache-control': 'no-store' });
  res.end(JSON.stringify(body));
}

let rotation = 0;

function handleControl(req, res, url) {
  const name = url.searchParams.get('name') || '';

  if (url.pathname === '/ctl/shot') {
    adb(['exec-out', 'screencap', '-p'], (err, out) => {
      if (err || !out || !out.length) return json(res, 500, { ok: false, error: 'screencap failed' });
      res.writeHead(200, { 'content-type': 'image/png', 'cache-control': 'no-store' });
      res.end(out);
    });
    return true;
  }

  if (url.pathname === '/ctl/text') {
    let body = '';
    req.on('data', (c) => (body += c));
    req.on('end', () => {
      let text = '';
      try { text = JSON.parse(body || '{}').text || ''; } catch (e) { text = ''; }
      if (!text) return json(res, 400, { ok: false, error: 'no text' });
      // adb's input text takes spaces as %s; anything else outside ASCII will not
      // survive the shell, so it is refused rather than half-typed.
      if (/[^\x20-\x7E]/.test(text)) {
        return json(res, 400, { ok: false, error: 'non-ascii text is not supported on this path' });
      }
      const escaped = text.replace(/ /g, '%s').replace(/(["'`$\\])/g, '\\$1');
      adb(['shell', 'input', 'text', escaped], (err) => json(res, err ? 500 : 200, { ok: !err }));
    });
    return true;
  }

  if (url.pathname === '/ctl/key') {
    if (name === 'rotate') {
      rotation = rotation === 0 ? 1 : 0;
      adb(['shell', 'settings', 'put', 'system', 'accelerometer_rotation', '0'], () => {
        adb(['shell', 'settings', 'put', 'system', 'user_rotation', String(rotation)], (err) =>
          json(res, err ? 500 : 200, { ok: !err, rotation }));
      });
      return true;
    }
    const code = KEYS[name];
    if (!code) return json(res, 400, { ok: false, error: 'unknown key' }), true;
    adb(['shell', 'input', 'keyevent', code], (err) => json(res, err ? 500 : 200, { ok: !err }));
    return true;
  }

  if (url.pathname === '/ctl/launch' && PKG) {
    adb(['shell', 'monkey', '-p', PKG, '-c', 'android.intent.category.LAUNCHER', '1'], (err) =>
      json(res, err ? 500 : 200, { ok: !err }));
    return true;
  }

  return false;
}

const server = http.createServer((req, res) => {
  const url = new URL(req.url, 'http://localhost');
  if (url.pathname.startsWith('/ctl/')) {
    if (handleControl(req, res, url)) return;
    return json(res, 404, { ok: false, error: 'unknown control' });
  }

  const proxied = http.request(
    { host: '127.0.0.1', port: UPSTREAM, path: req.url, method: req.method, headers: req.headers },
    (up) => {
      res.writeHead(up.statusCode || 502, up.headers);
      up.pipe(res);
    },
  );
  proxied.on('error', () => {
    res.writeHead(502, { 'content-type': 'text/plain' });
    res.end('streamer is not answering');
  });
  req.pipe(proxied);
});

server.on('upgrade', (req, socket, head) => {
  const up = net.connect(UPSTREAM, '127.0.0.1', () => {
    const headers = Object.entries(req.headers)
      .map(([k, v]) => `${k}: ${v}`)
      .join('\r\n');
    up.write(`${req.method} ${req.url} HTTP/1.1\r\n${headers}\r\n\r\n`);
    if (head && head.length) up.write(head);
    socket.pipe(up).pipe(socket);
  });
  up.on('error', () => socket.destroy());
  socket.on('error', () => up.destroy());
});

server.listen(PORT, '127.0.0.1', () => {
  console.log(`live control on ${PORT}, streaming upstream on ${UPSTREAM}`);
});

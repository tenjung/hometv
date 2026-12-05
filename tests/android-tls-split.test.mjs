import {test, before, after} from 'node:test';
import assert from 'node:assert/strict';
import {mkdtempSync, writeFileSync, rmSync, existsSync, readFileSync} from 'node:fs';
import {tmpdir} from 'node:os';
import {join} from 'node:path';
import {execFileSync, spawn} from 'node:child_process';
import net from 'node:net';
import tls from 'node:tls';
import {once} from 'node:events';

const jdk = process.env.JAVA_HOME || '/Applications/Android Studio.app/Contents/jbr/Contents/Home';
const available = existsSync(join(jdk, 'bin/javac'));
let dir, proxy, port;
before(async () => {
  if (!available) return;
  dir = mkdtempSync(join(tmpdir(), 'hometv-tls-'));
  writeFileSync(join(dir, 'Harness.java'), `package com.hometv.app;
public class Harness {
 public static void main(String[] args) throws Exception {
  try (TlsSplitProxy proxy = new TlsSplitProxy()) {
   System.out.println(proxy.port()); System.out.flush(); System.in.read();
  }
 }
}`);
  execFileSync(join(jdk, 'bin/javac'), ['-d', dir,
    new URL('../android/app/src/main/java/com/hometv/app/TlsSplitProxy.java', import.meta.url).pathname,
    join(dir, 'Harness.java')]);
  proxy = spawn(join(jdk, 'bin/java'), ['-cp', dir, 'com.hometv.app.Harness'], {stdio:['pipe','pipe','inherit']});
  const [line] = await once(proxy.stdout, 'data');
  port = Number(line.toString().trim());
});
after(async () => {
  if (proxy) { const exited = once(proxy, 'exit'); proxy.stdin.end('\n'); await exited; }
  if (dir) rmSync(dir, {recursive:true, force:true});
});

async function listen(server) {
  server.listen(0, '127.0.0.1'); await once(server, 'listening');
  return server.address().port;
}
async function tunnel(targetPort) {
  const socket = net.connect(port, '127.0.0.1');
  await once(socket, 'connect');
  socket.write(`CONNECT 127.0.0.1:${targetPort} HTTP/1.1\r\nHost: 127.0.0.1:${targetPort}\r\n\r\n`);
  const [response] = await once(socket, 'data');
  assert.match(response.toString(), /^HTTP\/1.1 200/);
  return socket;
}

test('splitting preserves ClientHello bytes, later bytes and half-close responses', {skip:!available, timeout:15000}, async () => {
  const received = [];
  const server = net.createServer({allowHalfOpen:true}, socket => {
    socket.on('data', bytes => received.push(bytes));
    socket.on('end', () => socket.end('response-after-half-close'));
  });
  const target = await listen(server);
  try {
    const socket = await tunnel(target);
    const chunks = []; socket.on('data', b => chunks.push(b));
    const ended = once(socket, 'end');
    const hello = Buffer.alloc(193, 65); hello[0] = 1;
    const record = Buffer.concat([Buffer.from([22,3,1,0,193]), hello]);
    // Simulate arbitrary TCP boundaries in the incoming record.
    socket.write(record.subarray(0, 2));
    socket.write(record.subarray(2, 27));
    socket.end(Buffer.concat([record.subarray(27), Buffer.from('later-data')]));
    await ended;
    assert.equal(Buffer.concat(chunks).toString(), 'response-after-half-close');
    const bytes = Buffer.concat(received), bodies = [];
    let cursor = 0;
    while (bytes[cursor] === 22) {
      const length = bytes.readUInt16BE(cursor + 3);
      assert.ok(length > 0 && length <= 32);
      bodies.push(bytes.subarray(cursor + 5, cursor + 5 + length)); cursor += 5 + length;
    }
    assert.ok(bodies.length > 1);
    assert.deepEqual(Buffer.concat(bodies), hello);
    assert.equal(bytes.subarray(cursor).toString(), 'later-data');
  } finally { await new Promise(resolve => server.close(resolve)); }
});

test('real TLS handshake and certificate validation work through split records', {skip:!available, timeout:20000}, async () => {
  const key = join(dir, 'key.pem'), cert = join(dir, 'cert.pem');
  execFileSync('openssl', ['req','-x509','-newkey','rsa:2048','-nodes','-keyout',key,'-out',cert,
    '-subj','/CN=localhost','-days','1'], {stdio:'ignore'});
  const server = tls.createServer({key:readFileSync(key), cert:readFileSync(cert)}, socket => {
    socket.once('data', () => socket.end('TLS response'));
  });
  const target = await listen(server);
  try {
    const socket = await tunnel(target);
    const secure = tls.connect({socket, servername:'localhost', ca:readFileSync(cert)});
    await once(secure, 'secureConnect');
    assert.equal(secure.authorized, true);
    const data = []; secure.on('data', bytes => data.push(bytes));
    const ended = once(secure, 'end'); secure.write('request'); await ended;
    assert.equal(Buffer.concat(data).toString(), 'TLS response');
  } finally { await new Promise(resolve => server.close(resolve)); }
});

test('malformed proxy requests fail explicitly', {skip:!available, timeout:10000}, async () => {
  const socket = net.connect(port, '127.0.0.1'); await once(socket, 'connect');
  socket.write('GET / HTTP/1.1\r\n\r\n');
  const [response] = await once(socket, 'data');
  assert.match(response.toString(), /^HTTP\/1.1 502/); socket.destroy();
});

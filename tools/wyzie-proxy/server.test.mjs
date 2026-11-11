import assert from 'node:assert/strict';
import { test } from 'node:test';
import { createProxy, loadKey } from './server.mjs';

const secret = 'dummy-key-for-tests';
const signed = 'https://sub.wyzie.io/c/abc/id/1?format=srt&encoding=UTF-8&tok=signed-example';
const srt = '1\n00:00:00,000 --> 00:00:01,200\nMerhaba\n';
const row = { url: signed, language: 'tr', format: 'srt', release: 'Film.1080p', display: 'Turkish' };
const search = '/search?id=123&language=tr';

function invoke(proxy, url, options = {}) {
    return new Promise((resolve) => {
        let status, headers;
        proxy.emit('request', { method: 'GET', url, headers: { host: '10.0.2.2:8787', 'x-filmhub-client': 'subtitle-prototype' },
            socket: { localPort: 8787 }, ...options }, {
            writeHead(code, values) { status = code; headers = values; },
            end(body) { resolve({ status, headers, body }); },
        });
    });
}

test('search sends the key only to the provider and returns opaque IDs for usable files', async () => {
    const calls = [];
    const proxy = createProxy(secret, async (url, options) => {
        calls.push(url);
        assert.equal(options.redirect, 'error');
        assert.ok(options.signal instanceof AbortSignal);
        if (url.pathname !== '/search') return new Response(srt);
        return Response.json([row, row, { ...row, language: 'en' }, { ...row, format: 'ass' },
            { ...row, url: 'https://other.test/c/a?tok=bad' },
            { ...row, url: 'https://sub.wyzie.io/c/../search?tok=bad' },
            { ...row, url: 'https://sub.wyzie.io/c/a' }]);
    });
    const result = await invoke(proxy, search);
    assert.equal(result.status, 200);
    assert.equal(calls[0].origin, 'https://sub.wyzie.io');
    assert.deepEqual(Object.fromEntries(calls[0].searchParams),
        { id: '123', language: 'tr', format: 'srt,vtt', limit: '8', key: secret });
    assert.ok(!result.body.includes('signed-example') && !result.body.includes(secret));
    const [entry, extra] = JSON.parse(result.body);
    assert.equal(extra, undefined);
    assert.deepEqual(entry, { id: entry.id, language: 'tr', format: 'srt', release: 'Film.1080p', display: 'Turkish' });
    const downloaded = await invoke(proxy, `/subtitle/${entry.id}`);
    assert.equal(downloaded.status, 200);
    assert.equal(downloaded.body, srt);
    assert.equal(downloaded.headers['Content-Type'], 'application/x-subrip; charset=utf-8');
    assert.equal(calls[1].href, signed);
    assert.equal((await invoke(proxy, `/subtitle/${entry.id}`)).status, 404);
    assert.equal(calls.length, 2);
});

test('invalid query, remote host, browser request and methods never call the provider', async () => {
    let calls = 0;
    const proxy = createProxy(secret, () => { calls++; });
    for (const query of ['/search?id=0&language=tr', '/search?id=2147483648&language=tr',
        '/search?id=123&language=en', '/search?id=123&language=de', `${search}&id=456`, `${search}&season=1`, '/search?id=123',
        '/search?id=tt0000000&language=tr', `${search}&episode=1`, `${search}&season=1&episode=0`,
        `${search}&season=-1&episode=1`, `${search}&season=1&episode=1&episode=2`]) {
        assert.equal((await invoke(proxy, query)).status, 400);
    }
    assert.equal((await invoke(proxy, search, { method: 'POST' })).status, 405);
    assert.equal((await invoke(proxy, search, { headers: { host: 'rebound.test:8787' } })).status, 403);
    assert.equal((await invoke(proxy, search, { headers: { host: '127.0.0.1:8787' } })).status, 403);
    assert.equal((await invoke(proxy, search, { headers: { host: '127.0.0.1:8787', origin: 'https://site.test',
        'x-filmhub-client': 'subtitle-prototype' } })).status, 403);
    assert.equal((await invoke(proxy, '/subtitle/00000000-0000-0000-0000-000000000000')).status, 404);
    assert.equal(calls, 0);
});

test('IMDb movies and fully specified episodes request only Turkish subtitles', async () => {
    const queries = [];
    const proxy = createProxy(secret, (url) => {
        queries.push(Object.fromEntries(url.searchParams));
        return Response.json([row, { ...row, url: signed.replace('id/1', 'id/2'), language: 'en' }]);
    });
    for (const route of ['/search?id=tt0944947&language=tr', '/search?id=tt0944947&language=tr&season=0&episode=2',
        '/search?id=1399&language=tr&season=1&episode=3']) {
        const result = await invoke(proxy, route);
        assert.equal(result.status, 200);
        assert.deepEqual(JSON.parse(result.body).map((result) => result.language), ['tr']);
    }
    assert.deepEqual(queries.map(({ id, language, season, episode }) => ({ id, language, season, episode })), [
        { id: 'tt0944947', language: 'tr', season: undefined, episode: undefined },
        { id: 'tt0944947', language: 'tr', season: '0', episode: '2' },
        { id: '1399', language: 'tr', season: '1', episode: '3' },
    ]);
});

test('provider no-match, errors and timeouts are generic and preserve key secrecy', async () => {
    const missing = createProxy(secret, () => new Response('provider message', { status: 404 }));
    assert.equal((await invoke(missing, search)).body, '[]');
    const unauthorized = createProxy(secret, () => new Response(secret, { status: 403 }));
    assert.deepEqual(JSON.parse((await invoke(unauthorized, search)).body), { error: 'search_unavailable' });
    const failed = createProxy(secret, () => { throw new Error(secret); });
    assert.equal((await invoke(failed, search)).status, 502);
    assert.ok(!(await invoke(failed, search)).body.includes(secret));
    const delayed = createProxy(secret, (_, { signal }) => new Promise((_, reject) => {
        signal.addEventListener('abort', () => reject(signal.reason));
        setTimeout(() => {}, 30);
    }), 5);
    assert.equal((await invoke(delayed, search)).status, 504);
});

test('download rejects malformed and oversized responses and accepts timed WebVTT', async () => {
    const vtt = 'WEBVTT\n\n00:00.000 --> 00:01.200\nMerhaba\n';
    const bodies = ['<html>error</html>', ' '.repeat(256 * 1024 + 1), vtt];
    const proxy = createProxy(secret, (url) => url.pathname === '/search' ?
        Response.json([{ ...row, format: 'vtt' }]) : new Response(bodies.shift()));
    const [entry] = JSON.parse((await invoke(proxy, search)).body);
    const route = `/subtitle/${entry.id}`;
    assert.equal((await invoke(proxy, route)).status, 502);
    assert.equal((await invoke(proxy, route)).status, 502);
    const result = await invoke(proxy, route);
    assert.equal(result.status, 200);
    assert.equal(result.headers['Content-Type'], 'text/vtt; charset=utf-8');
    assert.equal(result.body, vtt);
});

test('environment key takes precedence and missing configuration stays absent', () => {
    assert.equal(loadKey({ WYZIE_API_KEY: ` ${secret} ` }, '/unreadable'), secret);
    assert.equal(loadKey({}, '/unreadable'), undefined);
});

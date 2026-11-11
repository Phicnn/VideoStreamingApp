import { randomUUID } from 'node:crypto';
import { readFileSync } from 'node:fs';
import { createServer } from 'node:http';
import { pathToFileURL } from 'node:url';

const origin = 'https://sub.wyzie.io';
const port = 8787;
const resultLimit = 8;
const maxBytes = 256 * 1024;
const downloadLifetime = 15 * 60 * 1000;
const downloadId = /^[0-9a-f]{8}(?:-[0-9a-f]{4}){3}-[0-9a-f]{12}$/;
const language = 'tr';
const contentTypes = { srt: 'application/x-subrip', vtt: 'text/vtt' };

function send(response, status, body, type = 'application/json; charset=utf-8') {
    response.writeHead(status, {
        'Content-Type': type,
        'Cache-Control': 'no-store',
        'X-Content-Type-Options': 'nosniff',
    });
    response.end(typeof body === 'string' ? body : JSON.stringify(body));
}

async function readText(response) {
    const reader = response.body?.getReader();
    if (!reader) throw new Error('Missing response body');
    const decoder = new TextDecoder('utf-8', { fatal: true });
    let length = 0;
    let result = '';
    try {
        while (true) {
            const { value, done } = await reader.read();
            if (done) return result + decoder.decode();
            length += value.length;
            if (length > maxBytes) throw new Error('Response too large');
            result += decoder.decode(value, { stream: true });
        }
    } finally {
        void reader.cancel().catch(() => {});
    }
}

function signedDownload(value) {
    if (typeof value !== 'string' || !value.startsWith(`${origin}/c/`) || value.length > 4096) return null;
    if (!URL.canParse(value)) return null;
    const url = new URL(value);
    const token = url.searchParams.get('tok');
    return url.origin === origin && url.pathname.startsWith('/c/') && !url.hash &&
        token && url.searchParams.getAll('tok').length === 1 && !url.searchParams.has('key') ? url : null;
}

function label(value, key) {
    if (typeof value !== 'string' || value.includes(key)) return '';
    return value.replace(/[\p{C}]/gu, ' ').trim().slice(0, 120);
}

function isTimedText(text, format) {
    if (!text || text.includes('\0')) return false;
    if (format === 'srt') return /^\s*\d+[\t ]*\r?\n[\t ]*\d+:\d{2}:\d{2}(?:,\d+)?\s+-->\s+\d+:\d{2}:\d{2}(?:,\d+)?/m.test(text);
    return /^WEBVTT(?:[ \t][^\r\n]*)?\r?\n/.test(text) &&
        /^(?:\d+:)?\d{2}:\d{2}\.\d{3}\s+-->\s+(?:\d+:)?\d{2}:\d{2}\.\d{3}/m.test(text);
}

export function createProxy(key, upstreamFetch = fetch, timeoutMs = 6000) {
    if (!key?.trim()) throw new Error('Set WYZIE_API_KEY before starting the subtitle proxy.');
    const downloads = new Map();
    const loading = new Set();
    let pending = 0;
    const requestUpstream = (url) => upstreamFetch(url, {
        redirect: 'error',
        signal: AbortSignal.timeout(timeoutMs),
    });

    return createServer({ requestTimeout: 10000, headersTimeout: 5000 }, async (request, response) => {
        const serverPort = request.socket.localPort;
        const localHosts = ['127.0.0.1', 'localhost', '10.0.2.2'].map((host) => `${host}:${serverPort}`);
        if (!localHosts.includes(request.headers.host) || request.headers.origin || request.headers['sec-fetch-site'] ||
            request.headers['x-filmhub-client'] !== 'subtitle-prototype') {
            return send(response, 403, { error: 'forbidden' });
        }
        if (request.method !== 'GET') return send(response, 405, { error: 'method_not_allowed' });
        if (!request.url?.startsWith('/') || request.url.startsWith('//') || request.url.length > 256) {
            return send(response, 400, { error: 'invalid_request' });
        }
        if (pending >= 4) return send(response, 429, { error: 'busy' });
        pending++;
        try {
            const url = new URL(request.url, 'http://127.0.0.1');
            if (url.pathname === '/search') {
                const id = url.searchParams.get('id');
                const season = url.searchParams.get('season');
                const episode = url.searchParams.get('episode');
                const episodic = season !== null || episode !== null;
                const validTmdb = /^[1-9]\d{0,9}$/.test(id) && Number(id) <= 2147483647;
                const validImdb = /^tt\d{7,10}$/.test(id) && Number(id.slice(2)) > 0;
                if ((!validTmdb && !validImdb) || url.searchParams.get('language') !== language ||
                    url.searchParams.size !== (episodic ? 4 : 2) ||
                    (episodic && (!/^(?:0|[1-9]\d{0,3})$/.test(season) || !/^[1-9]\d{0,3}$/.test(episode)))) {
                    return send(response, 400, { error: 'invalid_query' });
                }
                const search = new URL('/search', origin);
                search.search = new URLSearchParams({ id, language, limit: String(resultLimit), format: 'srt,vtt', key });
                if (episodic) {
                    search.searchParams.set('season', season);
                    search.searchParams.set('episode', episode);
                }
                const upstream = await requestUpstream(search);
                if (!upstream.ok) {
                    await upstream.body?.cancel();
                    if (upstream.status === 404) return send(response, 200, []);
                    return send(response, 502, { error: 'search_unavailable' });
                }
                const results = JSON.parse(await readText(upstream));
                if (!Array.isArray(results)) throw new Error('Invalid results');
                const safe = [];
                const seen = new Set();
                for (const result of results) {
                    if (safe.length >= resultLimit) break;
                    const format = result?.format;
                    if (result?.language !== language || (format !== 'srt' && format !== 'vtt')) continue;
                    const download = signedDownload(result.url);
                    if (!download || seen.has(download.href) || download.href.includes(key)) continue;
                    seen.add(download.href);
                    const opaqueId = randomUUID();
                    if (downloads.size >= 128) downloads.delete(downloads.keys().next().value);
                    downloads.set(opaqueId, { url: download, format, until: Date.now() + downloadLifetime });
                    safe.push({ id: opaqueId, language, format, release: label(result.release, key),
                        display: label(result.display, key) });
                }
                return send(response, 200, safe);
            }
            const id = url.pathname.startsWith('/subtitle/') ? url.pathname.slice(10) : '';
            if (url.search || !downloadId.test(id)) return send(response, 404, { error: 'not_found' });
            const subtitle = downloads.get(id);
            if (!subtitle || subtitle.until < Date.now()) {
                downloads.delete(id);
                return send(response, 404, { error: 'subtitle_expired' });
            }
            if (loading.has(id)) return send(response, 429, { error: 'busy' });
            loading.add(id);
            try {
                const upstream = await requestUpstream(subtitle.url);
                if (!upstream.ok) {
                    await upstream.body?.cancel();
                    return send(response, 502, { error: 'download_unavailable' });
                }
                const text = await readText(upstream);
                if (!isTimedText(text, subtitle.format) || text.includes(key)) {
                    return send(response, 502, { error: 'invalid_subtitle' });
                }
                downloads.delete(id);
                return send(response, 200, text, `${contentTypes[subtitle.format]}; charset=utf-8`);
            } finally {
                loading.delete(id);
            }
        } catch (error) {
            const status = error?.name === 'TimeoutError' || error?.name === 'AbortError' ? 504 : 502;
            send(response, status, { error: 'upstream_unavailable' });
        } finally {
            pending--;
        }
    });
}

export function loadKey(env = process.env, file = new URL('../../local.properties', import.meta.url)) {
    if (env.WYZIE_API_KEY?.trim()) return env.WYZIE_API_KEY.trim();
    try {
        return readFileSync(file, 'utf8').match(/^[\t ]*WYZIE_API_KEY[\t ]*=[\t ]*([^\r\n]+)$/m)?.[1].trim();
    } catch {
        return undefined;
    }
}

if (process.argv[1] && pathToFileURL(process.argv[1]).href === import.meta.url) {
    const key = loadKey();
    if (!key) {
        console.error('Set WYZIE_API_KEY in the environment or in ignored local.properties.');
        process.exitCode = 1;
    } else {
        createProxy(key).once('error', () => {
            console.error('Unable to start the subtitle proxy on loopback port 8787.');
            process.exitCode = 1;
        }).listen(port, '127.0.0.1', () => console.log('Subtitle proxy listening on 127.0.0.1:8787.'));
    }
}

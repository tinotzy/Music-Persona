'use strict';

/**
 * Music Persona — metadata & discovery API (Vercel Serverless Function, Node 20+).
 *
 * Design notes
 * ------------
 * 1. This backend only ever serves *catalogue metadata* (titles, artists, artwork,
 *    durations, browse IDs) and legal free-to-stream audio. It deliberately does NOT
 *    resolve or proxy audio streams for YouTube / YouTube Music content: doing so
 *    bypasses the platform's access controls and violates its terms. The Android app
 *    opens those items in the official YouTube Music app instead.
 * 2. No cookies, tokens or credentials are stored or required. The InnerTube key is a
 *    public web-client value that is scraped at runtime and cached in memory.
 * 3. Every upstream call is time-boxed, every query parameter is validated, and every
 *    response is a predictable JSON envelope:
 *        { status, source, data }            on success
 *        { status, error, hint?, available? } on failure
 */

const YTM_ORIGIN = 'https://music.youtube.com';
const YTM_WEB_CLIENT_VERSION_FALLBACK = '1.20241209.01.00';
// Public InnerTube key of the YouTube Music web client (embedded in every page load).
const YTM_WEB_KEY_FALLBACK = 'AIzaSyC9XL3ZjWddXya6X74dJoCTL-WEYFDNX30';
const LRCLIB = 'https://lrclib.net';
const ARCHIVE = 'https://archive.org';
const AUDIUS_API = 'https://discoveryprovider.audius.co/v1';
const AUDIUS_APP = 'MusicPersona';

const UA =
  'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 (KHTML, like Gecko) ' +
  'Chrome/131.0.0.0 Safari/537.36';

const SEARCH_FILTERS = {
  all: null,
  songs: 'EgWKAQIIAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  videos: 'EgWKAQIQAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  albums: 'EgWKAQIYAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  artists: 'EgWKAQIgAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  playlists: 'EgeKAQQoADgBahIQBRADEAkQChAREBAQBBAOEBU%3D'
};

const BROWSE_IDS = {
  home: 'FEmusic_home',
  charts: 'FEmusic_charts',
  explore: 'FEmusic_explore',
  newReleases: 'FEmusic_new_releases',
  moods: 'FEmusic_moods_and_genres'
};

/* ------------------------------------------------------------------ helpers */

class ApiError extends Error {
  constructor(status, message, hint) {
    super(message);
    this.status = status;
    this.hint = hint;
  }
}

const TTL_SESSION = 20 * 60 * 1000;
const TTL_CACHE = 5 * 60 * 1000;
const cache = new Map();

function cacheGet(key) {
  const hit = cache.get(key);
  if (!hit) return null;
  if (Date.now() - hit.at > hit.ttl) {
    cache.delete(key);
    return null;
  }
  return hit.value;
}

function cachePut(key, value, ttl = TTL_CACHE) {
  if (cache.size > 200) cache.clear();
  cache.set(key, { value, at: Date.now(), ttl });
  return value;
}

async function fetchWithTimeout(url, options = {}, ms = 12000) {
  return fetch(url, { ...options, signal: AbortSignal.timeout(ms) });
}

function str(value, max = 512) {
  if (value == null) return '';
  return String(value).slice(0, max);
}

function clampInt(value, min, max, fallback) {
  const n = Number.parseInt(String(value ?? ''), 10);
  if (!Number.isFinite(n)) return fallback;
  return Math.min(max, Math.max(min, n));
}

/* --------------------------------------------------------------- InnerTube */

let session = null;
let sessionAt = 0;

async function getSession() {
  if (session && Date.now() - sessionAt < TTL_SESSION) return session;
  let apiKey = null;
  let clientVersion = null;
  try {
    const response = await fetchWithTimeout(YTM_ORIGIN, { headers: { 'User-Agent': UA, 'Accept-Language': 'en-US,en;q=0.9' } }, 12000);
    if (response.ok) {
      const html = await response.text();
      apiKey = html.match(/"INNERTUBE_API_KEY":\s*"([^"]+)"/)?.[1] || null;
      clientVersion = html.match(/"INNERTUBE_CLIENT_VERSION":\s*"([^"]+)"/)?.[1] || null;
    }
  } catch {
    /* handled by the fallback below */
  }
  session = {
    apiKey: apiKey || YTM_WEB_KEY_FALLBACK,
    context: {
      client: {
        clientName: 'WEB_REMIX',
        clientVersion: clientVersion || YTM_WEB_CLIENT_VERSION_FALLBACK,
        hl: 'en',
        gl: 'US'
      }
    }
  };
  sessionAt = Date.now();
  return session;
}

async function innerTube(endpoint, payload, { retry = true } = {}) {
  const cfg = await getSession();
  const response = await fetchWithTimeout(
    `${YTM_ORIGIN}/youtubei/v1/${endpoint}?key=${encodeURIComponent(cfg.apiKey)}&prettyPrint=false`,
    {
      method: 'POST',
      headers: {
        'User-Agent': UA,
        'Content-Type': 'application/json',
        'Accept-Language': 'en-US,en;q=0.9',
        Origin: YTM_ORIGIN,
        Referer: `${YTM_ORIGIN}/`,
        'X-YouTube-Client-Name': '67',
        'X-YouTube-Client-Version': cfg.context.client.clientVersion
      },
      body: JSON.stringify({ context: cfg.context, ...payload })
    },
    20000
  );

  if (response.status === 400 || response.status === 403) {
    // Stale key / client version: refresh the session once, then retry.
    session = null;
    if (retry) return innerTube(endpoint, payload, { retry: false });
    throw new ApiError(502, 'YouTube Music menolak permintaan (kunci sesi kedaluwarsa).', 'Coba lagi beberapa saat lagi.');
  }
  if (!response.ok) {
    throw new ApiError(502, `YouTube Music membalas HTTP ${response.status}.`, 'Layanan upstream sedang bermasalah.');
  }
  return response.json();
}

/* ------------------------------------------------------------ tree walking */

function* walk(node, depth = 0) {
  if (node == null || depth > 24) return;
  if (Array.isArray(node)) {
    for (const child of node) yield* walk(child, depth + 1);
    return;
  }
  if (typeof node !== 'object') return;
  yield node;
  for (const key of Object.keys(node)) yield* walk(node[key], depth + 1);
}

function textOf(node) {
  if (!node) return '';
  if (typeof node === 'string') return node;
  if (node.simpleText) return str(node.simpleText);
  if (Array.isArray(node.runs)) return node.runs.map((r) => str(r?.text, 256)).join('');
  return '';
}

function runsOf(column) {
  const renderer = column?.musicResponsiveListItemFlexColumnRenderer;
  return Array.isArray(renderer?.text?.runs) ? renderer.text.runs : [];
}

function thumbnailsOf(renderer) {
  const thumbs =
    renderer?.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails ||
    renderer?.thumbnailRenderer?.musicThumbnailRenderer?.thumbnail?.thumbnails ||
    renderer?.thumbnail?.croppedSquareThumbnailRenderer?.thumbnail?.thumbnails ||
    [];
  return thumbs
    .filter((t) => t && t.url)
    .map((t) => ({ url: str(t.url, 1024), width: t.width || 0, height: t.height || 0 }));
}

function bestThumb(thumbs) {
  if (!thumbs || thumbs.length === 0) return null;
  return thumbs[thumbs.length - 1].url;
}

function timeToSeconds(value) {
  const text = str(value, 24).trim();
  if (!/^\d+(:\d{1,2}){1,2}$/.test(text)) return null;
  const parts = text.split(':').map((p) => Number.parseInt(p, 10));
  return parts.reduce((acc, part) => acc * 60 + part, 0);
}

function inferType({ videoId, browseId }) {
  if (browseId) {
    if (browseId.startsWith('MPREb_')) return 'album';
    if (browseId.startsWith('VL')) return 'playlist';
    if (browseId.startsWith('UC')) return 'artist';
    if (browseId.startsWith('MPLYt_')) return 'lyrics';
    if (browseId.startsWith('FEmusic')) return 'shelf';
  }
  if (videoId) return 'song';
  return 'unknown';
}

/** Map a `musicResponsiveListItemRenderer` (a list row). */
function mapRow(item) {
  const r = item?.musicResponsiveListItemRenderer;
  if (!r) return null;
  const c0 = runsOf(r.flexColumns?.[0]);
  const c1 = runsOf(r.flexColumns?.[1]);
  const c2 = runsOf(r.flexColumns?.[2]);

  const videoId =
    r.playlistItemData?.videoId ||
    r.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint
      ?.watchEndpoint?.videoId ||
    r.navigationEndpoint?.watchEndpoint?.videoId ||
    c0[0]?.navigationEndpoint?.watchEndpoint?.videoId ||
    null;

  const browseId =
    r.navigationEndpoint?.browseEndpoint?.browseId ||
    c0[0]?.navigationEndpoint?.browseEndpoint?.browseId ||
    null;

  const artists = [];
  const albums = [];
  for (const run of [...c1, ...c2]) {
    const endpoint = run?.navigationEndpoint?.browseEndpoint;
    if (!endpoint?.browseId) continue;
    if (endpoint.browseId.startsWith('UC')) artists.push({ name: str(run.text, 256), id: endpoint.browseId });
    if (endpoint.browseId.startsWith('MPREb_')) albums.push({ name: str(run.text, 256), id: endpoint.browseId });
  }

  const durationText = [...c1, ...c2]
    .map((run) => str(run.text, 24))
    .find((text) => /^\d+(:\d{1,2}){1,2}$/.test(text.trim()));
  const fixedDuration = r.fixedColumns?.[0]?.musicResponsiveListItemFixedColumnRenderer;
  const duration = durationText || textOf(fixedDuration?.text) || null;

  const thumbs = thumbnailsOf(r);
  let type = inferType({ videoId, browseId });
  const indexText = (textOf(r.flexColumns?.[1]?.musicResponsiveListItemFlexColumnRenderer) || '').toLowerCase();
  if (indexText.includes('video')) type = 'video';

  const title = textOf(c0[0]) || textOf(r.flexColumns?.[0]?.musicResponsiveListItemFlexColumnRenderer?.text);
  const subtitle = [...c1, ...c2]
    .map((run) => str(run.text, 128).trim())
    .filter(Boolean)
    .join(' • ');

  return {
    type,
    title: str(title, 300),
    subtitle: str(subtitle || (artists[0]?.name ?? ''), 400),
    videoId: videoId || null,
    browseId: browseId || (videoId ? null : null),
    artists,
    album: albums[0] || null,
    duration,
    durationSeconds: timeToSeconds(indexText && /^\d/.test(indexText) ? indexText : duration),
    thumbnail: bestThumb(thumbs),
    thumbnails: thumbs,
    explicit: !!r.badges?.some?.((b) => (b?.musicInlineBadgeRenderer?.icon?.iconType || '') === 'MUSIC_EXPLICIT_BADGE')
  };
}

/** Map a `musicTwoRowItemRenderer` (a carousel card). */
function mapCard(item) {
  const r = item?.musicTwoRowItemRenderer;
  if (!r) return null;
  const browseId = r.navigationEndpoint?.browseEndpoint?.browseId || null;
  const videoId = r.navigationEndpoint?.watchEndpoint?.videoId || null;
  const title = textOf(r.title);
  const subtitle = Array.isArray(r.subtitle?.runs)
    ? r.subtitle.runs.map((run) => str(run.text, 128).trim()).filter(Boolean).join(' • ')
    : textOf(r.subtitle);
  const thumbs = thumbnailsOf(r);
  let type = inferType({ videoId, browseId });
  const menu = JSON.stringify(r.menu || {});
  if (!browseId && !videoId) return null;
  if (type === 'song' && /MPREb_/.test(menu)) type = 'video';
  if (type === 'unknown') return null;
  return {
    type,
    title: str(title, 300),
    subtitle: str(subtitle, 400),
    videoId: videoId || null,
    browseId: browseId || null,
    artists: [],
    album: null,
    duration: null,
    durationSeconds: null,
    thumbnail: bestThumb(thumbs),
    thumbnails: thumbs,
    explicit: false
  };
}

/** Collect every shelf (shelf/carousel/grid) in a response tree. */
function extractShelves(root) {
  const shelves = [];
  for (const node of walk(root)) {
    const shelf =
      node.musicShelfRenderer ||
      node.musicCarouselShelfRenderer ||
      node.musicPlaylistShelfRenderer ||
      node.gridRenderer;
    if (!shelf) continue;
    const rawContents =
      shelf.contents ||
      shelf.items ||
      shelf.items?.map?.((i) => i) ||
      [];
    const contents = Array.isArray(rawContents)
      ? rawContents
      : rawContents?.musicCarouselShelfRenderer?.contents || [];
    const items = contents
      .map((entry) => mapRow(entry) || mapCard(entry))
      .filter(Boolean);
    if (items.length === 0) continue;
    const title =
      textOf(shelf.title) ||
      textOf(shelf.header?.musicCarouselShelfBasicHeaderRenderer?.title) ||
      textOf(shelf.header?.musicHeaderRenderer?.title) ||
      '';
    shelves.push({
      title: str(title, 200),
      itemCount: items.length,
      items
    });
  }
  // De-duplicate identical shelves that can appear in both browse trees.
  const seen = new Set();
  return shelves.filter((shelf) => {
    const key = shelf.title + ':' + shelf.items.slice(0, 3).map((i) => i.title).join('|');
    if (seen.has(key)) return false;
    seen.add(key);
    return true;
  });
}

/** Extract the header block of a browse response (album / artist / playlist). */
function extractHeader(root) {
  for (const node of walk(root)) {
    const header =
      node.musicDetailHeaderRenderer ||
      node.musicResponsiveHeaderRenderer ||
      node.musicImmersiveHeaderRenderer ||
      node.musicVisualHeaderRenderer ||
      node.musicEditablePlaylistDetailHeaderRenderer?.header;
    if (!header) continue;

    const title =
      textOf(header.title) ||
      textOf(header.straplineTextOne?.runs ? { runs: header.straplineTextOne.runs } : null) ||
      '';
    const subtitleRuns = Array.isArray(header.subtitle?.runs)
      ? header.subtitle.runs
      : Array.isArray(header.subtitle?.runs)
        ? header.subtitle.runs
        : [];

    const subtitle = subtitleRuns.map((run) => str(run.text, 128).trim()).filter(Boolean).join(' • ');
    const description =
      textOf(header.description) ||
      textOf(header.description?.musicDescriptionShelfRenderer?.description) ||
      '';

    const thumbs = thumbnailsOf(header);
    const secondSubtitle = header.secondSubtitle?.runs
      ? header.secondSubtitle.runs.map((run) => str(run.text, 64)).join(' ')
      : '';

    let year = null;
    let trackCount = null;
    for (const run of [...subtitleRuns, ...(header.secondSubtitle?.runs || [])]) {
      const text = str(run.text, 64).trim();
      const yearMatch = text.match(/^(19|20)\d{2}$/);
      if (yearMatch) year = Number.parseInt(text, 10);
      const countMatch = text.match(/^(\d+)\s*(song|track|lagu)/i);
      if (countMatch) trackCount = Number.parseInt(countMatch[1], 10);
    }

    return {
      title: str(title, 300),
      subtitle: str(subtitle, 400),
      description: str(description, 4000),
      secondSubtitle: str(secondSubtitle, 200),
      year,
      trackCount,
      thumbnail: bestThumb(thumbs),
      thumbnails: thumbs,
      browseId:
        header.title?.runs?.[0]?.navigationEndpoint?.browseEndpoint?.browseId ||
        header.navigationEndpoint?.browseEndpoint?.browseId ||
        null
    };
  }
  return null;
}

function extractTopResult(root) {
  for (const node of walk(root)) {
    const card = node.musicResponsiveListItemRenderer || node.musicTwoRowItemRenderer;
    if (!card) continue;
    const mapped = node.musicResponsiveListItemRenderer ? mapRow(node) : mapCard(node);
    if (mapped) return mapped;
  }
  return null;
}

/* ----------------------------------------------------------------- search */

async function search(query, filter) {
  if (!query || !query.trim()) throw new ApiError(400, 'Parameter "q" wajib diisi.');
  const cleanQuery = query.trim().slice(0, 200);
  const key = `search:${filter}:${cleanQuery.toLowerCase()}`;
  const cached = cacheGet(key);
  if (cached) return cached;

  const payload = { query: cleanQuery, params: SEARCH_FILTERS[filter] || undefined };
  if (!payload.params) delete payload.params;
  const data = await innerTube('search', payload);

  if (filter !== 'all') {
    const result = {
      query: cleanQuery,
      filter,
      items: extractShelves(data).flatMap((shelf) => shelf.items),
      shelves: extractShelves(data)
    };
    return cachePut(key, result);
  }

  // filter === 'all': group the shelf sections by their type annotation.
  const grouped = { songs: [], videos: [], albums: [], artists: [], playlists: [] };
  const shelves = extractShelves(data);
  for (const shelf of shelves) {
    const label = shelf.title.toLowerCase();
    let bucket = null;
    if (label.includes('song')) bucket = 'songs';
    else if (label.includes('video')) bucket = 'videos';
    else if (label.includes('album')) bucket = 'albums';
    else if (label.includes('artist')) bucket = 'artists';
    else if (label.includes('playlist')) bucket = 'playlists';
    for (const item of shelf.items) {
      const target = bucket || `${item.type}s`;
      const list = grouped[target];
      if (list && !list.some((existing) => existing.title === item.title && existing.videoId === item.videoId)) {
        list.push(item);
      }
    }
  }
  const result = { query: cleanQuery, filter: 'all', topResult: extractTopResult(data), shelves, ...grouped };
  return cachePut(key, result);
}

/* ------------------------------------------------------------------ track */

function parseVideoId(input) {
  const raw = str(input, 300).trim();
  const match = raw.match(
    /(?:youtu\.be\/|(?:music\.)?youtube\.com\/(?:watch\?v=|embed\/|shorts\/))([A-Za-z0-9_-]{11})/
  );
  if (match) return match[1];
  if (/^[A-Za-z0-9_-]{11}$/.test(raw)) return raw;
  return null;
}

async function resolveVideoId(input) {
  const direct = parseVideoId(input);
  if (direct) return direct;
  if (!input || !str(input).trim()) throw new ApiError(400, 'Parameter "id" atau "q" wajib diisi.');
  const found = await search(input, 'songs');
  const id = found.items.find((item) => item.videoId)?.videoId;
  if (!id) throw new ApiError(404, 'Lagu tidak ditemukan.', 'Coba kata kunci lain.');
  return id;
}

async function trackInfo(input) {
  const videoId = await resolveVideoId(input);
  const key = `track:${videoId}`;
  const cached = cacheGet(key);
  if (cached) return cached;

  const [player, next] = await Promise.all([
    innerTube('player', { videoId, playbackContext: { contentPlaybackContext: { signatureTimestamp: 0 } } }).catch(() => null),
    innerTube('next', { videoId }).catch(() => null)
  ]);

  const details = player?.videoDetails || {};
  const microformat = player?.microformat?.playerMicroformatRenderer || {};
  const durationSeconds = Number.parseInt(details.lengthSeconds || microformat.lengthSeconds || '0', 10) || null;
  const thumbs = (details.thumbnail?.thumbnails || []).map((t) => ({ url: str(t.url, 1024), width: t.width, height: t.height }));

  const shelves = next ? extractShelves(next) : [];
  const related = shelves
    .flatMap((shelf) => shelf.items)
    .filter((item) => item.videoId && item.videoId !== videoId)
    .slice(0, 40);

  const result = {
    videoId,
    title: str(details.title || microformat.title?.simpleText || '', 300) || null,
    artist: str(details.author || microformat.ownerChannelName || '', 200) || null,
    channelId: str(details.channelId || '', 64) || null,
    durationSeconds,
    duration:
      durationSeconds != null
        ? `${Math.floor(durationSeconds / 60)}:${String(durationSeconds % 60).padStart(2, '0')}`
        : null,
    thumbnail: bestThumb(thumbs) || `https://i.ytimg.com/vi/${videoId}/hqdefault.jpg`,
    thumbnails: thumbs,
    viewCount: Number.parseInt(details.viewCount || '0', 10) || null,
    publishDate: str(microformat.publishDate || microformat.uploadDate || '', 40) || null,
    isLive: !!details.isLiveContent,
    playability: {
      status: player?.playabilityStatus?.status || 'UNKNOWN',
      reason: str(player?.playabilityStatus?.reason || '', 300) || null
    },
    related,
    // Explicit: this API never returns stream URLs for YouTube content.
    streamAvailable: false
  };
  return cachePut(key, result);
}

/* ----------------------------------------------------------------- browse */

async function browseDetail(browseId, fallbackQuery) {
  let id = str(browseId, 200).trim();
  if (!id && fallbackQuery) {
    const found = await search(fallbackQuery, 'all');
    const candidate =
      found.topResult?.browseId ||
      found.albums[0]?.browseId ||
      found.artists[0]?.browseId ||
      found.playlists[0]?.browseId ||
      null;
    if (!candidate) throw new ApiError(404, 'Tidak ada album, artis, atau playlist yang cocok.');
    id = candidate;
  }
  if (!id) throw new ApiError(400, 'Parameter "id" wajib diisi.');
  if (!/^(MPREb_|VL|UC|MPLYt_|FEmusic|RD|OLAK)[A-Za-z0-9_-]{0,64}$/.test(id)) {
    throw new ApiError(400, 'Format browseId tidak dikenali.');
  }

  const key = `browse:${id}`;
  const cached = cacheGet(key);
  if (cached) return cached;

  const data = await innerTube('browse', { browseId: id });
  const shelves = extractShelves(data);
  const header = extractHeader(data);
  if (!header && shelves.length === 0) {
    throw new ApiError(404, 'Konten tidak ditemukan atau tidak tersedia di wilayah ini.');
  }

  const type =
    id.startsWith('MPREb_') ? 'album'
      : id.startsWith('VL') ? 'playlist'
        : id.startsWith('UC') ? 'artist'
          : 'collection';

  const tracks = shelves
    .flatMap((shelf) => shelf.items)
    .filter((item) => item.videoId);

  const result = { browseId: id, type, header, shelves, tracks };
  return cachePut(key, result);
}

async function browseFeed(feed) {
  const browseId = BROWSE_IDS[feed];
  if (!browseId) throw new ApiError(400, `Feed tidak dikenal: ${feed}`);
  const key = `feed:${feed}`;
  const cached = cacheGet(key);
  if (cached) return cached;
  const data = await innerTube('browse', { browseId });
  const result = { feed, header: extractHeader(data), shelves: extractShelves(data) };
  return cachePut(key, result, 10 * 60 * 1000);
}

/* ----------------------------------------------------------------- lyrics */

async function lyrics({ title, artist, album, duration }) {
  const name = str(title, 300).trim();
  if (!name) throw new ApiError(400, 'Parameter "title" wajib diisi.');
  const key = `lyrics:${name.toLowerCase()}:${str(artist, 200).toLowerCase()}`;
  const cached = cacheGet(key);
  if (cached) return cached;

  const params = new URLSearchParams();
  params.set('track_name', name);
  if (artist) params.set('artist_name', str(artist, 200));
  if (album) params.set('album_name', str(album, 300));
  const seconds = clampInt(duration, 0, 36000, NaN);
  if (Number.isFinite(seconds) && seconds > 0) params.set('duration', String(seconds));

  let record = null;
  try {
    const direct = await fetchWithTimeout(`${LRCLIB}/api/get?${params.toString()}`, { headers: { 'User-Agent': 'MusicPersona/1.0 (Android)' } }, 10000);
    if (direct.ok) record = await direct.json();
    if (!record) {
      const q = new URLSearchParams();
      q.set('track_name', name);
      if (artist) q.set('artist_name', str(artist, 200));
      const found = await fetchWithTimeout(`${LRCLIB}/api/search?${q.toString()}`, { headers: { 'User-Agent': 'MusicPersona/1.0 (Android)' } }, 10000);
      if (found.ok) {
        const list = await found.json();
        if (Array.isArray(list) && list.length > 0) record = list[0];
      }
    }
  } catch {
    throw new ApiError(503, 'Penyedia lirik sedang tidak dapat dihubungi.', 'Coba lagi nanti.');
  }

  if (!record || (!record.plainLyrics && !record.syncedLyrics)) {
    const empty = { available: false, title: name, artist: str(artist, 200) || null, plainLyrics: null, syncedLyrics: null, provider: 'LRCLIB', source: `${LRCLIB}/` };
    return cachePut(key, empty, 60 * 1000);
  }

  const result = {
    available: true,
    title: str(record.trackName || name, 300),
    artist: str(record.artistName || artist || '', 200) || null,
    album: str(record.albumName || album || '', 300) || null,
    durationSeconds: Number.isFinite(record.duration) ? record.duration : null,
    plainLyrics: record.plainLyrics || null,
    syncedLyrics: record.syncedLyrics || null,
    instrumental: !!record.instrumental,
    provider: 'LRCLIB',
    license: 'Community lyrics database — attribution: lrclib.net',
    source: `${LRCLIB}/`
  };
  return cachePut(key, result, 30 * 60 * 1000);
}

/* -------------------------------------------------- archive.org (legal CC) */

async function archiveSearch(query, limit) {
  const q = str(query, 200).trim();
  if (!q) throw new ApiError(400, 'Parameter "q" wajib diisi.');
  const rows = clampInt(limit, 1, 24, 16);
  const key = `archive:${q.toLowerCase()}:${rows}`;
  const cached = cacheGet(key);
  if (cached) return cached;

  const params = new URLSearchParams();
  params.set(
    'q',
    `(${q}) AND mediatype:(audio) AND format:(MP3) AND -collection:(podcasts) AND -collection:(podcast) AND licenseurl:(*)`
  );
  params.append('fl[]', 'identifier');
  params.append('fl[]', 'title');
  params.append('fl[]', 'creator');
  params.append('fl[]', 'year');
  params.append('fl[]', 'licenseurl');
  params.set('rows', String(rows));
  params.set('page', '1');
  params.set('output', 'json');
  params.set('sort[]', 'downloads desc');

  const response = await fetchWithTimeout(`${ARCHIVE}/advancedsearch.php?${params.toString()}`, { headers: { 'User-Agent': UA } }, 14000);
  if (!response.ok) throw new ApiError(502, `archive.org membalas HTTP ${response.status}.`);
  const json = await response.json();
  const docs = json?.response?.docs || [];

  const items = docs
    .filter((doc) => doc && doc.identifier)
    .map((doc) => ({
      identifier: str(doc.identifier, 120),
      type: 'archiveItem',
      title: str(Array.isArray(doc.title) ? doc.title[0] : doc.title, 300) || 'Untitled',
      subtitle: str(Array.isArray(doc.creator) ? doc.creator[0] : doc.creator, 300) || 'Internet Archive',
      year: str(Array.isArray(doc.year) ? doc.year[0] : doc.year, 8) || null,
      license: str(doc.licenseurl, 300) || null,
      thumbnail: `${ARCHIVE}/services/img/${encodeURIComponent(str(doc.identifier, 120))}`,
      videoId: null,
      browseId: null,
      duration: null,
      durationSeconds: null,
      artists: [],
      album: null,
      thumbnails: []
    }));

  return cachePut(key, { query: q, source: 'Internet Archive (free / Creative Commons audio)', items }, 10 * 60 * 1000);
}

async function archiveItem(identifier) {
  const id = str(identifier, 120).trim();
  if (!/^[A-Za-z0-9._-]{1,120}$/.test(id)) throw new ApiError(400, 'Parameter "id" tidak valid.');
  const key = `archive-item:${id}`;
  const cached = cacheGet(key);
  if (cached) return cached;

  const response = await fetchWithTimeout(`${ARCHIVE}/metadata/${encodeURIComponent(id)}`, { headers: { 'User-Agent': UA } }, 14000);
  if (!response.ok) throw new ApiError(502, `archive.org membalas HTTP ${response.status}.`);
  const json = await response.json();
  const files = Array.isArray(json?.files) ? json.files : [];
  const meta = json?.metadata || {};

  const tracks = files
    .filter((file) => typeof file?.name === 'string' && /\.(mp3|m4a|ogg|opus|flac)$/i.test(file.name))
    .filter((file) => {
      const format = str(file.format, 40).toLowerCase();
      return format.includes('mp3') || format.includes('ogg') || format.includes('flac') || format.includes('m4a') || format === '';
    })
    .slice(0, 60)
    .map((file) => {
      const title = str(file.title, 300) || str(file.name, 300).replace(/\.[^.]+$/, '');
      const seconds = Number.parseFloat(file.length || '') || null;
      return {
        id: `${id}/${file.name}`,
        title,
        artist: str(Array.isArray(meta.creator) ? meta.creator[0] : meta.creator, 200) || 'Internet Archive',
        album: str(Array.isArray(meta.title) ? meta.title[0] : meta.title, 300) || null,
        durationSeconds: seconds ? Math.round(seconds) : null,
        duration: seconds ? `${Math.floor(seconds / 60)}:${String(Math.round(seconds % 60)).padStart(2, '0')}` : null,
        streamUrl: `${ARCHIVE}/download/${encodeURIComponent(id)}/${file.name.split('/').map(encodeURIComponent).join('/')}`,
        thumbnail: `${ARCHIVE}/services/img/${encodeURIComponent(id)}`
      };
    });

  if (tracks.length === 0) throw new ApiError(404, 'Item ini tidak memiliki berkas audio yang bisa diputar.');

  const result = {
    identifier: id,
    title: str(Array.isArray(meta.title) ? meta.title[0] : meta.title, 300) || id,
    creator: str(Array.isArray(meta.creator) ? meta.creator.join(', ') : meta.creator, 300) || 'Internet Archive',
    description: str(Array.isArray(meta.description) ? meta.description[0] : meta.description, 4000) || '',
    license: str(meta.licenseurl, 300) || null,
    thumbnail: `${ARCHIVE}/services/img/${encodeURIComponent(id)}`,
    source: 'Internet Archive',
    tracks
  };
  return cachePut(key, result, 30 * 60 * 1000);
}


/* ------------------------------------------- Audius (official public streaming API) */

/**
 * Audius (audius.co) publishes a public, key-free discovery API and explicitly allows
 * third-party apps to stream its catalogue. Unlike YouTube, the stream endpoint it returns is a
 * sanctioned public URL, so this is the one place where the app can play licensed-in-platform
 * music inside the app without breaking any access control.
 */
async function audiusFetch(path, params = {}, ms = 12000) {
  const query = new URLSearchParams({ app_name: AUDIUS_APP, ...params });
  const response = await fetchWithTimeout(`${AUDIUS_API}${path}?${query.toString()}`, {
    headers: { Accept: 'application/json', 'User-Agent': UA }
  }, ms);
  if (!response.ok) {
    throw new ApiError(502, `Audius membalas HTTP ${response.status}.`, 'Layanan Audius sedang bermasalah.');
  }
  const json = await response.json();
  return json?.data;
}

function mapAudiusTrack(track) {
  if (!track || !track.id) return null;
  const artwork =
    track.artwork?.['480x480'] || track.artwork?.['150x150'] || track.artwork?.['1000x1000'] || null;
  return {
    id: track.id,
    title: str(track.title, 300) || 'Untitled',
    artist: str(track.user?.name || track.user?.handle, 200) || 'Audius',
    handle: track.user?.handle ? str(track.user.handle, 80) : null,
    album: str(track.album_backlink ? track.title : '', 300) || null,
    genre: str(track.genre, 60) || null,
    mood: str(track.mood, 60) || null,
    durationSeconds: Number.isFinite(track.duration) ? track.duration : null,
    duration: Number.isFinite(track.duration)
      ? `${Math.floor(track.duration / 60)}:${String(track.duration % 60).padStart(2, '0')}`
      : null,
    playCount: Number.isFinite(track.play_count) ? track.play_count : null,
    favoriteCount: Number.isFinite(track.favorite_count) ? track.favorite_count : null,
    artwork,
    streamUrl: `${AUDIUS_API}/tracks/${encodeURIComponent(track.id)}/stream?app_name=${AUDIUS_APP}`,
    permalink: track.permalink ? `https://audius.co${track.permalink}` : null,
    isStreamable: track.is_streamable !== false
  };
}

async function audiusSearch(query, limit) {
  const q = str(query, 200).trim();
  if (!q) throw new ApiError(400, 'Parameter "q" wajib diisi.');
  const rows = clampInt(limit, 1, 30, 20);
  const key = `audius:search:${q.toLowerCase()}:${rows}`;
  const cached = cacheGet(key);
  if (cached) return cached;

  const data = await audiusFetch('/tracks/search', { query: q, limit: String(rows) });
  const tracks = (Array.isArray(data) ? data : []).map(mapAudiusTrack).filter(Boolean);
  return cachePut(
    key,
    { query: q, source: 'Audius (official public API)', count: tracks.length, tracks },
    TTL_CACHE
  );
}

async function audiusTrending(limit) {
  const rows = clampInt(limit, 1, 30, 20);
  const key = `audius:trending:${rows}`;
  const cached = cacheGet(key);
  if (cached) return cached;
  const data = await audiusFetch('/tracks/trending', { limit: String(rows) });
  const tracks = (Array.isArray(data) ? data : []).map(mapAudiusTrack).filter(Boolean);
  return cachePut(key, { source: 'Audius (official public API)', count: tracks.length, tracks }, 10 * 60 * 1000);
}

async function audiusTrack(id) {
  const trackId = str(id, 80).trim();
  if (!/^[A-Za-z0-9]{6,40}$/.test(trackId)) throw new ApiError(400, 'Parameter "id" tidak valid.');
  const key = `audius:track:${trackId}`;
  const cached = cacheGet(key);
  if (cached) return cached;
  const data = await audiusFetch(`/tracks/${encodeURIComponent(trackId)}`);
  const track = mapAudiusTrack(data);
  if (!track) throw new ApiError(404, 'Trek Audius tidak ditemukan.');
  return cachePut(key, track, 10 * 60 * 1000);
}

/* ------------------------------------------------------------ HTTP entry */

function send(res, status, payload, cacheControl) {
  res.setHeader('Content-Type', 'application/json; charset=utf-8');
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Accept');
  res.setHeader('Access-Control-Max-Age', '86400');
  res.setHeader('X-Content-Type-Options', 'nosniff');
  res.setHeader('Referrer-Policy', 'no-referrer');
  res.setHeader('Cache-Control', cacheControl || (status === 200 ? 'public, s-maxage=300, stale-while-revalidate=600' : 'no-store'));
  return res.status(status).json(payload);
}

const ACTIONS = [
  'health', 'search', 'track', 'detail', 'album', 'artist', 'playlist',
  'home', 'charts', 'explore', 'new_releases', 'moods',
  'lyrics', 'archive', 'archive_item', 'audius', 'audius_track'
];

module.exports = async (req, res) => {
  if (req.method === 'OPTIONS') {
    res.setHeader('Access-Control-Allow-Origin', '*');
    res.setHeader('Access-Control-Allow-Methods', 'GET, OPTIONS');
    res.setHeader('Access-Control-Allow-Headers', 'Content-Type, Accept');
    res.setHeader('Access-Control-Max-Age', '86400');
    return res.status(204).end();
  }
  if (req.method !== 'GET' && req.method !== 'HEAD') {
    return send(res, 405, { status: 405, error: 'Hanya metode GET yang didukung.' });
  }

  const query = req.query || {};
  const action = str(query.action || 'health', 40).toLowerCase().trim();

  try {
    let data;
    let source = 'YouTube Music';

    switch (action) {
      case 'health':
        return send(res, 200, {
          status: 200,
          service: 'Music Persona API',
          version: '1.1.0',
          timestamp: new Date().toISOString(),
          actions: ACTIONS,
          notes: {
            metadata: 'YouTube Music catalogue metadata (search, detail, charts).',
            playback: 'No YouTube audio streams are resolved or proxied. Open items in the official YouTube Music app.',
            legalAudio:
              'Audius (official public API) and Internet Archive free/Creative-Commons audio can be streamed directly.',
            lyrics: 'Lyrics via lrclib.net (community database).'
          }
        }, 'no-store');

      case 'search': {
        const filter = str(query.filter || 'all', 20).toLowerCase();
        if (!(filter in SEARCH_FILTERS)) {
          throw new ApiError(400, `Filter tidak dikenal: ${filter}`, `Gunakan salah satu: ${Object.keys(SEARCH_FILTERS).join(', ')}`);
        }
        data = await search(str(query.q || '', 200), filter);
        break;
      }

      case 'track': {
        data = await trackInfo(str(query.id || query.q || '', 300));
        break;
      }

      case 'detail':
      case 'album':
      case 'artist':
      case 'playlist': {
        let id = str(query.id || query.browseId || '', 200);
        if (action === 'album' && id && !id.startsWith('MPREb_')) id = `MPREb_${id}`;
        if (action === 'playlist' && id && !id.startsWith('VL') && /^[A-Za-z0-9_-]{10,}$/.test(id)) id = `VL${id}`;
        data = await browseDetail(id, str(query.q || '', 120));
        break;
      }

      case 'home':
      case 'charts':
      case 'explore':
      case 'new_releases':
      case 'moods': {
        const feed = action === 'new_releases' ? 'newReleases' : action === 'moods' ? 'moods' : action;
        data = await browseFeed(feed);
        break;
      }

      case 'lyrics': {
        data = await lyrics({
          title: str(query.title || query.q || '', 300),
          artist: str(query.artist || '', 200),
          album: str(query.album || '', 300),
          duration: query.duration
        });
        source = 'LRCLIB';
        break;
      }

      case 'audius': {
        const mode = str(query.mode || (query.q ? 'search' : 'trending'), 20).toLowerCase();
        data = mode === 'trending'
          ? await audiusTrending(query.limit)
          : await audiusSearch(str(query.q || '', 200), query.limit);
        source = 'Audius';
        break;
      }

      case 'audius_track': {
        data = await audiusTrack(str(query.id || '', 80));
        source = 'Audius';
        break;
      }

      case 'archive': {
        data = await archiveSearch(str(query.q || '', 200), query.limit);
        source = 'Internet Archive';
        break;
      }

      case 'archive_item': {
        data = await archiveItem(str(query.id || '', 120));
        source = 'Internet Archive';
        break;
      }

      default:
        return send(res, 400, {
          status: 400,
          error: `Action tidak dikenal: ${action}`,
          available: ACTIONS
        });
    }

    return send(res, 200, { status: 200, source, data });
  } catch (error) {
    const status = error instanceof ApiError ? error.status : error?.statusCode || 502;
    const message = error?.message || 'Terjadi kesalahan pada backend.';
    return send(res, status, {
      status,
      error: str(message, 400),
      hint: error?.hint || null,
      available: status === 400 ? ACTIONS : undefined
    });
  }
};

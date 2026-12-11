'use strict';

const ORIGIN = 'https://music.youtube.com';
const YOUTUBE = 'https://www.youtube.com';
const HEADERS = {
  'User-Agent': 'Mozilla/5.0 (Windows NT 10.0; Win64; x64) AppleWebKit/537.36 Chrome/131.0.0.0 Safari/537.36',
  'Accept-Language': 'id,en-US;q=0.9,en;q=0.8'
};
const FILTERS = {
  songs: 'EgWKAQIIAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  videos: 'EgWKAQIQAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  albums: 'EgWKAQIYAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  artists: 'EgWKAQIgAWoSEAUQAxAJEAoQERAQEAQQDhAV',
  playlists: 'EgeKAQQoADgBahIQBRADEAkQChAREBAQBBAOEBU%3D'
};

let session;
let sessionAt = 0;

async function getSession() {
  if (session && Date.now() - sessionAt < 20 * 60 * 1000) return session;
  const response = await fetch(ORIGIN, { headers: HEADERS, signal: AbortSignal.timeout(20000) });
  if (!response.ok) throw new Error('YouTube Music page returned HTTP ' + response.status);
  const html = await response.text();
  const apiKey = html.match(/"INNERTUBE_API_KEY":\s*"([^"]+)"/)?.[1];
  const clientVersion = html.match(/"INNERTUBE_CLIENT_VERSION":\s*"([^"]+)"/)?.[1] || '1.20250101.01.00';
  if (!apiKey) throw new Error('YouTube Music API key was not found');
  session = { apiKey, context: { client: { clientName: 'WEB_REMIX', clientVersion, hl: 'id', gl: 'ID' } } };
  sessionAt = Date.now();
  return session;
}

async function musicApi(endpoint, payload) {
  const cfg = await getSession();
  const response = await fetch(ORIGIN + '/youtubei/v1/' + endpoint + '?key=' + cfg.apiKey, {
    method: 'POST',
    headers: { ...HEADERS, 'Content-Type': 'application/json', Origin: ORIGIN, Referer: ORIGIN + '/' },
    body: JSON.stringify({ context: cfg.context, ...payload }),
    signal: AbortSignal.timeout(25000)
  });
  if (!response.ok) throw new Error('YouTube Music API returned HTTP ' + response.status);
  return response.json();
}

function runs(item, col) {
  return item?.flexColumns?.[col]?.musicResponsiveListItemFlexColumnRenderer?.text?.runs || [];
}
function mapEntry(item) {
  const r = item?.musicResponsiveListItemRenderer;
  if (!r) return null;
  const c0 = runs(r, 0), c1 = runs(r, 1), c2 = runs(r, 2);
  const videoId = r.playlistItemData?.videoId ||
    r.overlay?.musicItemThumbnailOverlayRenderer?.content?.musicPlayButtonRenderer?.playNavigationEndpoint?.watchEndpoint?.videoId ||
    c0[0]?.navigationEndpoint?.watchEndpoint?.videoId || null;
  const browseId = c0[0]?.navigationEndpoint?.browseEndpoint?.browseId ||
    r.navigationEndpoint?.browseEndpoint?.browseId || null;
  const thumbs = r.thumbnail?.musicThumbnailRenderer?.thumbnail?.thumbnails || [];
  const artistRuns = [...c1, ...c2].filter(x => x.navigationEndpoint?.browseEndpoint?.browseId?.startsWith('UC'));
  const albumRun = [...c1, ...c2].find(x => x.navigationEndpoint?.browseEndpoint?.browseId?.startsWith('MPREb_'));
  const duration = [...c1, ...c2].find(x => /^\d+:\d+$/.test(x.text || ''))?.text ||
    r.fixedColumns?.[0]?.musicResponsiveListItemFixedColumnRenderer?.text?.runs?.[0]?.text || null;
  let type = videoId ? 'song' : browseId?.startsWith('UC') ? 'artist' : browseId?.startsWith('MPREb_') ? 'album' : browseId?.startsWith('VL') ? 'playlist' : 'unknown';
  const label = (c1[0]?.text || '').toLowerCase();
  if (label.includes('video')) type = 'video';
  if (label.includes('album') || label.includes('ep')) type = 'album';
  if (label.includes('artist')) type = 'artist';
  if (label.includes('playlist')) type = 'playlist';
  return {
    type, title: c0[0]?.text || '', videoId, browseId,
    artists: artistRuns.map(x => ({ name: x.text, id: x.navigationEndpoint.browseEndpoint.browseId })),
    album: albumRun ? { name: albumRun.text, id: albumRun.navigationEndpoint.browseEndpoint.browseId } : null,
    duration, thumbnail: thumbs.at(-1)?.url || null, thumbnails: thumbs
  };
}

async function search(query, filter = 'all') {
  if (!query || !query.trim()) throw new Error('Parameter q wajib diisi');
  const payload = { query: query.trim() };
  if (FILTERS[filter]) payload.params = FILTERS[filter];
  const data = await musicApi('search', payload);
  const sections = data.contents?.tabbedSearchResultsRenderer?.tabs?.[0]?.tabRenderer?.content?.sectionListRenderer?.contents || [];
  if (filter !== 'all') return sections.flatMap(s => s.musicShelfRenderer?.contents || []).map(mapEntry).filter(Boolean);
  const result = { query: query.trim(), songs: [], videos: [], albums: [], artists: [], playlists: [] };
  for (const section of sections) {
    const shelf = section.musicShelfRenderer;
    const entries = (shelf?.contents || section.itemSectionRenderer?.contents || []).map(mapEntry).filter(Boolean);
    const label = (shelf?.title?.runs?.[0]?.text || '').toLowerCase();
    for (const entry of entries) {
      let type = entry.type;
      if (label.includes('song')) type = 'song';
      else if (label.includes('video')) type = 'video';
      else if (label.includes('album')) type = 'album';
      else if (label.includes('artist')) type = 'artist';
      else if (label.includes('playlist')) type = 'playlist';
      if (result[type + 's']) result[type + 's'].push({ ...entry, type });
    }
  }
  return result;
}

function videoId(input) {
  const s = String(input || '').trim();
  const m = s.match(/(?:youtu\.be\/|(?:music\.)?youtube\.com\/(?:watch\?v=|embed\/|shorts\/))([A-Za-z0-9_-]{11})/);
  if (m) return m[1];
  return /^[A-Za-z0-9_-]{11}$/.test(s) ? s : null;
}
async function track(input) {
  let id = videoId(input);
  if (!id) {
    const found = await search(input, 'songs');
    id = found[0]?.videoId;
  }
  if (!id) throw new Error('Lagu tidak ditemukan');
  const [player, next] = await Promise.all([
    musicApi('player', { videoId: id }).catch(() => ({})),
    musicApi('next', { videoId: id }).catch(() => ({}))
  ]);
  const d = player.videoDetails || {};
  const seconds = Number.parseInt(d.lengthSeconds || '0', 10);
  const thumbs = d.thumbnail?.thumbnails || [];
  return {
    videoId: id, title: d.title || null, author: d.author || null,
    durationSeconds: seconds,
    duration: seconds ? Math.floor(seconds / 60) + ':' + String(seconds % 60).padStart(2, '0') : null,
    thumbnail: thumbs.at(-1)?.url || 'https://i.ytimg.com/vi/' + id + '/hqdefault.jpg',
    thumbnails: thumbs,
    playabilityStatus: player.playabilityStatus?.status || null,
    relatedAvailable: !!next.contents
  };
}

module.exports = async (req, res) => {
  res.setHeader('Access-Control-Allow-Origin', '*');
  res.setHeader('Access-Control-Allow-Methods', 'GET, OPTIONS');
  res.setHeader('Access-Control-Allow-Headers', 'Content-Type');
  if (req.method === 'OPTIONS') return res.status(204).end();
  if (req.method !== 'GET') return res.status(405).json({ status: 405, error: 'Method not allowed' });
  try {
    const action = String(req.query.action || 'search').toLowerCase();
    let data;
    if (action === 'search') data = await search(String(req.query.q || ''), String(req.query.filter || 'all').toLowerCase());
    else if (action === 'track') data = await track(String(req.query.id || req.query.q || ''));
    else return res.status(400).json({ status: 400, error: 'Action belum tersedia: ' + action, available: ['search', 'track'] });
    return res.status(200).json({ status: 200, source: 'YouTube Music', data });
  } catch (error) {
    return res.status(error.statusCode || 502).json({ status: error.statusCode || 502, error: error.message || 'Backend error' });
  }
};
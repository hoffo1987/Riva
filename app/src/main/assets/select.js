// Run after a share to Riva or a tap on the manual finder.
// Reads rendered media and same-post Open Graph metadata. No network or storage.
(function () {
  'use strict';
  const auto = typeof rivaAuto !== 'undefined' && rivaAuto === true;
  const empty = {items: [], blob: false, login: false};
  if (auto) Object.assign(empty, {location: location.href, uncertain: true});
  const hosts = ['cdninstagram.com', 'fbcdn.net', 'instagram.com'];
  const tikTok = /^(?:(?:www|m|lite|vt|vm)\.)?tiktok\.com$/.test(location.hostname);
  if (!auto || tikTok) hosts.push('tiktok.com', 'tiktokcdn.com', 'tiktokcdn-us.com', 'tiktokcdn-eu.com',
    'tiktokv.com', 'tiktokv.us');
  const belongs = (host, suffix) => host === suffix || host.endsWith('.' + suffix);
  const localSite = host => belongs(host, 'instagram.com') || belongs(host, 'tiktok.com');
  if (location.protocol !== 'https:' || !localSite(location.hostname)) return empty;
  if (auto && !tikTok && !/^(?:www\.|m\.)?instagram\.com$/.test(location.hostname)) return empty;

  function safe(raw) {
    if (!raw || raw.length > 16384) return '';
    try {
      const url = new URL(raw, document.baseURI);
      if (url.protocol !== 'https:' || url.username || url.password || url.port) return '';
      if (auto && (url.hostname === 'static.cdninstagram.com' ||
          /\/(?:t51\.2885-19|t51\.82787-19|t51\.75761-19|rsrc\.php)\//.test(url.pathname))) return '';
      return hosts.some(h => belongs(url.hostname, h)) ? url.href : '';
    } catch (e) { return ''; }
  }

  // Comparing post IDs prevents reusing stale metadata after in-page navigation.
  function post(raw) {
    if (!raw) return '';
    try {
      const u = new URL(raw, document.baseURI);
      if (!localSite(u.hostname)) return '';
      const ig = u.pathname.match(/^\/(?:[.\w]+\/)?(?:p|reels?|tv)\/([\w-]+)(?:\/|$)/);
      if (ig && belongs(u.hostname, 'instagram.com')) return 'ig:' + ig[1];
      const tt = u.pathname.match(/^\/(?:@[^/]+\/(?:photo|video)|share\/(?:photo|video)|player\/v1|embed\/v2|v)\/([1-9]\d{10,21})(?:\.html)?\/?$/);
      if (tt && belongs(u.hostname, 'tiktok.com')) return 'tt:' + tt[1];
    } catch (e) {}
    return '';
  }
  const currentPost = post(location.href);
  const meta = name => {
    const node = document.querySelector('meta[property="og:' + name + '"]');
    return node ? node.content : '';
  };
  const samePost = !!currentPost && currentPost === post(meta('url'));
  const story = /^\/(?:@[^/]+\/)?(?:stories|story)\//.test(location.pathname);
  const videoPost = !!currentPost &&
    /^\/(?:[.\w]+\/)?(?:reels?|tv)\/|^\/@[^/]+\/video\//.test(location.pathname);
  const width = innerWidth, height = innerHeight;
  const carouselSlide = 'li,[role="listitem"],.swiper-slide,.slick-slide,[aria-roledescription="slide"]';
  const article = 'article,[role="article"]';
  const storyKey = raw => {
    try {
      if (!raw) return '';
      const u = new URL(raw, document.baseURI);
      const id = u.pathname.match(/^\/stories\/[.\w]+\/(\d+)\/?$/);
      return id && belongs(u.hostname, 'instagram.com') ? 'story:' + id[1] : '';
    } catch (e) { return ''; }
  };
  const identity = raw => post(raw) || storyKey(raw);
  const key = identity(location.href);
  const sameStory = story && key && key === storyKey(meta('url'));
  const dimension = raw => {
    const n = Number(raw);
    return Number.isInteger(n) && n > 0 && n <= 65535 ? n : 0;
  };

  function measure(node) {
    const r = node.getBoundingClientRect();
    let x = Math.max(0, r.left), y = Math.max(0, r.top);
    let right = Math.min(width, r.right), bottom = Math.min(height, r.bottom);
    for (let p = node; p && p !== document.documentElement; p = p.parentElement) {
      const css = getComputedStyle(p);
      if (css.display === 'none' || css.visibility === 'hidden' || Number(css.opacity) < 0.06) return null;
      if (p === node || (css.overflowX === 'visible' && css.overflowY === 'visible')) continue;
      const b = p.getBoundingClientRect();
      if (css.overflowX !== 'visible') { x = Math.max(x, b.left); right = Math.min(right, b.right); }
      if (css.overflowY !== 'visible') { y = Math.max(y, b.top); bottom = Math.min(bottom, b.bottom); }
    }
    const w = right - x, h = bottom - y;
    if (w <= 0 || h <= 0) return null;
    return {x, y, w, h, area: w * h, midX: x + w / 2, midY: y + h / 2};
  }

  if (/^\/(?:accounts\/login|login|challenge|checkpoint)(?:\/|$)/i.test(location.pathname))
    return {...empty, login: true};
  const dialog = Array.from(document.querySelectorAll('dialog[open],[role="dialog"]'))
    .reverse().find(el => measure(el));
  if (dialog && dialog.querySelector('a[href*="/accounts/login"],a[href^="/login"],form[action*="/login"]'))
    return {...empty, login: true};

  // The host separately compares this URL with the original share before saving.
  // A transient login, feed or old SPA document must not be interpreted as the target.
  if (auto) {
    if (!key || width <= 0 || height <= 0 || /^\/share(?:\/|$)/i.test(location.pathname)) return empty;
    const canonical = document.querySelector('link[rel="canonical"]');
    for (const raw of [meta('url'), canonical && canonical.href]) {
      const other = identity(raw);
      if (other && other !== key) return empty;
    }
  }
  // Hydrated TikTok pages can keep the actual MP4 and photo pages in the post
  // document while only a blob or a cover is visible. Pass just this post's
  // media fields to the native quality selector. Never scan recommendations.
  if (tikTok && auto) {
    if (!currentPost.startsWith('tt:')) return empty;
    const id = currentPost.slice(3);
    for (const tag of ['__UNIVERSAL_DATA_FOR_REHYDRATION__', 'SIGI_STATE']) {
      const node = document.querySelector('script[id="' + tag + '"]');
      if (!node || !node.textContent || node.textContent.length > 4194304) continue;
      try {
        const doc = JSON.parse(node.textContent);
        let item;
        if (tag === 'SIGI_STATE') item = doc.ItemModule && doc.ItemModule[id];
        else {
          const s = doc.__DEFAULT_SCOPE__ || {};
          const detail = s['webapp.video-detail'] || s['webapp.reflow.video.detail'] ||
            s['webapp.photo-detail'] || s['webapp.reflow.photo.detail'];
          if (!detail) continue;
          if (Number(detail.statusCode || 0) !== 0) return empty;
          item = detail.itemInfo && detail.itemInfo.itemStruct;
        }
        if (!item) continue;
        if (item.id !== id || item.privateItem || item.isAd) return empty;
        const ttItem = {id, video:item.video, imagePost:item.imagePost};
        return {...empty, ttItem};
      } catch (e) {}
    }
    // A single visible image cannot prove a complete photo carousel.
    if (!samePost || !/^\/@[^/]+\/video\//.test(location.pathname)) return empty;
  }
  const scoped = dialog || document;
  const references = new Map();
  function reference(el) {
    const section = el.closest(article);
    if (!section) return 0;
    if (!references.has(section)) {
      const keys = Array.from(section.querySelectorAll('a[href]'))
        .filter(l => l.closest(article) === section && !l.closest('aside,footer,nav'))
        .map(l => identity(l.href)).filter(Boolean);
      references.set(section, keys.includes(key) ? 1 : keys.length ? -1 : 0);
    }
    return references.get(section);
  }

  // A named but still empty article may be followed by a large suggestion or ad.
  const pinnedArticle = auto && Array.from(scoped.querySelectorAll(article))
    .some(section => reference(section) > 0);
  function relevant(el) {
    const r = el.getBoundingClientRect();
    if (r.width < 112 || r.height < 80 || r.width * r.height < 15500) return false;
    if (el.closest('nav,aside,footer,[role="navigation"],[role="menu"]')) return false;
    const label = (el.getAttribute('alt') || '') + ' ' + (el.getAttribute('aria-label') || '');
    if (/(?:profile (?:photo|picture)|foto (?:del )?profilo|immagine del profilo|avatar)/i.test(label)) return false;
    const link = el.closest('a[href]');
    const other = link && post(link.href);
    if (other && currentPost && other !== currentPost) return false;
    if (auto) {
      if (el.closest('header,[role="banner"],[role="menuitem"]') ||
          link && identity(link.href) !== key || reference(el) < (pinnedArticle ? 1 : 0)) return false;
      if (el.tagName === 'IMG' && el.naturalWidth && el.naturalWidth < 135) return false;
    }
    return true;
  }

  const media = Array.from(scoped.querySelectorAll('img,video'));
  const ranked = [];
  for (const el of media) {
    if (!relevant(el)) continue;
    const m = measure(el);
    if (!m || m.w < 96 || m.h < 68 || m.area < 12000) continue;
    if (auto && (el.closest('[aria-hidden="true"]') || m.w < width * .36 ||
        story && (m.h < height * .32 || m.w < width * .48))) continue;
    const dx = (m.midX - width / 2) / width, dy = (m.midY - height / 2) / height;
    const score = m.area / (1 + 4 * (dx * dx + dy * dy)) *
      (auto && reference(el) > 0 ? 10 : 1);
    ranked.push({el, m, score});
  }
  ranked.sort((a, b) => b.score - a.score);
  if (!ranked.length) {
    empty.login = !!Array.from(document.querySelectorAll('a[href*="/accounts/login"],a[href^="/login"]'))
      .find(el => measure(el));
    if (auto && !empty.login && !dialog && !media.length && (videoPost || sameStory || samePost)) {
      const url = metadataVideo();
      const cover = safe(meta('image:secure_url')) || safe(meta('image'));
      if (url && (videoPost || sameStory || /^video(?:[.:]|$)/i.test(meta('type'))))
        return {...empty, uncertain:false, items:[{url, kind:'video',
          width:dimension(meta('video:width')), height:dimension(meta('video:height')),
          visible:true, poster:cover}]};
      const w = dimension(meta('image:width')), h = dimension(meta('image:height'));
      // Generic preview images may be album covers, avatars or site logos. Only
      // accept explicit still-image metadata tied to the exact shared object.
      if (cover && !videoPost && /^(?:instapp:photo|image|photo)$/i.test(meta('type')) &&
          !document.querySelector('meta[property^="og:video"]') &&
          !new URL(location.href).searchParams.has('img_index') &&
          document.querySelectorAll('meta[property="og:image"]').length === 1 &&
          Math.max(w,h) >= 480 && Math.min(w,h) >= 180)
        return {...empty, uncertain:false, items:[{url:cover,kind:'image',width:w,
          height:h,visible:true,poster:''}]};
    }
    return empty;
  }
  // Prefer a video to its overlapping cover, including when it is a blob stream.
  let active = ranked[0];
  if (active.el.tagName === 'IMG') {
    const a = active.m;
    const player = ranked.find(({el, m}) => el.tagName === 'VIDEO' && m.area >= a.area * 0.48 &&
      Math.abs(a.midX - m.midX) < a.w * 0.2 && Math.abs(a.midY - m.midY) < a.h * 0.2);
    if (player) active = player;
  }
  if (auto) {
    // If two plausible items overlap during a transition, wait for the next scan.
    // An overlapping still and player is handled above as a single video.
    for (const other of ranked) {
      if (other === active || other.score < active.score * .48) continue;
      if (active.el.tagName === 'VIDEO' && other.el.tagName === 'IMG' &&
          Math.abs(active.m.midX - other.m.midX) < active.m.w * .2 &&
          Math.abs(active.m.midY - other.m.midY) < active.m.h * .2) continue;
      return empty;
    }
  }

  function image(el, primary) {
    const r = el.getBoundingClientRect();
    const w = el.naturalWidth || el.width || r.width, h = el.naturalHeight || el.height || r.height;
    let url = safe(el.getAttribute('src')), best = 0;
    const variants = [];
    const choices = [el];
    if (el.parentElement && el.parentElement.tagName === 'PICTURE')
      choices.push(...el.parentElement.querySelectorAll('source[srcset]'));
    if (el.srcset || choices.length > 1) url = safe(el.currentSrc) || url;
    for (const set of choices) {
      if (set.media && !matchMedia(set.media).matches) continue;
      // Preserve commas in signed URL paths and query strings.
      const re = /(?:^|,\s*)(\S+)\s+(\d+(?:\.\d+)?)([wx])\s*(?=,|$)/g;
      const text = (set.srcset || '').trim();
      let match;
      while ((match = re.exec(text))) {
        const candidate = safe(match[1]);
        const size = Number(match[2]) * (match[3] === 'x' ? w : 1);
        if (candidate && size > 0 && size <= 65535) {
          variants.push([size, candidate]);
          if (size > best) { url = candidate; best = size; }
        }
      }
    }
    // A carousel's og:image is often the FIRST slide, even while viewing a later one.
    if (url && primary && (samePost || auto && sameStory)) {
      const og = safe(meta('image:secure_url')) || safe(meta('image'));
      const ogWidth = Number(meta('image:width'));
      if (og && ogWidth > (best || w) && ogWidth <= 65535 &&
          new URL(og).pathname === new URL(url).pathname) {
        url = og; best = ogWidth;
      }
    }
    if (!url) return null;
    const urls = Array.from(new Set([url,...variants.sort((a,b)=>b[0]-a[0]).map(v=>v[1])])).slice(0,8);
    return {url, urls, kind:'image', width:Math.round(best || el.naturalWidth || 0),
      height:Math.round(best && w ? best * h / w : el.naturalHeight || 0), poster:''};
  }

  function directVideo(raw) {
    const url = safe(raw);
    return /\.(?:m3u8|mpd|m4s|ts|jpe?g|png|webp|avif|gif)(?:[?#]|$)/i.test(url) ? '' : url;
  }
  function metadataVideo() {
    if ((!samePost && !(auto && sameStory)) ||
        /mpegurl|dash\+xml/i.test(meta('video:type'))) return '';
    for (const key of ['video:secure_url', 'video:url', 'video']) {
      const candidate = directVideo(meta(key));
      if (candidate && (/\.(?:mp4|mov|webm)(?:[?#]|$)/i.test(candidate) ||
          /^video\/(?:mp4|quicktime|webm)$/i.test(meta('video:type')))) return candidate;
    }
    return '';
  }
  function video(el, primary) {
    let url = directVideo(el.hasAttribute('src') ? el.getAttribute('src') : el.currentSrc);
    let w=el.videoWidth || 0, h=el.videoHeight || 0;
    let score=url ? Math.min(w,h) : 0;
    const variants = url ? [[score,url]] : [];
    // Pick the highest explicitly labelled rendition of the same video.
    // Never infer quality by rewriting a CDN URL or removing query parameters.
    for (const source of el.querySelectorAll('source[src]')) {
      if (source.media && !matchMedia(source.media).matches) continue;
      if (/mpegurl|dash\+xml/i.test(source.type)) continue;
      const option=directVideo(source.getAttribute('src'));
      if (!option) continue;
      const dimension=key=>{
        const n=parseInt(source.getAttribute(key) || source.getAttribute('data-'+key),10);
        return n>0 && n<=16384 ? n : 0;
      };
      const nw=dimension('width'), nh=dimension('height');
      const label=source.getAttribute('label') || source.getAttribute('data-quality') || '';
      const match=label.match(/(?:^|\s)(\d{3,4})p\b/i);
      const rank=nw && nh ? Math.min(nw,nh) : (match ? Number(match[1]) : nh || dimension('size') || dimension('res'));
      variants.push([rank,option]);
      if (!url || rank>score) {
        if (option!==url) { w=nw; h=nh; }
        url=option;score=rank;
      }
    }
    // On mixed photo/video posts an OG clip may belong to a different slide.
    if (primary && (videoPost || auto && (sameStory || samePost && !carousel))) {
      const og = metadataVideo();
      const ow = dimension(meta('video:width')), oh = dimension(meta('video:height'));
      if (og && (!url || auto && Math.min(ow,oh) > score)) {
        url = og;
        if (auto) {w=ow; h=oh;}
      }
    }
    if (!url) return null;
    const urls = Array.from(new Set([url,...variants.sort((a,b)=>b[0]-a[0]).map(v=>v[1])])).slice(0,8);
    return {url, urls, kind:'video', width:w, height:h,
      poster:safe(el.getAttribute('poster'))};
  }

  const result = {items:[], blob:false, login:false};
  if (auto) Object.assign(result, {location:location.href, uncertain:false});
  const slide = active.el.closest(carouselSlide);
  const scope = active.el.closest(article) || scoped;
  const metaClip = auto && (samePost || sameStory) &&
    (meta('video') || meta('video:secure_url') || meta('video:url') || /video/i.test(meta('type')));
  const next = auto && !story && !videoPost && Array.from(scope.querySelectorAll(
    'button[aria-label],[role="button"][aria-label],button svg[aria-label]'))
    .some(el => /^(next|forward|previous|back|avanti|indietro|successiv[oa]|precedente)$/i.test(el.getAttribute('aria-label')));
  const carousel = !story && (slide || next || Number(new URL(location.href).searchParams.get('img_index')) > 1);
  // Some reels initially show just a poster. Do not offer the cover as a photo.
  if ((videoPost || metaClip && !carousel) && active.el.tagName === 'IMG') {
    const url = metadataVideo();
    if (url) result.items.push({url, kind:'video', width:0, height:0, visible:true,
      poster:safe(active.el.currentSrc)});
    else if (auto) result.uncertain = true;
    return result;
  }
  const seen = new Set();
  function add(el, primary) {
    const isVideo = el.tagName === 'VIDEO';
    const item = isVideo ? video(el, primary) : image(el, primary);
    if (!item) {
      if (isVideo && primary) result.blob = true;
      if (auto) result.uncertain = true;
      return;
    }
    if (seen.has(item.url)) {
      if (auto) result.uncertain = true;
      return;
    }
    seen.add(item.url);
    item.visible = primary;
    result.items.push(item);
  }
  add(active.el, true);
  if (story || result.blob) return result;

  // Only horizontal sibling slides in one explicit list or carousel are eligible.
  if (auto && carousel) result.uncertain = true;
  if (!slide || !slide.parentElement) return result;
  const r = slide.getBoundingClientRect();
  if (r.width < width * 0.48 || r.height < 80) return result;
  const children = Array.from(slide.parentElement.children).filter(el => el.tagName === slide.tagName);
  let expected = 1;
  if (auto) {
    const declared = el => {
      const label = el.getAttribute('aria-label') || '';
      const size = label.match(/\b\d+\s*(?:\/|di|of|su)\s*(\d+)\b/i);
      return Math.max(Number(el.getAttribute('aria-setsize')) || 0,
        Number(el.getAttribute('aria-posinset')) || 0, size ? Number(size[1]) : 0);
    };
    expected = Math.max(next ? 2 : 1, children.length,
      Number(new URL(location.href).searchParams.get('img_index')) || 0, declared(slide.parentElement));
    for (const child of children) expected = Math.max(expected, declared(child));
    // Missing positions and virtualized slides should go to the manual chooser.
    if (expected > 35) return result;
    result.uncertain = !result.items.length;
  }
  for (const other of slide.parentElement.children) {
    if (other === slide || other.tagName !== slide.tagName || result.items.length >= 35) continue;
    const b = other.getBoundingClientRect();
    if (Math.abs(b.top - r.top) > 16 || Math.abs(b.left - r.left) < r.width * 0.7 ||
        Math.abs(b.width - r.width) > r.width * 0.16 || Math.abs(b.height - r.height) > r.height * 0.25) continue;
    const candidate = Array.from(other.querySelectorAll('video,img')).filter(relevant);
    const el = candidate.find(e => e.tagName === 'VIDEO') || candidate[0];
    if (auto && other.closest(article) !== slide.closest(article)) continue;
    if (el) add(el, false);
  }
  if (auto && result.items.length !== expected) result.uncertain = true;
  return result;
})()

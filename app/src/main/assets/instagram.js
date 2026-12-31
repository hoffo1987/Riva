/*
 * Finds, inside an Instagram page that is already open, the record of exactly the story, reel or post
 * the person means. The address of a player ("blob:...") says nothing, but the page still holds the
 * record it came from. This file is one expression, a function that returns plain JSON:
 *
 *   web.evaluateJavascript("(" + file + ")(" + options + ")", raw -> new JSONObject(raw))
 *
 * READ  {}  Copies what the page holds. No request, no storage, no log, nothing changed or left behind.
 *   want    the item of the link the person opened: the number of a story, the code of a post. It is
 *           returned even when the viewer has moved on. "visible" then says what is in front.
 *   user    account named by that link to a story. Without it, the person in the address is meant.
 *   follow  true: what is on screen, even if the address (or a "want" that is gone) names another story.
 *   -> { ok: true, kind, id, source, item, visible?, slide?, report }
 *      kind is story, highlight, post or reel. A highlight names nobody, so a story that was asked for
 *      without a "user" counts as one of a highlight, unless the address is the page of a person's stories.
 *      item keeps Instagram's own field names, whatever the page called them. Its code is the one that was
 *      asked for, also when the page wrote a shorter one or none. id and visible are numbers written as
 *      text. Of a carousel, visible is the slide on screen and slide its place, counted from 0. A slide
 *      whose files are not here keeps its place without them.
 *   -> { ok: false, reason, kind?, visible?, report }
 *      address   not a story, reel or post of Instagram, and nothing was asked for
 *      loading   the page is not ready          moving    two stories at once
 *      which     nothing on screen says which story it is
 *      other     the screen shows another story than the address     owner   ... of another person
 *      absent    no record of it here           partial   the same, but not everything could be read
 *      files     a record without its files     conflict  copies that disagree
 *      left      the wanted story is gone and so is the viewer
 *      login, check   the page asks to sign in, or for a security check
 *      ad, size, error
 *
 * ASK   { do: "ask", id, user }  THE ONLY NETWORK CODE: one GET to www.instagram.com about one item, in
 *   the session of this page, never repeated. evaluateJavascript cannot wait, so it answers
 *   { reason: "pending", key } and the result is read with { do: "poll", key }: pending again, or the
 *   answer, once. { do: "stop", key } cancels. The key is the only thing kept, and only until then.
 *   -> as above, or a reason: login, later (rate limit), check, refused, absent, network, gone (no such key)
 *
 * "report" is for diagnosis and holds only counts, yes or no, and fixed words: no names, numbers of
 * items, addresses or tokens. Everything else is untrusted input for the caller to check again.
 * Written for Chromium 83, the WebView of an Android 10 that was never updated.
 */
(function (options) {
    'use strict';

    const MAX = {
        millis: 250, steps: 300000, hops: 1000, siblings: 3000, nodes: 400, layers: 40, ancestors: 25,
        records: 100000, scripts: 400, script: 5000000, scriptsTotal: 12000000,
        url: 4000, manifest: 300000, versions: 30, candidates: 40, children: 30, result: 900000,
        reply: 3000000, wait: 10000, keep: 30000
    };
    const HOME = 'https://www.instagram.com';
    const FILE = /^https:\/\/[a-z0-9.-]+\.(?:cdninstagram\.com|fbcdn\.net)\/[^\s"'<>\\]+$/i;
    const HOLDS = ['video_versions', 'image_versions2', 'carousel_media'];
    const FLAGS = ['is_unavailable', 'is_blocked', 'is_removed', 'is_ad', 'is_audio_only', 'is_available',
        'copyright_blocked', 'is_copyright_blocked', 'should_mute_audio', 'can_download', 'is_unpublished'];
    const started = Date.now(), doc = document, view = window;
    const report = bare({ v: 1, session: 'unknown', tried: bare() });
    let cut = false;

    /* ---------- objects that belong to the page ---------- */

    /** No prototype: whatever the page added to Object.prototype can neither be read nor called. */
    function bare(fields) { return Object.assign(Object.create(null), fields); }

    function isObject(v) { return v !== null && typeof v === 'object'; }

    /** An own data property. Accessors count as absent, so they never run. */
    function own(object, key) {
        if (!isObject(object)) return undefined;
        try {
            const d = Object.getOwnPropertyDescriptor(object, key);
            return d && Object.prototype.hasOwnProperty.call(d, 'value') ? d.value : undefined;
        } catch (e) { return undefined; }
    }

    function keysOf(object, limit) {
        const out = [];
        if (!isObject(object)) return out;
        try {
            for (const key in object) {
                if (out.length >= limit) break;
                if (Object.prototype.hasOwnProperty.call(object, key)) out.push(key);
            }
        } catch (e) { /* what was read so far is enough */ }
        return out;
    }

    function listOf(array, limit) {
        const out = [];
        if (!Array.isArray(array)) return out;
        const length = Math.min(Number(own(array, 'length')) || 0, limit);
        for (let i = 0; i < length; i++) out.push(own(array, i));
        return out;
    }

    /** One of the page's own read methods (a store's get, getState...), or undefined if it fails. */
    function call(object, name, argument) {
        try {
            for (let o = object, i = 0; isObject(o) && i < 6; o = Object.getPrototypeOf(o), i++) {
                const method = own(o, name);
                if (typeof method === 'function') return method.call(object, argument);
            }
        } catch (e) { /* a store that moved or broke is the same as no store */ }
        return undefined;
    }

    /** A share of the time that is left, so that one enormous place cannot starve the next. */
    function budget(share) {
        const now = Date.now(), end = now + Math.max(0, started + MAX.millis - now) * share;
        let steps = MAX.steps;
        return () => {
            if (steps > 0 && ((--steps & 63) !== 0 || Date.now() < end)) return true;
            steps = 0;
            cut = true;
            return false;
        };
    }

    /* ---------- small typed copies ---------- */

    /** Item numbers do not fit in a JavaScript number: one that already became a number may be wrong. */
    function digits(value) {
        if (typeof value === 'number') return Number.isSafeInteger(value) && value > 0 ? String(value) : '';
        return typeof value === 'string' && /^\d{1,25}$/.test(value) ? value : '';
    }
    function word(value, limit) {
        return typeof value === 'string' && value.length <= limit && /^[\w.:-]+$/.test(value) ? value : undefined;
    }
    function count(value, limit) {
        return typeof value === 'number' && isFinite(value) && value > 0 && value <= limit ? value : undefined;
    }
    function file(value) {
        return typeof value === 'string' && value.length <= MAX.url && FILE.test(value) ? value : undefined;
    }
    /** The same file is listed with many sizes and signatures: only its name stays the same. */
    function nameOf(value) {
        const url = file(value), name = url ? url.split(/[?#]/)[0].split('/').pop() : '';
        return name.length >= 12 ? name : '';
    }
    function put(target, key, value) { if (value !== undefined && value !== '') target[key] = value; }

    /** "<number>_<owner>" or "<number>". The double one is text even where pk is a rounded number. */
    function identity(record) {
        const id = own(record, 'id'), pk = digits(own(record, 'pk'));
        const parts = typeof id === 'string' && /^\d{1,25}(?:_\d{1,25})?$/.test(id) ? id.split('_') : [];
        // Some records use an unrelated global id: then pk alone names the item.
        if (parts.length === 2 && pk && parts[0] !== pk) return bare({ pk: '', owner: '' });
        return bare({ pk: parts.length === 2 ? parts[0] : pk || parts[0] || digits(id), owner: parts[1] || '' });
    }

    /** The code of a post is its number in base 64. Posts of private accounts add a secret after it. */
    function numberOf(code) {
        const alphabet = 'ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_';
        let number = 0n;
        for (const c of code.slice(0, 11)) {
            const i = alphabet.indexOf(c);
            if (i < 0) return '';
            number = number * 64n + BigInt(i);
        }
        return number > 0n ? String(number) : '';
    }

    function wish(value) {
        const id = digits(value), code = id ? '' : word(value, 64) || '';
        if (!id && !/^[\w-]{5,64}$/.test(code)) return null;
        return bare({ id: id || numberOf(code), code });
    }

    function matches(record, wanted) {
        const code = own(record, 'code');
        if (wanted.code && typeof code === 'string' && code) return code.slice(0, 11) === wanted.code.slice(0, 11);
        return !!wanted.id && identity(record).pk === wanted.id;
    }

    /* ---------- one record -> the reduced item ---------- */

    /** store is a Relay source for normalized records, or null for plain nested JSON. */
    function shape(store) {
        const value = v => {
            const ref = own(v, '__ref');
            return store && typeof ref === 'string' ? call(store, 'get', ref) : v;
        };
        return {
            /** Relay may keep the arguments in the name: field(arg:1). */
            field(record, name) {
                let v = own(record, name);
                if (v === undefined && store)
                    for (const key of keysOf(record, 400))
                        if (key.startsWith(name + '(') || key.startsWith(name + '{')) { v = own(record, key); break; }
                return value(v);
            },
            list(v, limit) {
                const plain = value(v), refs = own(plain, '__refs');
                if (store && Array.isArray(refs))
                    return listOf(refs, limit).map(id => typeof id === 'string' ? call(store, 'get', id) : undefined);
                return listOf(plain, limit);
            }
        };
    }

    function person(s, record) {
        const user = bare(), id = digits(s.field(record, 'id'));
        // Some records of a person give only a global id of 17 digits, which is not the number used anywhere else.
        put(user, 'pk', digits(s.field(record, 'pk')) || (id.length < 15 ? id : ''));
        put(user, 'username', word(s.field(record, 'username'), 40));
        const hidden = s.field(record, 'is_private');
        if (typeof hidden === 'boolean') user.is_private = hidden;
        return user;
    }

    function reduce(store, record, owner, child) {
        const s = shape(store), id = identity(record);
        if (!id.pk) return null;
        const item = bare({ pk: id.pk, id: id.owner ? id.pk + '_' + id.owner : id.pk });
        put(item, 'code', word(s.field(record, 'code'), 64));
        put(item, 'product_type', word(s.field(record, 'product_type'), 40));
        put(item, 'audience', word(s.field(record, 'audience'), 40));
        for (const key of ['taken_at', 'expiring_at']) put(item, key, count(s.field(record, key), 1e11));
        put(item, 'video_duration', count(s.field(record, 'video_duration'), 1e6));
        for (const key of ['original_width', 'original_height']) put(item, key, count(s.field(record, key), 65535));

        const files = (list, limit) => {
            const out = [];
            for (const entry of s.list(list, limit)) {
                const url = file(own(entry, 'url'));
                if (!url) continue;
                const one = bare({ url });
                put(one, 'type', count(own(entry, 'type'), 1e6));
                put(one, 'width', count(own(entry, 'width'), 65535));
                put(one, 'height', count(own(entry, 'height'), 65535));
                out.push(one);
            }
            return out;
        };
        const versions = files(s.field(record, 'video_versions'), MAX.versions);
        if (versions.length) item.video_versions = versions;
        const photos = files(s.field(s.field(record, 'image_versions2'), 'candidates'), MAX.candidates);
        if (photos.length) item.image_versions2 = bare({ candidates: photos });
        put(item, 'display_uri', file(s.field(record, 'display_uri')));

        const type = s.field(record, 'media_type'), slides = s.list(s.field(record, 'carousel_media'), MAX.children);
        if (type === 1 || type === 2 || type === 8) item.media_type = type;
        else if (slides.length || versions.length) item.media_type = slides.length ? 8 : 2;

        const manifest = s.field(record, 'video_dash_manifest');
        if (typeof manifest === 'string' && manifest.length <= MAX.manifest && /^\s*<(?:\?xml|MPD)/.test(manifest))
            item.video_dash_manifest = manifest;
        const sound = s.field(record, 'has_audio');
        if (typeof sound === 'boolean') item.has_audio = sound;
        for (const key of FLAGS) {
            const flag = s.field(record, key);
            if (typeof flag === 'boolean' || flag === 0 || flag === 1) item[key] = !!flag;
        }
        if (digits(s.field(record, 'ad_id'))) item.is_ad = true;
        const clips = s.field(record, 'clips_metadata'), music = s.field(clips, 'music_info');
        if (isObject(music)) item.clips_metadata = bare({ music_info: bare() });
        if (isObject(music) || s.list(s.field(record, 'story_music_stickers'), 3).length) item.has_music = true;
        // The places where Instagram says that the sound must stay off.
        if ([s.field(record, 'clips_music_attribution_info'), s.field(music, 'music_consumption_info'),
            s.field(clips, 'original_sound_info')].some(o => s.field(o, 'should_mute_audio') === true))
            item.clips_music_attribution_info = bare({ should_mute_audio: true });

        // An item often has no user, or one that is only a number. The reel around it carries the name.
        const user = person(s, s.field(record, 'user')), holder = person(s, s.field(record, 'owner'));
        put(user, 'pk', user.pk || holder.pk || id.owner);
        for (const other of [holder, owner]) if (other && other.pk && (user.pk || other.pk) === other.pk)
            for (const key in other) if (user[key] === undefined) user[key] = other[key];
        if (id.owner && user.pk !== id.owner) item.user = bare({ pk: id.owner });
        else if (user.pk || user.username) item.user = user;

        if (!child && slides.length) {
            const reduced = slides.map(c => isObject(c) ? reduce(store, c, undefined, true) : null);
            const expected = count(s.field(record, 'carousel_media_count'), 1000);
            // A carousel that lost a slide would be saved as if it were whole. One that only lacks files can be told.
            if (reduced.every(Boolean) && (!expected || expected === reduced.length)) {
                item.carousel_media = reduced;
                item.carousel_media_count = reduced.length;
            }
        }
        return item;
    }

    /** Whether the item carries what its own type needs. */
    function usable(item) {
        if (item.media_type === 8) return !!item.carousel_media && item.carousel_media.some(usable);
        if (item.media_type === 2) return !!item.video_versions;
        return item.media_type === 1 && !!item.image_versions2 && !item.video_versions;
    }

    /** 0 a record without files, 1 some of the slides, 2 everything. */
    function worth(item) {
        return !usable(item) ? 0 : item.media_type === 8 && !item.carousel_media.every(usable) ? 1 : 2;
    }

    /** The mobile viewer keeps a renamed copy (isVideo, videoResources...). This puts the names back. */
    function original(post, child) {
        const pk = digits(own(post, 'id'));
        if (!pk) return null;
        const owner = digits(own(post, 'ownerId')) || digits(own(own(post, 'owner'), 'id'));
        const size = own(post, 'dimensions'), video = own(post, 'isVideo') === true;
        const sizes = (list, limit) => listOf(list, limit).map(o => bare({
            type: own(o, 'type'), url: own(o, 'src'), width: own(o, 'configWidth'), height: own(o, 'configHeight')
        }));
        const record = bare({
            pk, id: owner ? pk + '_' + owner : pk, code: own(post, 'code'), media_type: video ? 2 : 1,
            product_type: own(post, 'productType'), taken_at: own(post, 'postedAt'),
            expiring_at: own(post, 'expiringAt'), video_duration: own(post, 'videoDuration'),
            original_width: own(size, 'width'), original_height: own(size, 'height'),
            video_dash_manifest: own(own(post, 'dashInfo'), 'video_dash_manifest')
        });
        if (video) {
            record.video_versions = sizes(own(post, 'videoResources'), MAX.versions);
            if (!record.video_versions.some(v => file(v.url))) record.video_versions = [bare({ url: own(post, 'videoUrl') })];
        }
        // Square sizes are left out of displayResources: a square photo only has src.
        const photos = sizes(own(post, 'displayResources'), MAX.candidates);
        record.image_versions2 = bare({ candidates: photos.some(p => file(p.url)) ? photos : [bare({ url: own(post, 'src') })] });
        // hasAudio is also false when Instagram did not say: only true is worth repeating.
        if (own(post, 'hasAudio') === true) record.has_audio = true;
        const audience = own(post, 'audience');
        if (typeof audience === 'string') record.audience = audience.replace(/^MediaAudience\./, '').toLowerCase();
        if (own(post, 'isSponsored') === true) record.is_ad = true;
        if (own(own(post, 'mutingInfo'), 'should_mute_audio') === true ||
                own(own(post, 'clipsMusicAttributionInfo'), 'should_mute_audio') === true)
            record.should_mute_audio = true;
        const slides = child ? [] : listOf(own(post, 'sidecarChildren'), MAX.children);
        if (slides.length || own(post, 'isSidecar') === true) {
            record.media_type = 8;
            record.carousel_media = slides.map(slide => original(slide, true));
        }
        return record;
    }

    function renamed(post) {
        return Array.isArray(own(post, 'videoResources')) || Array.isArray(own(post, 'displayResources'));
    }

    /* ---------- people: a number, and what the page says about it ---------- */

    const people = new Map(), numbers = new Map();

    function learn(user) {
        if (!user || !user.pk || (!user.username && user.is_private === undefined) || people.size > 5000) return;
        const known = people.get(user.pk) || bare({ pk: user.pk });
        if (!known.username) put(known, 'username', user.username);
        // Private if anything says so: it decides whether a save may start by itself.
        if (user.is_private !== undefined) known.is_private = known.is_private === true || user.is_private;
        people.set(user.pk, known);
        if (known.username) numbers.set(known.username.toLowerCase(), user.pk);
    }

    function isPerson(record) {
        return typeof own(record, 'username') === 'string' || typeof own(record, 'is_private') === 'boolean';
    }

    /** true, false, or null when the page does not say whose it is. */
    function isBy(user, name) {
        if (!user) return null;
        if (user.username) return user.username.toLowerCase() === name;
        if (!user.pk) return null;
        return user.pk === name || (numbers.has(name) ? numbers.get(name) === user.pk : null);
    }

    /* ---------- React: from an element on screen to what drew it ---------- */

    /**
     * The components around an element, innermost first. React keeps two copies of each one and an
     * element may point at the old copy, which still describes the PREVIOUS story. The path is
     * therefore walked back down from the current tree of the root, and dropped if that fails.
     */
    function pathOf(element, go) {
        const raw = [];
        for (const key of keysOf(element, 200)) if (key.startsWith('__reactFiber$')) { raw.push(own(element, key)); break; }
        if (!isObject(raw[0])) return [];
        report.react = true;
        for (let f = own(raw[0], 'return'); isObject(f) && raw.length < MAX.hops && go(); f = own(f, 'return')) raw.push(f);
        const top = raw[raw.length - 1], current = own(own(top, 'stateNode'), 'current');
        if (!isObject(current) || (current !== top && current !== own(top, 'alternate'))) return [];
        const path = [current];
        for (let i = raw.length - 2, parent = current; i >= 0; i--) {
            const other = own(raw[i], 'alternate');
            let next = own(parent, 'child');
            for (let n = 0; isObject(next) && next !== raw[i] && next !== other; next = own(next, 'sibling'))
                if (++n > MAX.siblings || !go()) return [];
            if (!isObject(next)) return [];
            path.push(next);
            parent = next;
        }
        return path.reverse();
    }

    /** The part of an element that can really be seen, or null. Slides beside the current one are clipped. */
    function seen(node, width, height, least) {
        const r = node.getBoundingClientRect(), whole = r.right - r.left;
        let left = Math.max(r.left, 0), top = Math.max(r.top, 0), right = Math.min(r.right, width), bottom = Math.min(r.bottom, height);
        const area = () => right > left && bottom > top ? (right - left) * (bottom - top) : 0;
        let solid = 1, loose = false;
        if (area() < least) return null;
        for (let n = node, i = 0; n && i < MAX.ancestors && !/^(?:BODY|HTML)$/.test(n.tagName); n = n.parentElement, i++) {
            const style = view.getComputedStyle(n), fade = parseFloat(style.opacity);
            if (i === 0 && style.visibility !== 'visible') return null;
            if (fade >= 0) solid *= fade;
            // A box placed freely is only clipped by ancestors that are placed too.
            if (i > 0 && !(loose && style.position === 'static')) {
                if (style.overflowX !== 'visible' || style.overflowY !== 'visible') {
                    const c = n.getBoundingClientRect();
                    left = Math.max(left, c.left);
                    right = Math.min(right, c.right);
                    top = Math.max(top, c.top);
                    bottom = Math.min(bottom, c.bottom);
                }
                loose = false;
            }
            if (style.position === 'fixed') break;
            if (style.position === 'absolute') loose = true;
        }
        return solid < 0.05 || area() < least ? null : bare({ left, top, right, bottom, area: area(), share: (right - left) / whole });
    }

    /**
     * What is at the middle of the screen, top first: the pictures and players drawn there, and the
     * boxes around them, which name the story also before "tap to start", when there is no player yet.
     */
    function survey() {
        const page = bare({ media: [], layers: [], relay: null, redux: null }), go = budget(0.35);
        const root = doc.documentElement;
        const width = Number(view.innerWidth) || root.clientWidth, height = Number(view.innerHeight) || root.clientHeight;
        const x = width / 2, y = height / 2, stack = Array.from(doc.elementsFromPoint(x, y)).slice(0, MAX.layers);
        // A viewer can lie over the page it was opened from. What a large opaque box covers cannot be seen.
        const wall = stack.findIndex(node => {
            const r = node.getBoundingClientRect();
            return (r.right - r.left) * (r.bottom - r.top) >= width * height / 2 && opaque(view.getComputedStyle(node).backgroundColor);
        });
        const covered = (node, rank) => wall >= 0 && rank > wall && !node.contains(stack[wall]);
        // A player can ignore touches: then the box around it is what the point finds.
        const depth = node => {
            for (let n = node, i = 0; n && i < MAX.ancestors; n = n.parentElement, i++) if (stack.includes(n)) return stack.indexOf(n);
            return -1;
        };
        for (const tag of ['video', 'img']) {
            const nodes = doc.querySelectorAll(tag), total = nodes.length;
            // The viewer can be at either end of a long page.
            for (let i = 0; i < total; i++) {
                if (total > MAX.nodes && i === MAX.nodes / 2) i = total - MAX.nodes / 2;
                const box = seen(nodes[i], width, height, width * height * 0.04);
                if (!box) continue;
                const one = bare({ node: nodes[i], video: tag === 'video', box, rank: depth(nodes[i]), path: pathOf(nodes[i], go) });
                page.media.push(one);
                if (one.rank >= 0 && !covered(one.node, one.rank) && box.left <= x && box.right >= x && box.top <= y && box.bottom >= y)
                    page.layers.push(one);
            }
        }
        stack.forEach((node, rank) => {
            if (!covered(node, rank) && !page.layers.some(l => l.node === node)) page.layers.push(bare({ node, rank, path: pathOf(node, go) }));
        });
        page.layers.sort((a, b) => a.rank - b.rank || (b.box ? b.box.area : 0) - (a.box ? a.box.area : 0));
        const visited = new Set();
        for (const layer of page.layers.concat(page.media)) for (const fiber of layer.path) {
            if (visited.has(fiber)) break;
            visited.add(fiber);
            const props = own(fiber, 'memoizedProps');
            for (const holder of [props, own(props, 'value')]) {
                if (!page.relay && isObject(own(holder, 'environment'))) {
                    const source = call(call(own(holder, 'environment'), 'getStore'), 'getSource');
                    if (isObject(source)) page.relay = source;
                }
                if (!page.redux && isObject(own(holder, 'store'))) {
                    const state = call(own(holder, 'store'), 'getState');
                    if (isObject(own(state, 'stories'))) page.redux = state;
                }
            }
        }
        page.fibers = visited;
        report.relay = !!page.relay;
        report.redux = !!page.redux;
        report.media = page.media.length;
        report.layers = page.layers.length;
        return page;
    }

    function opaque(color) {
        const alpha = /^rgba\([^)]*,\s*([\d.]+)\)$/.exec(color);
        return alpha ? Number(alpha[1]) > 0.95 : /^rgb\(/.test(color);
    }

    let page = bare({ media: [], layers: [], relay: null, redux: null, fibers: new Set() });

    /* ---------- where the record can be ---------- */

    const holds = record => HOLDS.some(name => isObject(own(record, name)));

    /** One pass over Relay's records: items by number and by code, the reels that list them, people. */
    let index = null;
    function relayIndex() {
        if (index) return index;
        index = bare({ items: new Map(), codes: new Map(), reels: new Map() });
        const source = page.relay, s = shape(source), go = budget(0.5), lists = [];
        if (!source) return index;
        const ids = call(source, 'getRecordIDs'), total = Number(own(ids, 'length')) || 0;
        const add = (map, key, record) => { if (key) { if (map.has(key)) map.get(key).push(record); else map.set(key, [record]); } };
        report.records = total;
        if (total > MAX.records) cut = true;
        // The newest records come last, and they are the ones on screen.
        for (let i = total - 1; i >= Math.max(0, total - MAX.records) && go(); i--) {
            const id = own(ids, i);
            const record = typeof id === 'string' ? call(source, 'get', id) : null;
            if (!isObject(record)) continue;
            if (isPerson(record)) learn(person(s, record));
            else if (own(record, 'reel_type') || /Reel/.test(String(own(record, '__typename') || ''))) lists.push(record);
            if (!holds(record) && (own(record, 'media_type') === undefined || !HOLDS.some(name => isObject(s.field(record, name))))) continue;
            add(index.items, identity(record).pk, record);
            const code = own(record, 'code');
            if (typeof code === 'string') add(index.codes, code.slice(0, 11), record);
        }
        for (const reel of lists) {
            const user = s.field(reel, 'user'), owner = isObject(user) ? person(s, user) : null;
            for (const entry of s.list(s.field(reel, 'items'), 500))
                add(index.reels, identity(entry).pk, bare({ id: String(own(reel, 'id') || ''), owner }));
        }
        report.items = index.items.size;
        return index;
    }

    function fromRelay(wanted) {
        const { items, codes, reels } = relayIndex();
        const found = new Set((wanted.code ? codes.get(wanted.code.slice(0, 11)) : null) || items.get(wanted.id) || []);
        return Array.from(found).filter(record => matches(record, wanted)).map(record => {
            const reel = (reels.get(identity(record).pk) || []).find(r => r.owner);
            return reduce(page.relay, record, reel && reel.owner);
        });
    }

    /** The mobile viewer's own copy: the one handed to what is on screen, then the one in its store. */
    function fromViewer(wanted) {
        const found = [], posts = own(own(page.redux, 'posts'), 'byId');
        for (const layer of page.layers) for (const fiber of layer.path) {
            const post = own(own(fiber, 'memoizedProps'), 'post');
            if (renamed(post) && matches(post, wanted)) { found.push(post); break; }
        }
        const stored = !found.length && wanted.id ? call(posts, 'get', wanted.id) : null;
        if (isObject(stored) && matches(stored, wanted)) found.push(stored);
        return found.slice(0, 1).map(post => {
            const item = reduce(null, original(post));
            const user = item && item.user && call(own(own(page.redux, 'users'), 'users'), 'get', item.user.pk);
            if (isObject(user)) learn(bare({
                pk: item.user.pk, username: word(own(user, 'username'), 40),
                is_private: typeof own(user, 'isPrivate') === 'boolean' ? own(user, 'isPrivate') : undefined
            }));
            return item;
        });
    }

    const SKIP = ['children', '_owner', 'environment', 'store'];

    /** Records handed to the components themselves, in either spelling. */
    function fromProps(wanted, deep) {
        const found = [], visited = new Set(), go = budget(0.4);
        const look = (node, left) => {
            if (!isObject(node) || visited.has(node) || !go()) return;
            visited.add(node);
            if (Array.isArray(node)) {
                if (deep && left > 0) for (const entry of listOf(node, 500)) look(entry, left - 1);
                return;
            }
            if (holds(node) && matches(node, wanted)) { found.push(reduce(null, node)); return; }
            if (renamed(node) && matches(node, wanted)) { found.push(reduce(null, original(node))); return; }
            if (left > 0) for (const key of keysOf(node, 80))
                if (!SKIP.includes(key) && !key.startsWith('__react')) look(own(node, key), left - 1);
        };
        for (const fiber of page.fibers) {
            look(own(fiber, 'memoizedProps'), deep ? 8 : 2);
            if (deep && found.length) break;
        }
        return found;
    }

    /** The JSON sent with the page. It stays after moving inside the site, so only an exact match counts. */
    let sheets = null;
    function embedded() {
        if (sheets) return sheets;
        sheets = [];
        let total = 0;
        const nodes = doc.querySelectorAll('script[type="application/json"]');
        report.scripts = nodes.length;
        report.broken = 0;
        for (let i = 0; i < Math.min(nodes.length, MAX.scripts); i++) {
            const text = nodes[i].textContent;
            // Empty braces when signed out. Whatever is in them otherwise is not looked at.
            const mark = '"DTSGInitialData",[],{', at = text.indexOf(mark);
            if (at >= 0 && report.session !== 'in') report.session = text[at + mark.length] === '}' ? 'out' : 'in';
            if (!text.includes('"video_versions"') && !text.includes('"image_versions2"')) continue;
            if (text.length > MAX.script || (total += text.length) > MAX.scriptsTotal) { cut = true; continue; }
            sheets.push(bare({ text, data: undefined }));
        }
        report.sheets = sheets.length;
        return sheets;
    }

    function walk(hints, visit) {
        const go = budget(0.6);
        for (const sheet of embedded()) {
            if (!hints.some(hint => hint && sheet.text.includes(hint))) continue;
            if (Date.now() - started > MAX.millis) { cut = true; break; }
            if (sheet.data === undefined) {
                try { sheet.data = JSON.parse(sheet.text); } catch (e) { sheet.data = null; report.broken++; }
            }
            const stack = [[sheet.data, undefined]], s = shape(null);
            while (stack.length && go()) {
                const [node, reel] = stack.pop();
                let around = reel;
                if (Array.isArray(node)) {
                    for (const entry of listOf(node, 5000)) if (isObject(entry)) stack.push([entry, reel]);
                    continue;
                }
                if (!isObject(node)) continue;
                if (isPerson(node)) learn(person(s, node));
                if (Array.isArray(own(node, 'items'))) {
                    const user = isObject(own(node, 'user')) ? own(node, 'user') : own(node, 'owner');
                    const id = String(own(node, 'id') || ''), owner = isObject(user) ? person(s, user) : bare({ pk: digits(id) });
                    around = bare({ id, owner });
                }
                if (holds(node)) visit(node, around);
                for (const key of keysOf(node, 2000)) {
                    const child = own(node, key);
                    if (isObject(child)) stack.push([child, around]);
                }
            }
        }
    }

    const highlights = new Map();
    function belongs(pk, reel) {
        if (reel && /^highlight:/.test(reel.id)) highlights.set(pk, (highlights.get(pk) || []).concat([reel.id]));
    }

    function fromEmbedded(wanted) {
        const found = [];
        walk([wanted.id, wanted.code], (node, reel) => {
            if (!matches(node, wanted)) return;
            belongs(identity(node).pk, reel);
            found.push(reduce(null, node, reel && reel.owner));
        });
        return found;
    }

    /** The player's own MP4 addresses, only when the player in front names this very item. */
    function fromPlayer(wanted) {
        for (const layer of page.layers) for (const fiber of layer.path) {
            const props = own(fiber, 'memoizedProps');
            if (!playing(props).includes(wanted.id)) continue;
            const versions = streams(props).map(url => bare({ url }));
            if (!versions.length) continue;
            const owner = digits(own(props, 'ownerId'));
            return [reduce(null, bare({
                pk: wanted.id, id: owner ? wanted.id + '_' + owner : wanted.id, media_type: 2, video_versions: versions,
                original_width: own(props, 'originalWidth'), original_height: own(props, 'originalHeight'),
                video_dash_manifest: own(own(props, 'dashInfo'), 'video_dash_manifest')
            }))];
        }
        return [];
    }

    /** Several copies of one item are normal. Copies that disagree are not. */
    function choose(items) {
        const first = items[0];
        if (!first) return null;
        for (const item of items)
            if (item.pk !== first.pk || (item.media_type && first.media_type && item.media_type !== first.media_type) ||
                    (item.user && first.user && item.user.pk && first.user.pk && item.user.pk !== first.user.pk))
                return bare({ conflict: true });
        return items.reduce((best, item) => worth(item) > worth(best) ? item : best);
    }

    const PLACES = [
        ['viewer', fromViewer], ['relay', fromRelay], ['props', fromProps],
        ['embedded', fromEmbedded], ['player', fromPlayer], ['deep', wanted => fromProps(wanted, true)]
    ];
    const answers = new Map();

    /** A record without its code, or with a shorter one, was matched by its number: they are the same thing. */
    function coded(item, wanted) {
        if (item && !item.conflict && wanted.code) item.code = wanted.code;
        return item;
    }

    /** The best record of one item: { item, source }, or null. "told": something besides a player knows the item. */
    function find(wanted) {
        const key = wanted.code || wanted.id;
        if (answers.has(key)) return answers.get(key);
        let best = null, told = false;
        for (const [source, look] of PLACES) {
            const copies = look(wanted).filter(Boolean), item = choose(copies);
            report.tried[source] = (report.tried[source] || 0) + copies.length;
            if (!item) continue;
            told = told || source !== 'player';
            if (!best || item.conflict || worth(item) > worth(best.item)) best = bare({ item, source });
            if (item.conflict || worth(item) === 2) break;
        }
        if (best) {
            best.told = told;
            coded(best.item, wanted);
        }
        answers.set(key, best);
        return best;
    }

    /* ---------- what is in front ---------- */

    /** The numbers a player gives to what it plays. A bare mediaId elsewhere may be the one of the address. */
    function playing(props) {
        const meta = own(props, 'coreVideoPlayerMetaData'), out = [digits(own(props, 'videoFBID')), digits(own(meta, 'videoFBID'))];
        if (out[0] || out[1] || isObject(own(props, 'implementations')) || isObject(own(props, 'dashInfo')) ||
                typeof own(props, 'hdSrc') === 'string' || typeof own(props, 'sdSrc') === 'string')
            out.unshift(identity(bare({ id: own(props, 'mediaId') })).pk);
        return out.filter(Boolean);
    }

    function streams(props) {
        const urls = [own(props, 'hdSrc'), own(props, 'sdSrc')];
        for (const one of listOf(own(props, 'implementations'), 10))
            urls.push(own(own(one, 'data'), 'hdSrc'), own(own(one, 'data'), 'sdSrc'));
        return urls.filter((url, i) => file(url) && urls.indexOf(url) === i);
    }

    /** The items that the components of one element say they are drawing, innermost first. */
    function names(layer) {
        if (layer.names) return layer.names;
        const out = [], loose = [];
        const say = (list, how, id, more) => { if (id) list.push(Object.assign(bare({ id, how }), more)); };
        for (const fiber of layer.path) {
            const props = own(fiber, 'memoizedProps'), post = own(props, 'post');
            if (renamed(post)) {
                const reel = own(props, 'reel');
                say(out, 'post', digits(own(post, 'id')), {
                    exact: true, reel: isObject(reel) ? String(own(reel, 'id') || '') : '', ad: own(reel, 'isSponsored') === true
                });
            }
            const logged = identity(bare({ id: own(own(props, 'value'), 'mediaPk') }));
            say(out, 'context', logged.pk, { exact: !!logged.owner });
            for (const id of playing(props)) say(out, 'player', id);
            // Components of the Relay viewer receive a reference to the record. Outer ones may refer to another.
            for (const name of ['media', 'item', 'story', 'storyItem', 'reelItem', 'post']) {
                let value = own(props, name);
                if (page.relay && typeof own(value, '__id') === 'string') value = call(page.relay, 'get', own(value, '__id'));
                if (holds(value)) say(loose, 'record', identity(value).pk);
            }
        }
        layer.names = out;
        layer.loose = loose;
        return out;
    }

    /** The files that an element shows, by name. */
    function shows(layer) {
        const out = new Set();
        for (const key of ['currentSrc', 'src', 'poster']) out.add(nameOf(layer.node[key]));
        if (layer.video) for (const fiber of layer.path) for (const url of streams(own(fiber, 'memoizedProps'))) out.add(nameOf(url));
        out.delete('');
        return out;
    }

    function hasFile(store, record, files) {
        const s = shape(store), photos = s.field(s.field(record, 'image_versions2'), 'candidates');
        return s.list(s.field(record, 'video_versions'), MAX.versions).concat(s.list(photos, MAX.candidates))
            .some(entry => files.has(nameOf(own(entry, 'url'))));
    }

    /** The only item of the page that has the file on screen. Not proved if part of the page was not read. */
    function byFile(layer) {
        const files = shows(layer), ids = new Set(), go = budget(0.4);
        if (!files.size) return '';
        for (const [id, records] of relayIndex().items) {
            if (!go()) return '';
            if (records.some(record => hasFile(page.relay, record, files))) ids.add(id);
        }
        walk(Array.from(files), node => { if (hasFile(null, node, files)) ids.add(identity(node).pk); });
        ids.delete('');
        return ids.size === 1 && !cut ? Array.from(ids)[0] : '';
    }

    /**
     * The item in front, or null when nothing on screen names one that the page knows. "expected" says
     * which numbers need no proof: a player's number that nobody else mentions proves nothing, and
     * only serves ("alone") when there is no other number to go by.
     */
    function front(expected, alone) {
        const found = name => find(bare({ id: name.id, code: '' }));
        const known = name => name.exact || expected(name.id) || !!found(name) && found(name).told;
        const pick = way => {
            let best = null;
            for (const layer of page.layers) {
                if (best && layer.rank > best.rank) break;
                if (best && !layer.box) continue;
                const name = way(layer);
                if (!name) continue;
                if (!best) best = Object.assign(bare({ rank: layer.rank, video: !!layer.video }), name);
                else if (name.id !== best.id) return bare({ moving: true, how: 'two' });
            }
            return best;
        };
        const best = pick(layer => names(layer).find(known)) ||
            pick(layer => { const id = layer.box ? byFile(layer) : ''; return id ? bare({ id, how: 'file' }) : null; }) ||
            pick(layer => layer.loose.find(known)) ||
            (alone ? pick(layer => names(layer).find(found)) : null);
        report.front = best ? best.how : 'none';
        return best;
    }

    /** The mobile viewer's idea of the current story. It outlives the viewer, so it proves nothing alone. */
    function claimed() {
        const stories = own(page.redux, 'stories'), id = own(stories, 'currentReelId');
        const reel = typeof id === 'string' && id ? call(own(stories, 'reels'), 'get', id) : null;
        const at = own(stories, 'currentReelItemIndex');
        return digits(own(own(reel, 'itemIds'), typeof at === 'number' ? at : 0));
    }

    /* ---------- the address ---------- */

    function address(href) {
        let url;
        try { url = new URL(String(href)); } catch (e) { return null; }
        if (url.protocol !== 'https:' || !/^(?:www\.|m\.)?instagram\.com$/.test(url.hostname) || url.port) return null;
        const path = url.pathname, at = bare({ kind: '', user: '', id: '', code: '', highlight: '', slide: 0, wall: '' });
        if (/^\/accounts\/(?:login|signup|emailsignup|onetap)\b/.test(path)) at.wall = 'login';
        if (/^\/(?:challenge|checkpoint|auth_platform|consent)\b|^\/accounts\/(?:suspended|disabled|two_factor)\b/.test(path)) at.wall = 'check';
        let m = /^\/stories\/highlights\/(\d{1,25})\/?$/.exec(path);
        if (m) return Object.assign(at, { kind: 'highlight', highlight: m[1] });
        m = /^\/stories\/(?!highlights\/?$)([\w.]{1,40})(?:\/(\d{1,25}))?\/?$/.exec(path);
        if (m) return Object.assign(at, { kind: 'story', user: m[1].toLowerCase(), id: m[2] || '' });
        m = /^\/(?:[\w.]{1,40}\/)?(p|reels?|tv)\/(?!audio\/)([\w-]{5,64})(?:\/|$)/.exec(path);
        if (m) Object.assign(at, { kind: m[1] === 'p' ? 'post' : 'reel', code: m[2], slide: Number(url.searchParams.get('img_index')) || 0 });
        return at;
    }

    /* ---------- the answer ---------- */

    function no(reason, extra) { return Object.assign(bare({ ok: false, reason }), extra); }

    /** Checks one record and gives it its owner's name. */
    function finish(found, name, extra) {
        if (!found) return null;
        const item = found.item;
        if (item.conflict) return no('conflict', extra);
        const about = item.user && people.get(item.user.pk);
        if (about) {
            if (!item.user.username) put(item.user, 'username', about.username);
            if (about.is_private !== undefined) item.user.is_private = item.user.is_private === true || about.is_private;
        }
        if (item.is_ad || item.product_type === 'ad') return no('ad', extra);
        if (name && isBy(item.user, name) === false) return no('owner', extra);
        report.item = bare({
            type: item.media_type || 0, versions: (item.video_versions || []).length,
            sized: (item.video_versions || []).filter(v => v.width && v.height).length,
            photos: item.image_versions2 ? item.image_versions2.candidates.length : 0,
            slides: (item.carousel_media || []).length, manifest: !!item.video_dash_manifest,
            sound: item.has_audio === undefined ? 'unknown' : item.has_audio, named: !!(item.user && item.user.username),
            hidden: item.user && item.user.is_private !== undefined ? item.user.is_private : 'unknown'
        });
        if (!usable(item)) return no('files', extra);
        return Object.assign(bare({ ok: true, id: item.pk, source: found.source, item }), extra);
    }

    /** Which slide of a carousel can be seen: by its record or file, then by what the address says. */
    function slideOf(item) {
        const slides = item.carousel_media || [];
        let best = -1, share = 0.6;
        for (const one of page.media) {
            const said = names(one).concat(one.loose).find(name => slides.some(s => s.pk === name.id)), files = shows(one);
            const same = slides.filter(s => said ? s.pk === said.id : hasFile(null, s, files));
            if (same.length !== 1 || one.box.share <= share) continue;
            best = slides.indexOf(same[0]);
            share = one.box.share;
        }
        report.slide = best >= 0 ? 'screen' : 'address';
        const at = address(location.href).slide;
        if (best < 0 && at > 0 && at <= slides.length) best = at - 1;
        return best < 0 ? undefined : best;
    }

    /** What was asked for decides, not the page that the viewer may have moved to. Only a highlight names nobody. */
    function kindOf(at, post, asked) {
        if (post) return at.code ? at.kind : 'reel';
        return (asked && own(options, 'user')) || at.kind === 'story' ? 'story' : 'highlight';
    }

    function read() {
        const at = address(location.href), asked = wish(own(options, 'want')), follow = own(options, 'follow') === true;
        const name = (word(own(options, 'user'), 40) || (at ? at.user : '')).toLowerCase();
        if (!at || (!at.kind && !at.wall && !asked)) return no('address');
        if (at.wall) return no(at.wall);
        const post = !!(asked || at).code;
        const extra = bare({ kind: kindOf(at, post, asked) });
        try { page = survey(); } catch (e) { report.survey = false; /* the data sent with the page may still do */ }
        embedded();
        const nothing = reason => {
            if (cut) return no('partial', extra);
            if (!at.kind) return no('left', extra);
            if (own(own(page.redux, 'stories'), 'isLoading') === true || !report.react || doc.readyState === 'loading') return no('loading', extra);
            // Nobody sees a story without an account: with one on screen, the page was read before signing in.
            return no(report.session === 'out' && (post || !extra.visible) ? 'login' : reason, extra);
        };

        if (post) {
            let wanted = asked || wish(at.code), found = find(wanted);
            const mine = id => id === wanted.id || (!!found && !found.item.conflict &&
                (id === found.item.pk || (found.item.carousel_media || []).some(s => s.pk === id)));
            const ahead = front(mine);
            if (ahead && !ahead.moving) {
                const same = mine(ahead.id);
                // The app asks for what is visible when its record is not here: a picture beside a reel is not it.
                if (same || ahead.video || at.kind !== 'reel') extra.visible = same && found && !found.item.conflict ? found.item.pk : ahead.id;
                // Reels scroll by, and the address may be late. Pictures under a post are only suggestions.
                if (!same && !asked && at.kind === 'reel' && ahead.video) {
                    if (!follow) return no('other', extra);
                    wanted = bare({ id: ahead.id, code: '' });
                    found = find(wanted);
                }
            }
            // A code names one post, whoever shares it: the link can carry the name of a co-author.
            return finish(found, '', extra) || nothing('absent');
        }

        // First of all, while there is time: the item that was asked for.
        const named = asked ? asked.id : at.id;
        if (named) find(bare({ id: named, code: '' }));
        const ahead = front(id => id === named, !named), claim = claimed();
        if (ahead && !ahead.moving) extra.visible = ahead.id;
        const compare = id => !id || !extra.visible ? 'none' : id === extra.visible ? 'same' : 'differs';
        report.address = compare(at.id);
        report.state = compare(claim);
        if (asked) {
            const answer = finish(find(bare({ id: named, code: '' })), name, extra);
            if (answer) return answer;
            if (!follow || !ahead || ahead.moving) return nothing('absent');
        }
        if (ahead && ahead.moving) return no('moving', extra);
        if (!ahead) {
            // Only the address is left. If the viewer's state contradicts it, neither can be believed.
            if (!at.id || (claim && claim !== at.id)) return nothing('which');
            return finish(find(bare({ id: named, code: '' })), name, extra) || nothing('absent');
        }
        const found = find(bare({ id: ahead.id, code: '' })), answer = finish(found, name, extra);
        if (answer && answer.reason === 'owner') return answer;
        if (at.kind === 'highlight') {
            const reels = ahead.reel ? [ahead.reel] : (relayIndex().reels.get(ahead.id) || []).map(r => r.id)
                .concat(highlights.get(ahead.id) || []).filter(id => /^highlight:/.test(id));
            if (reels.length && !reels.some(id => id.replace(/^highlight:/, '') === at.highlight)) return no('other', extra);
        }
        if (at.id && at.id !== ahead.id && !follow) return no('other', extra);
        if (ahead.ad) return no('ad', extra);
        return answer || nothing('absent');
    }

    /* ---------- NETWORK: one request, only when the app asks for it ---------- */

    /** Judged by the body: Instagram also answers 200 to say no. */
    function judge(text, http, wanted) {
        const why = (reason, how) => no(reason, { report: bare({ v: 1, http, how }) });
        let data = null;
        try { data = JSON.parse(text.replace(/^\s*for\s*\(;;\);/, '')); } catch (e) { /* a page, or half an answer */ }
        if (!isObject(data)) {
            const how = /^\s*</.test(text) ? 'page' : 'text';
            return why(http === 429 ? 'later' : http === 401 ? 'login' : http === 404 ? 'absent' : 'refused', how);
        }
        const say = [own(data, 'message'), own(data, 'error_type'), own(own(data, 'message'), 'errors')]
            .concat(listOf(own(data, 'errors'), 5).map(e => own(e, 'message')))
            .filter(v => typeof v === 'string').join(' ').slice(0, 2000).toLowerCase();
        const codes = listOf(own(data, 'errors'), 5).map(e => Number(own(e, 'code')));
        if (/checkpoint|challenge_|consent_required|suspended/.test(say) || isObject(own(data, 'challenge')) ||
                typeof own(data, 'checkpoint_url') === 'string') return why('check', 'body');
        const wait = /minut|rate.?limit|too many/.test(say);
        const closed = own(data, 'require_login') === true || /login_required|logged out/.test(say) || codes.includes(1675002);
        // Signed out, "wait a few minutes" is only the way it asks to sign in. Otherwise it is a limit to respect.
        if (http === 429 || /feedback_required/.test(say) || own(data, 'spam') === true || codes.includes(1675004) ||
                (wait && (!closed || report.session !== 'out'))) return why('later', 'body');
        if (closed || http === 401) return why('login', 'body');
        if (http === 404 || (http < 500 && /not.found|unavailable|no longer/.test(say))) return why('absent', 'body');
        const items = own(data, 'items');
        if (http !== 200 || own(data, 'status') !== 'ok' || !Array.isArray(items)) return why('refused', http === 200 ? 'status' : 'http');
        if (!items.length) return why('absent', 'empty');
        const record = listOf(items, 5).find(entry => isObject(entry) && matches(entry, wanted));
        if (!record || !identity(record).pk) return why('refused', 'other');
        const at = address(location.href) || bare({ kind: '' }), name = (word(own(options, 'user'), 40) || '').toLowerCase();
        const found = bare({ item: coded(reduce(null, record), wanted), source: 'request' });
        const answer = finish(found, name, bare({ kind: kindOf(at, !!(wanted.code || (at.code && !name)), true) }));
        return Object.assign(answer, { report: bare({ v: 1, http, how: 'body', item: report.item }) });
    }

    /** Public numbers of the site itself, needed by its own addresses. */
    function appId() {
        for (const node of Array.from(doc.querySelectorAll('script:not([src])')).slice(0, MAX.scripts)) {
            const m = /"X-IG-App-ID":"(\d{6,20})"/.exec(node.textContent.slice(0, MAX.script));
            if (m) return m[1];
        }
        return /Android|Mobile/.test(navigator.userAgent) ? '1217981644879628' : '936619743392459';
    }

    async function send(wanted, box) {
        const stop = new AbortController(), timer = setTimeout(() => stop.abort(), MAX.wait);
        const why = (reason, http, how) => no(reason, { report: bare({ v: 1, http, how }) });
        box.stop = () => stop.abort();
        try {
            // No cookie or token is read here: the browser adds the session of the page by itself.
            const response = await view.fetch(HOME + '/api/v1/media/' + wanted.id + '/info/', bare({
                method: 'GET', mode: 'same-origin', credentials: 'same-origin', redirect: 'manual', cache: 'no-store',
                signal: stop.signal, headers: bare({ 'X-IG-App-ID': appId(), 'X-Requested-With': 'XMLHttpRequest' })
            }));
            // Never followed: it can lead to the sign-in page, to a check or home.
            if (response.type === 'opaqueredirect' || (response.status >= 300 && response.status < 400))
                return why(report.session === 'out' ? 'login' : 'refused', response.status, 'redirect');
            if (Number(response.headers.get('content-length')) > MAX.reply) return why('size', response.status, 'body');
            const text = await response.text();
            return text.length > MAX.reply ? why('size', response.status, 'body') : judge(text, response.status, wanted);
        } catch (e) {
            return why('network', 0, stop.signal.aborted ? 'time' : 'failed');
        } finally { clearTimeout(timer); }
    }

    function drop(key, box) {
        try { if (own(view, key) === box) delete view[key]; } catch (e) { /* it was not ours */ }
    }

    function ask() {
        const wanted = wish(own(options, 'id'));
        if (!wanted || !wanted.id || location.origin !== HOME) return no('address');
        embedded();
        const box = bare({ answer: null, stop: null });
        const key = '_' + Array.from(crypto.getRandomValues(new Uint8Array(16)), b => b.toString(16).padStart(2, '0')).join('');
        Object.defineProperty(view, key, bare({ value: box, configurable: true }));
        setTimeout(() => drop(key, box), MAX.keep);
        send(wanted, box).then(answer => { box.answer = answer; }, () => { box.answer = no('error'); });
        return no('pending', { key });
    }

    function poll(stop) {
        const key = own(options, 'key'), box = typeof key === 'string' && /^_[0-9a-f]{32}$/.test(key) ? own(view, key) : null;
        if (!isObject(box)) return no('gone');
        if (stop && box.stop) box.stop();
        if (!stop && !box.answer) return no('pending', { key });
        drop(key, box);
        return stop ? no('gone') : box.answer;
    }

    /** Plain JSON, and never more than the app accepts: WebView writes "<" as six characters. */
    function pack(answer) {
        const weigh = () => { const text = JSON.stringify(answer); return text.length + 5 * (text.split('<').length - 1); };
        if (answer.ok && weigh() > MAX.result) {
            for (const item of [answer.item].concat(answer.item.carousel_media || [])) delete item.video_dash_manifest;
            if (weigh() > MAX.result) answer = no('size', { kind: answer.kind, report: answer.report });
        }
        return JSON.parse(JSON.stringify(answer));
    }

    try {
        const what = own(options, 'do') || 'read';
        if (what === 'poll' || what === 'stop') return pack(poll(what === 'stop'));
        if (what === 'ask') return pack(ask());
        const answer = read();
        if (answer.ok && answer.item.carousel_media) {
            put(answer, 'slide', slideOf(answer.item));
            if (report.slide === 'screen') answer.visible = answer.item.carousel_media[answer.slide].pk;
        }
        report.ready = doc.readyState === 'complete';
        report.cut = cut;
        report.ms = Date.now() - started;
        answer.report = report;
        return pack(answer);
    } catch (e) {
        return { ok: false, reason: 'error', report: { v: 1, where: 'script' } };
    }
})

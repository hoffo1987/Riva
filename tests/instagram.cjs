'use strict';
/* node tests/instagram.cjs, from the root of the project.
 * Evaluates the asset exactly as the app does, in small invented pages. Their shapes follow Instagram's
 * own mobile viewer (Redux), the notes about its newer viewer (Relay) and the JSON sent with its pages.
 * No network: every request is answered here. */
const test = require('node:test');
const assert = require('node:assert/strict');
const fs = require('node:fs');
const vm = require('node:vm');

const FILE = fs.readFileSync('app/src/main/assets/instagram.js', 'utf8');
const SITE = 'https://www.instagram.com', CDN = 'https://scontent-mxp1-1.cdninstagram.com/';
const mp4 = n => CDN + 'o1/v/t2/f2/m78/clip-' + n + '.mp4?oe=6A000000&sig=SECRET';
const jpg = n => CDN + 'v/t51.82787-15/picture-' + n + '.jpg?oe=6A000000&sig=SECRET';
const A = '3798000000000000001', B = '3798000000000000002', C = '3798000000000000003', AD = '3798000000000000099';
const ANNA = '5550001', BEA = '5550002', STORY = '/stories/anna.rossi/' + A + '/';

/* ---------- a tiny browser ---------- */

const part = (props, ...kids) => ({ props, kids });
const box = (tag, at, more, ...kids) => Object.assign({ tag, at, css: {} }, more, { kids });

/** Mounts components and elements like React does: a fiber for each, linked both ways, and the key on the element. */
function mount(spec) {
    const root = { tag: 3, stateNode: {}, memoizedProps: null, alternate: null, return: null, child: null };
    const nodes = [], named = {}, portals = [];
    root.stateNode.current = root;
    const walk = (list, parent, host) => {
        let last = null;
        for (const one of list) {
            const fiber = { tag: 0, memoizedProps: one.props || {}, alternate: null, return: parent, child: null, sibling: null, stateNode: null };
            if (last) last.sibling = fiber; else parent.child = fiber;
            last = fiber;
            one.fiber = fiber;
            let inside = host;
            if (one.tag) {
                const [left, top, width, height] = one.at;
                inside = Object.assign({
                    tagName: one.tag, parentElement: host, kids: [], css: one.css, __reactFiber$k3y: fiber,
                    getBoundingClientRect: () => ({ left, top, width, height, right: left + width, bottom: top + height }),
                    contains(other) { for (let n = other; n; n = n.parentElement) if (n === this) return true; return false; }
                }, one.attrs);
                if (one.bare) delete inside.__reactFiber$k3y;
                fiber.tag = 5;
                fiber.stateNode = one.node = inside;
                if (host) host.kids.push(inside);
                if (one.name) named[one.name] = inside;
                nodes.push(inside);
            }
            if (one.into) portals.push([one, host]);
            walk(one.kids || [], fiber, inside);
        }
    };
    const body = { tagName: 'BODY', parentElement: null, kids: [], css: {}, getBoundingClientRect: () => ({ left: 0, top: 0, right: 0, bottom: 0 }), contains: () => true };
    walk(spec, root, body);
    for (const [one, host] of portals) for (const kid of one.kids) {
        host.kids.splice(host.kids.indexOf(kid.node), 1);
        kid.node.parentElement = named[one.into];
        named[one.into].kids.unshift(kid.node);
    }
    return { root, nodes, body };
}

/** The window of one page. "size" is what the person sees; "scripts" is the JSON sent with the page. */
function open(path, spec, more) {
    const { size = [412, 915], scripts = [], inline = [], ready = 'complete', fetch, agent = 'Android 10; Mobile' } = more || {};
    const { nodes, body } = mount(spec);
    const css = node => Object.assign({ visibility: 'visible', opacity: '1', overflowX: 'visible', overflowY: 'visible', position: 'static', backgroundColor: 'rgba(0, 0, 0, 0)' }, node.css);
    const hit = (x, y) => {
        const out = [], inside = n => { const r = n.getBoundingClientRect(); return r.left <= x && r.right > x && r.top <= y && r.bottom > y; };
        const visit = node => {
            for (const kid of node.kids.slice().sort((a, b) => (b.css.zIndex || 0) - (a.css.zIndex || 0) || node.kids.indexOf(b) - node.kids.indexOf(a))) {
                if (css(kid).overflowX !== 'visible' && !inside(kid)) continue;
                visit(kid);
                if (inside(kid) && css(kid).visibility === 'visible' && kid.css.pointerEvents !== 'none') out.push(kid);
            }
        };
        visit(body);
        return out.concat(body);
    };
    const texts = scripts.map(s => ({ textContent: typeof s === 'string' ? s : JSON.stringify(s) }));
    const world = vm.createContext({
        innerWidth: size[0], innerHeight: size[1], getComputedStyle: css, URL, crypto: globalThis.crypto, setTimeout, clearTimeout, AbortController,
        fetch: fetch || (() => { throw new Error('no network in this test'); }), navigator: { userAgent: agent },
        location: { href: path.startsWith('/') ? SITE + path : path, origin: path.startsWith('/') ? SITE : new URL(path).origin },
        document: {
            documentElement: { clientWidth: size[0], clientHeight: size[1] }, readyState: ready, elementsFromPoint: hit,
            querySelectorAll: q => q === 'script[type="application/json"]' ? texts : q.startsWith('script') ? texts.concat(inline.map(t => ({ textContent: t })))
                : nodes.filter(n => n.tagName === q.toUpperCase())
        }
    });
    world.window = vm.runInContext('this', world);
    return world;
}

/** What the app does: one string to evaluateJavascript, and the text that comes back. */
const run = (world, options) => JSON.parse(vm.runInContext('JSON.stringify((' + FILE + ')(' + JSON.stringify(options || {}) + '))', world, { timeout: 5000 }));
const read = (path, spec, options, more) => run(open(path, spec, more), options);
const brief = got => [got.ok, got.reason || got.id, got.visible];

/* ---------- the mobile viewer: a Redux store and its renamed records ---------- */

const FULL = [0, 0, 412, 915];
/** Immutable's Map as far as the page uses it: get() on the prototype. */
class ImmutableMap { constructor(o) { this._o = o; } get(k) { return this._o[k]; } }

const post = (id, owner, more) => Object.assign({
    id, ownerId: owner, owner: { id: owner }, isVideo: true, isSponsored: false, isSidecar: false, productType: 'story',
    postedAt: 1798590000, expiringAt: 1798676400, videoDuration: 14.2, hasAudio: true,
    dimensions: { width: 720, height: 1280 }, sidecarChildren: [],
    dashInfo: { is_dash_eligible: true, number_of_qualities: 2, video_dash_manifest: '<?xml version="1.0"?><MPD></MPD>' },
    videoUrl: mp4(id + '-101'),
    videoResources: [{ configWidth: 720, configHeight: 1280, mimeType: null, profile: 'MAIN', src: mp4(id + '-101'), type: 101 },
        { configWidth: 0, configHeight: 0, mimeType: null, profile: 'MAIN', src: mp4(id + '-102'), type: 102 }],
    displayResources: [{ configWidth: 1080, configHeight: 1920, src: jpg(id) }], src: jpg(id)
}, more);
const photo = (id, owner, more) => post(id, owner, Object.assign({
    isVideo: false, videoUrl: undefined, videoResources: [], hasAudio: false,
    dashInfo: { is_dash_eligible: false, number_of_qualities: null, video_dash_manifest: null }
}, more));
const reel = (id, items, more) => Object.assign({ id, userId: id, itemIds: items, type: 'GraphReel' }, more);

function state(current, index, reels, posts) {
    const byId = {};
    posts.forEach(p => { byId[p.id] = p; });
    return {
        stories: { currentReelId: current, currentReelItemIndex: index, isLoading: false, reels: new ImmutableMap(reels) },
        posts: { byId: new ImmutableMap(byId) },
        users: { users: new ImmutableMap({ [ANNA]: { id: ANNA, username: 'anna.rossi', isPrivate: false }, [BEA]: { id: BEA, username: 'bea', isPrivate: true } }) }
    };
}

/** gate: "tap to start" or "view story" is still there, so there is no player. */
function mobile(redux, shown, shownReel, gate) {
    return [part({ store: { getState: () => redux } }, part({ post: shown, reel: shownReel, reelItemIndex: 0 },
        box('SECTION', FULL, { css: { position: 'fixed', backgroundColor: 'rgb(38, 38, 38)' } },
            part({ post: shown, reelId: shownReel && shownReel.id }, gate ? box('BUTTON', [100, 400, 212, 60]) :
                part({ mediaId: shown && shown.id }, box(shown && shown.isVideo ? 'VIDEO' : 'IMG', FULL, { attrs: { src: shown && shown.isVideo ? 'blob:' + SITE + '/x' : jpg(shown && shown.id) } }))),
            box('DIV', FULL, { css: { position: 'absolute' } }))))];
}
const anna = reel(ANNA, [A, B]);
const two = index => state(ANNA, index, { [ANNA]: anna }, [post(A, ANNA), post(B, ANNA)]);

test('mobile: the story in front, although the address has no number', () => {
    const got = read('/stories/anna.rossi/', mobile(two(1), post(B, ANNA), anna));
    assert.deepEqual(brief(got), [true, B, B]);
    assert.equal(got.source, 'viewer');
    assert.equal(got.kind, 'story');
    assert.equal(got.item.id, B + '_' + ANNA);
    assert.equal(got.item.media_type, 2);
    assert.deepEqual(got.item.video_versions[0], { url: mp4(B + '-101'), type: 101, width: 720, height: 1280 });
    assert.deepEqual(got.item.video_versions[1], { url: mp4(B + '-102'), type: 102 }, 'an unknown size is left out, not zero');
    assert.deepEqual(got.item.user, { pk: ANNA, username: 'anna.rossi', is_private: false });
    assert.equal(got.item.original_height, 1280);
    assert.equal(got.item.taken_at, 1798590000);
    assert.match(got.item.video_dash_manifest, /<MPD>/);
    assert.deepEqual([got.report.front, got.report.state, got.report.redux, got.report.relay], ['post', 'same', true, false]);
});

test('mobile: before "tap to start" and "view story" there is no player, and the story is still known', () => {
    for (const make of [post, photo]) {
        const s = state(ANNA, 0, { [ANNA]: anna }, [make(A, ANNA), post(B, ANNA)]);
        for (const path of ['/stories/anna.rossi/', '/stories/anna.rossi/' + A + '/'])
            assert.deepEqual(brief(read(path, mobile(s, make(A, ANNA), anna, true))), [true, A, A]);
    }
});

test('mobile: a photo story, and a square one that only has src', () => {
    const s = p => state(ANNA, 0, { [ANNA]: anna }, [p]);
    const tall = photo(A, ANNA), square = photo(A, ANNA, { displayResources: [], dimensions: { width: 1080, height: 1080 } });
    let got = read('/stories/anna.rossi/' + A + '/', mobile(s(tall), tall, anna));
    assert.equal(got.item.media_type, 1);
    assert.deepEqual(got.item.image_versions2.candidates, [{ url: jpg(A), width: 1080, height: 1920 }]);
    assert.equal('has_audio' in got.item, false, 'false may only mean that Instagram did not say');
    got = read('/stories/anna.rossi/' + A + '/', mobile(s(square), square, anna));
    assert.deepEqual(got.item.image_versions2.candidates, [{ url: jpg(A) }]);
    assert.equal(got.item.original_width, 1080);
});

test('mobile: the address names an expired story and another one is shown', () => {
    const page = mobile(two(0), post(A, ANNA), anna), path = '/stories/anna.rossi/' + C + '/';
    assert.deepEqual(brief(read(path, page)), [false, 'other', A]);
    assert.deepEqual(brief(read(path, page, { follow: true })), [true, A, A]);
    assert.deepEqual(brief(read(path, page, { want: C })), [false, 'absent', A]);
    assert.deepEqual(brief(read(path, page, { want: C, follow: true })), [true, A, A]);
});

test('mobile: the address is already on the next person', () => {
    const page = mobile(two(0), post(A, ANNA), anna);
    for (const options of [{}, { follow: true }]) for (const path of ['/stories/bea/', '/stories/bea/' + C + '/'])
        assert.deepEqual(brief(read(path, page, options)), [false, 'owner', A]);
});

test('want: the viewer has moved on, and the story of the link is still in the page', () => {
    const page = mobile(two(1), post(B, ANNA), anna);
    assert.deepEqual(brief(read('/stories/anna.rossi/' + B + '/', page, { want: A, user: 'anna.rossi' })), [true, A, B]);
    assert.deepEqual(brief(read('/stories/anna.rossi/' + B + '/', page, { want: A })), [true, A, B]);
    assert.deepEqual(brief(read('/stories/anna.rossi/', page, { want: A, follow: true })), [true, A, B], 'the link wins over the screen');
    // The viewer has gone on to the next person by itself.
    const s = state(BEA, 0, { [ANNA]: anna, [BEA]: reel(BEA, [C]) }, [post(A, ANNA), post(C, BEA)]), next = mobile(s, post(C, BEA), reel(BEA, [C]));
    assert.deepEqual(brief(read('/stories/bea/' + C + '/', next, { want: A, user: 'Anna.Rossi' })), [true, A, C]);
    assert.deepEqual(brief(read('/stories/bea/' + C + '/', next, { want: A, user: 'bea' })), [false, 'owner', C]);
    assert.deepEqual(brief(read('/stories/bea/' + C + '/', next, { want: A })), [false, 'owner', C]);
    // Or to a highlight.
    const got = read('/stories/highlights/179/', next, { want: A, user: 'anna.rossi' });
    assert.deepEqual([got.ok, got.id, got.kind], [true, A, 'story']);
    // And then it closed.
    assert.deepEqual(brief(read('/', next, { want: B, user: 'anna.rossi' })), [false, 'left', C]);
    assert.deepEqual(brief(read('/', next, { want: A, user: 'anna.rossi' })), [true, A, C]);
    assert.equal(read('/', next).reason, 'address');
});

test('mobile: an ad between two stories is refused', () => {
    const ad = post(AD, BEA, { isSponsored: true, productType: 'ad' }), sponsored = reel(BEA, [AD], { isSponsored: true });
    const s = state(BEA, 0, { [BEA]: sponsored, [ANNA]: anna }, [ad, post(A, ANNA)]);
    assert.equal(read('/stories/bea/' + AD + '/', mobile(s, ad, sponsored)).reason, 'ad');
    const quiet = post(AD, BEA), own = post(AD, BEA, { isSponsored: true });
    assert.equal(read('/stories/bea/' + AD + '/', mobile(s, quiet, sponsored)).reason, 'ad', 'only the reel says so');
    assert.equal(read('/stories/bea/' + AD + '/', mobile(s, own, reel(BEA, [AD]))).reason, 'ad', 'only the story says so');
});

test('mobile: still loading, and nothing loaded', () => {
    const s = state(null, 0, {}, []), empty = [part({ store: { getState: () => s } }, box('MAIN', FULL))], path = '/stories/anna.rossi/' + A + '/';
    s.stories.isLoading = true;
    assert.equal(read(path, empty).reason, 'loading');
    s.stories.isLoading = false;
    assert.equal(read(path, empty).reason, 'absent');
    assert.equal(read(path, []).reason, 'loading', 'React has not drawn anything yet');
    assert.equal(read(path, empty, {}, { ready: 'loading' }).reason, 'loading');
});

test('mobile: a highlight never has a number of the story in its address', () => {
    const h = reel('highlight:17900000000000001', [A, B], { userId: ANNA, highlightReelId: '17900000000000001' });
    const page = mobile(state(h.id, 1, { [h.id]: h }, [post(A, ANNA), photo(B, ANNA)]), photo(B, ANNA), h);
    const got = read('/stories/highlights/17900000000000001/', page);
    assert.deepEqual(brief(got), [true, B, B]);
    assert.equal(got.kind, 'highlight');
    assert.equal(read('/stories/highlights/17900000000000009/', page).reason, 'other');
    assert.deepEqual(brief(read('/stories/highlights/17900000000000001/', page, { want: A })), [true, A, B]);
    // Only Relay is known to write "highlight:" before the number.
    const short = Object.assign({}, h, { id: '17900000000000001' }), bare = mobile(state(short.id, 1, { [short.id]: short }, [photo(B, ANNA)]), photo(B, ANNA), short);
    assert.deepEqual(brief(read('/stories/highlights/17900000000000001/', bare)), [true, B, B]);
    assert.equal(read('/stories/highlights/17900000000000009/', bare).reason, 'other');
    // The viewer closed, or went on to a post: what the link named is still a story of a highlight.
    for (const path of ['/anna.rossi/', '/'])
        assert.equal(read(path, page, { want: A }).kind, 'highlight');
    assert.equal(read('/anna.rossi/', page, { want: A, user: 'anna.rossi' }).kind, 'story');
});

test('React keeps an old copy of a component, which still holds the previous story', () => {
    const page = mobile({}, post(B, ANNA), anna), viewer = page[0].kids[0], world = open('/stories/anna.rossi/', page);
    const old = Object.assign({}, viewer.fiber, { memoizedProps: { post: post(A, ANNA), reel: anna }, alternate: viewer.fiber });
    viewer.fiber.alternate = old;
    viewer.kids[0].fiber.return = old;
    assert.deepEqual(brief(run(world)), [true, B, B]);
    // A tree that can no longer be tied to the root is not believed.
    old.alternate = viewer.fiber.alternate = null;
    assert.equal(run(world).ok, false);
});

test('two stories at once, while one slides over the other', () => {
    const card = id => part({ post: post(id, ANNA), reel: anna }, box('VIDEO', FULL, { css: { pointerEvents: 'none' }, attrs: { src: 'blob:x' } }));
    assert.equal(read('/stories/anna.rossi/', [box('SECTION', FULL, {}, card(A), card(B))]).reason, 'moving');
});

/* ---------- the Relay viewer: normalized records ---------- */

class RecordSource {
    constructor(records) { this._r = records; }
    get(id) { return this._r[id]; }
    getRecordIDs() { return Object.keys(this._r); }
}
const environment = records => ({ getStore: () => ({ getSource: () => new RecordSource(records) }) });

function records(list) {
    const out = { 'client:root': { __id: 'client:root', __typename: '__Root' } };
    for (const m of list) {
        const key = 'XDTMediaDict:' + m.pk;
        out[key] = Object.assign({
            __id: key, __typename: 'XDTMediaDict', pk: m.pk, id: m.pk + '_' + m.owner, code: m.code, media_type: 2, product_type: 'story',
            taken_at: 1798590000, original_width: 720, original_height: 1280, has_audio: true, video_dash_manifest: null,
            user: { __ref: 'XDTUserDict:' + m.owner }, image_versions2: { __ref: key + ':iv2' },
            video_versions: { __refs: [key + ':v0', key + ':v1'] }
        }, m.more);
        out[key + ':iv2'] = { __id: key + ':iv2', candidates: { __refs: [key + ':c0'] } };
        out[key + ':c0'] = { url: jpg(m.pk), width: 1080, height: 1920 };
        out[key + ':v0'] = { type: 101, url: mp4(m.pk + '-hd') };
        out[key + ':v1'] = { type: 103, url: mp4(m.pk + '-hd') };
    }
    out['XDTUserDict:' + ANNA] = { __id: 'XDTUserDict:' + ANNA, pk: ANNA, id: ANNA, username: null, is_private: false };
    out['client:reel:user'] = { __id: 'client:reel:user', pk: ANNA, username: 'anna.rossi' };
    out['XDTUserDict:' + BEA] = { __id: 'XDTUserDict:' + BEA, pk: BEA, id: BEA, username: 'bea', is_private: true };
    return out;
}
const PHOTO = { media_type: 1, video_versions: null };
const LIST = [{ pk: A, owner: ANNA }, { pk: B, owner: ANNA }, { pk: C, owner: BEA }];
const LAYOUTS = { small: { size: [412, 915], card: FULL }, large: { size: [1440, 900], card: [467, 40, 506, 820] } };
const viewed = (pk, owner) => ({ value: { mediaPk: pk + '_' + owner, authorId: owner, reelPosition: 0, takenAt: 1798590000 } });
const player = (id, more) => Object.assign({ videoFBID: id, mediaId: id, implementations: [{ data: { hdSrc: mp4('hd-' + id), sdSrc: mp4('sd-' + id) } }] }, more);
const media = (tag, at, src) => box(tag, at, { css: { pointerEvents: 'none' }, attrs: { src: src || 'blob:' + SITE + '/y' } });

/**
 * video: props of the player. It is drawn in the card through a portal, so nothing above it in React knows
 * the story. shown: the photo, whose context names it. gate: neither yet, only the card.
 */
function relay(layout, { list = LIST, extra = {}, redux, video, shown, src, gate, behind = [] }) {
    const { card } = LAYOUTS[layout], full = [0, 0].concat(LAYOUTS[layout].size), middle = [box('DIV', card, { css: { position: 'absolute' } })];
    if (shown) middle.unshift(part(viewed(shown, ANNA), media('IMG', card, src || jpg(shown))));
    if (gate) middle.unshift(part(viewed(gate, ANNA), box('DIV', card, {}, box('BUTTON', [card[0] + 100, 400, 212, 60]))));
    const beside = layout === 'small' ? [] : [[150, BEA, C], [1100, ANNA, A]].map(([x, who, pk]) =>
        part(viewed(pk, who), box('DIV', [x, 290, 192, 320], {}, media('IMG', [x, 290, 192, 320], jpg(pk)))));
    return [part({ store: { getState: () => redux || state(null, 0, {}, []) } }, part({ environment: environment(Object.assign(records(list), extra)) },
        ...behind,
        media('VIDEO', [0, 0, 0, 0]),
        box('SECTION', full, { css: { position: 'fixed', backgroundColor: 'rgb(26, 26, 26)' } },
            box('DIV', card, { name: 'card', css: { position: 'absolute', overflowX: 'hidden', overflowY: 'hidden' } }, ...middle), ...beside,
            video ? Object.assign(part(video, media('VIDEO', card, src)), { into: 'card' }) : part({}))))];
}
const both = fn => { for (const layout of Object.keys(LAYOUTS)) fn((path, view, options, more) => read(path, relay(layout, view), options, Object.assign({ size: LAYOUTS[layout].size }, more)), layout); };

test('relay: exact record out of several, owner named by another record', () => both((go, layout) => {
    for (const path of ['/stories/anna.rossi/' + B + '/', '/stories/anna.rossi/']) {
        const got = go(path, { video: player(B) });
        assert.deepEqual(brief(got), [true, B, B], layout);
        assert.equal(got.source, 'relay');
        assert.deepEqual(got.item.video_versions.map(v => v.url), [mp4(B + '-hd'), mp4(B + '-hd')]);
        assert.deepEqual(got.item.user, { pk: ANNA, username: 'anna.rossi', is_private: false });
        assert.deepEqual([got.report.front, got.report.relay, got.report.items], ['player', true, 3]);
    }
}));

test('relay: photo stories, and the card before "tap to start"', () => both(go => {
    const list = [{ pk: A, owner: ANNA, more: PHOTO }, { pk: B, owner: ANNA }];
    for (const path of ['/stories/anna.rossi/', '/stories/anna.rossi/' + A + '/']) {
        const got = go(path, { list, shown: A });
        assert.deepEqual([got.id, got.item.media_type, got.report.front], [A, 1, 'context']);
        assert.deepEqual(got.item.image_versions2.candidates, [{ url: jpg(A), width: 1080, height: 1920 }]);
    }
    assert.deepEqual(brief(go('/stories/anna.rossi/', { gate: B })), [true, B, B]);
    assert.deepEqual(brief(go('/stories/anna.rossi/' + B + '/', { gate: B })), [true, B, B]);
}));

test('stale store: the mobile viewer was closed, and its last story is still in Redux', () => both(go => {
    const redux = two(0);
    for (const options of [{}, { follow: true }]) {
        // Another person, then the next story of the same person, then an address without a number.
        assert.deepEqual(brief(go('/stories/bea/' + C + '/', { redux, video: player(C) }, options)), [true, C, C]);
        assert.deepEqual(brief(go('/stories/anna.rossi/' + B + '/', { redux, video: player(B) }, options)), [true, B, B]);
        assert.deepEqual(brief(go('/stories/anna.rossi/', { redux, video: player(B) }, options)), [true, B, B]);
        assert.deepEqual(brief(go('/stories/bea/', { redux, video: player(C) }, options)), [true, C, C]);
        assert.deepEqual(brief(go('/stories/anna.rossi/', { redux, shown: B }, options)), [true, B, B]);
    }
    assert.equal(go('/stories/anna.rossi/', { redux, video: player(B) }).report.state, 'differs');
    assert.deepEqual(brief(go('/stories/anna.rossi/' + B + '/', { video: player(B) })), [true, B, B], 'control: Redux never used');
    assert.equal(go('/', { redux, video: player(B) }).reason, 'address');
}));

test('stale store: nothing on screen says which story it is', () => both(go => {
    const redux = two(0), nameless = { redux, video: {} };
    for (const options of [{}, { follow: true }]) {
        assert.equal(go('/stories/anna.rossi/', nameless, options).reason, 'which');
        assert.equal(go('/stories/anna.rossi/' + B + '/', nameless, options).reason, 'which', 'the address and the store disagree');
        assert.deepEqual(brief(go('/stories/anna.rossi/' + A + '/', nameless, options)), [true, A, undefined]);
        assert.deepEqual(brief(go('/stories/anna.rossi/' + B + '/', { video: {} }, options)), [true, B, undefined], 'only the address speaks');
    }
    assert.deepEqual(brief(go('/stories/anna.rossi/' + B + '/', nameless, { want: B })), [true, B, undefined], 'asked for by the person');
}));

test('relay: without names, the file on screen says which story it is', () => both(go => {
    const list = [{ pk: A, owner: ANNA }, { pk: B, owner: ANNA, more: PHOTO }];
    const shown = src => [part({ environment: environment(records(list)) }, box('SECTION', [0, 0, 1440, 915], {}, media('IMG', [0, 0, 1440, 915], src)))];
    const got = read('/stories/anna.rossi/', shown(jpg(B).replace('6A000000', '6B111111')));
    assert.deepEqual([got.id, got.report.front], [B, 'file']);
    assert.equal(read('/stories/anna.rossi/', shown(jpg('unknown'))).reason, 'which');
    const unread = { scripts: ['"video_versions"' + ' '.repeat(5000001)] };
    assert.equal(read('/stories/anna.rossi/', shown(jpg(B)), {}, unread).reason, 'partial', 'another copy can be in the part that was not read');
    list.push({ pk: C, owner: ANNA });
    const same = records(list);
    same['XDTMediaDict:' + C + ':c0'].url = jpg(B);
    assert.equal(read('/stories/anna.rossi/', [part({ environment: environment(same) }, media('IMG', FULL, jpg(B)))]).reason, 'which', 'two records with one file');
    assert.deepEqual(brief(go('/stories/anna.rossi/', { video: { implementations: [{ data: { hdSrc: mp4(B + '-hd') } }] } })), [true, B, B]);
}));

test('relay: a player on another story than the address', () => both(go => {
    const path = '/stories/anna.rossi/' + B + '/';
    assert.deepEqual(brief(go(path, { video: player(A) })), [false, 'other', A]);
    assert.deepEqual(brief(go(path, { video: player(A) }, { follow: true })), [true, A, A]);
    assert.deepEqual(brief(go(path, { video: player(A) }, { want: B })), [true, B, A]);
    assert.deepEqual(brief(go(path, { video: player('1234567') })), [true, B, undefined], 'a number the page does not know proves nothing');
    assert.deepEqual(brief(go(path, { video: player(C) })), [false, 'owner', C]);
    assert.deepEqual(brief(go(path, { video: player(C) }, { follow: true })), [false, 'owner', C], 'follow never changes person');
}));

test('relay: the record of the story on screen has no files, and the address names the one before', () => both(go => {
    // The player still has its files. Its number is good, because a record has it too.
    const list = [LIST[0], { pk: B, owner: ANNA, more: { video_versions: null } }];
    let got = go(STORY, { list, video: player(B) });
    assert.deepEqual(brief(got), [false, 'other', B]);
    got = go(STORY, { list, video: player(B) }, { follow: true });
    assert.deepEqual([got.id, got.source, got.item.video_versions[0].url], [B, 'player', mp4('hd-' + B)]);
    assert.deepEqual(brief(go(STORY, { list, video: player(B, { implementations: [] }) }, { follow: true })), [false, 'files', B]);
}));

test('relay: story of another person, ad, reshared post', () => both(go => {
    assert.equal(go('/stories/anna.rossi/' + C + '/', { video: player(C) }).reason, 'owner');
    assert.equal(go('/stories/anna.rossi/' + C + '/', { video: {} }).reason, 'owner');
    assert.equal(go('/stories/anna.rossi/' + AD + '/', { list: [{ pk: AD, owner: ANNA, more: { product_type: 'ad' } }], video: player(AD) }).reason, 'ad');
    assert.equal(go('/stories/anna.rossi/' + A + '/', { list: [{ pk: A, owner: ANNA, more: { product_type: 'feed' } }], video: player(A) }).ok, true);
}));

test('relay: a highlight, checked against the reel that lists the story', () => both(go => {
    const extra = { 'XDTReelDict:highlight:179': { __id: 'x', __typename: 'XDTReelDict', id: 'highlight:179', reel_type: 'highlight_reel', user: { __ref: 'client:reel:user' }, items: { __refs: ['XDTMediaDict:' + B] } } };
    const got = go('/stories/highlights/179/', { extra, video: player(B) });
    assert.deepEqual([got.kind, got.id], ['highlight', B]);
    assert.equal(go('/stories/highlights/180/', { extra, video: player(B) }).reason, 'other');
    assert.equal(go('/stories/highlights/179/', { video: {} }).reason, 'which');
}));

test('relay: an item without user and without owner takes both from the reel that lists it', () => both(go => {
    const list = [{ pk: A, owner: ANNA, more: { user: undefined, id: A } }];
    const extra = { 'client:reel': { __typename: 'XDTReelDict', id: ANNA, reel_type: 'user_reel', user: { __ref: 'client:reel:user' }, items: { __refs: ['XDTMediaDict:' + A] } } };
    assert.deepEqual(go(STORY, { list, extra, video: player(A) }).item.user, { pk: ANNA, username: 'anna.rossi', is_private: false });
    assert.equal(go('/stories/bea/' + A + '/', { list, extra, video: player(A) }).reason, 'owner');
    assert.equal(go(STORY, { list, video: player(A) }).item.user, undefined, 'nobody is guessed');
}));

test('relay: the page under the viewer does not count', () => both((go, layout) => {
    const behind = [part({ post: post(A, ANNA, { productType: 'feed' }) }, media('VIDEO', [0, 0].concat(LAYOUTS[layout].size)))];
    assert.deepEqual(brief(go('/stories/anna.rossi/' + B + '/', { behind, video: player(B) })), [true, B, B]);
    assert.equal(go('/stories/anna.rossi/', { behind, video: {} }).reason, 'which');
}));

test('relay: hidden, transparent and side pictures do not count', () => {
    for (const css of [{ visibility: 'hidden' }, { opacity: '0' }]) {
        const page = [part({ environment: environment(records(LIST)) }, box('SECTION', FULL, {},
            part(player(A), box('VIDEO', FULL, { css: Object.assign({ pointerEvents: 'none' }, css), attrs: { src: 'blob:x' } })),
            part(player(B), media('VIDEO', FULL))))];
        assert.deepEqual(brief(read('/stories/anna.rossi/', page)), [true, B, B]);
    }
});

/* ---------- reels and posts ---------- */

const CODE = 'DTwanted111', SLIDES = 'DTslides111';
const number = code => { let n = 0n; for (const c of code) n = n * 64n + BigInt('ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_'.indexOf(c)); return String(n); };

function carousel(at, options, change, left = 0, more) {
    const r = records([{ pk: number(SLIDES), owner: ANNA, code: SLIDES, more: { media_type: 8, product_type: 'carousel_container', video_versions: null, carousel_media_count: 3 } },
        { pk: A, owner: ANNA, more: PHOTO }, { pk: B, owner: ANNA }, { pk: C, owner: ANNA, more: PHOTO }]);
    const m = r['XDTMediaDict:' + number(SLIDES)];
    m['carousel_media(first:20)'] = { __refs: [A, B, C].map(pk => 'XDTMediaDict:' + pk) };
    if (change) change(m, r);
    // Slides lie side by side in a strip and the frame hides the others.
    const slide = (tag, i, src) => media(tag, [left + (i - at) * 412, 100, 412, 515], src);
    const page = [part({ value: { environment: environment(r) } }, box('MAIN', FULL, {}, box('DIV', [left, 100, 412, 515], { css: { overflowX: 'hidden', overflowY: 'hidden' } },
        slide('IMG', 0, jpg(A)), part({ videoFBID: B }, slide('VIDEO', 1)), slide('IMG', 2, jpg(C)))))];
    return options === undefined ? page : read(options.path || '/p/' + SLIDES + '/', page, options, more);
}

test('carousel: every slide in order, and the one on screen', () => {
    for (let i = 0; i < 3; i++) {
        const got = carousel(i, {});
        assert.deepEqual([got.ok, got.kind, got.id, got.slide, got.visible, got.report.slide], [true, 'post', number(SLIDES), i, [A, B, C][i], 'screen']);
        assert.deepEqual(got.item.carousel_media.map(c => [c.pk, c.media_type]), [[A, 1], [B, 2], [C, 1]]);
        assert.equal(got.item.carousel_media_count, 3);
    }
    for (let i = 0; i < 3; i++) assert.equal(carousel(i, {}, null, 514, { size: [1440, 900] }).slide, i, 'the slides beside it are hidden by the frame');
    assert.equal(carousel(0.5, { path: '/p/' + SLIDES + '/?img_index=3' }).slide, 2, 'between two slides the address decides');
    assert.equal(carousel(0.5, {}).slide, undefined);
    assert.equal(carousel(0.5, { path: '/p/' + SLIDES + '/?img_index=9' }).slide, undefined);
});

test('carousel: whole, or refused; a slide without files keeps its place', () => {
    assert.equal(carousel(0, {}, m => { m.carousel_media_count = 4; }).reason, 'files', 'the count says that one slide is missing');
    assert.equal(carousel(0, {}, (m, r) => { delete r['XDTMediaDict:' + B]; delete m.carousel_media_count; }).reason, 'files', 'a record is gone');
    const got = carousel(0, {}, (m, r) => { delete r['XDTMediaDict:' + C].image_versions2; });
    assert.equal(got.ok, true);
    assert.deepEqual(got.item.carousel_media.map(c => [c.pk, !!(c.image_versions2 || c.video_versions)]), [[A, true], [B, true], [C, false]]);
});

test('carousel: the renamed copy of the mobile page', () => {
    const slide = (id, more) => Object.assign(photo(id, ANNA), { ownerId: undefined, code: undefined }, more);
    const go = slides => read('/p/' + SLIDES + '/', [part({ post: photo(number(SLIDES), ANNA, { code: SLIDES, productType: 'feed', isSidecar: true, sidecarChildren: slides }) }, media('IMG', FULL, jpg(C)))]);
    const got = go([slide(B), slide(C)]);
    assert.deepEqual([got.item.media_type, got.item.carousel_media.map(c => c.pk), got.slide], [8, [B, C], 1]);
    assert.equal(go([slide(B), null]).reason, 'files');
});

test('reel: the address is one behind or ahead while the reels scroll', () => {
    const r = [{ pk: number(CODE), owner: ANNA, code: CODE, more: { product_type: 'clips' } }, { pk: B, owner: BEA, code: 'DTnextreel1', more: { product_type: 'clips' } }];
    const go = (id, options, path, more) => read(path || '/reels/' + CODE + '/', [part({ environment: environment(records(r)) }, part(player(id, more), media('VIDEO', FULL)))], options);
    assert.deepEqual(brief(go(number(CODE))), [true, number(CODE), number(CODE)]);
    assert.equal(go(number(CODE)).kind, 'reel');
    assert.deepEqual(brief(go(B)), [false, 'other', B]);
    assert.deepEqual(brief(go(B, { follow: true })), [true, B, B]);
    assert.deepEqual(brief(go(B, { want: CODE })), [true, number(CODE), B], 'the link the person opened');
    assert.deepEqual(brief(go(B, { want: number(CODE) })), [true, number(CODE), B]);
    assert.deepEqual(brief(go(B, {}, '/p/' + CODE + '/')), [true, number(CODE), B], 'under a post there are only suggestions');
    assert.deepEqual(brief(go(B, { want: 'DTmissing11' })), [false, 'absent', B]);
    // The one on screen has no files here: the app asks for it, not for the one of the address or a picture nearby.
    r[1].more = { video_versions: null };
    assert.deepEqual(brief(go(B, { follow: true }, '', { implementations: [] })), [false, 'files', B]);
    const side = [part({ environment: environment(records(r)) }, part(viewed(B, BEA), media('IMG', FULL)))];
    assert.deepEqual(brief(read('/reels/DTmissing11/', side, { follow: true })), [false, 'absent', undefined]);
});

test('post: a neighbour in the feed is never taken, in either spelling', () => {
    const near = post(B, ANNA, { code: 'DTneighbour', productType: 'feed' }), mine = photo(number(CODE), ANNA, { code: CODE, productType: 'feed' });
    let page = [part({ post: near }, part({ post: mine }, media('IMG', FULL, jpg(A))))];
    let got = read('/p/' + CODE + '/', page);
    assert.deepEqual([got.source, got.id, got.item.media_type], ['viewer', number(CODE), 1]);
    assert.equal(read('/p/DTsomething/', page).reason, 'absent');
    page = [part({ media: raw(B, { code: 'DTneighbour' }) }, part({ media: raw(A, { code: CODE }) }, media('VIDEO', FULL)))];
    got = read('/p/' + CODE + '/', page);
    assert.deepEqual([got.source, got.id], ['props', A]);
    assert.equal(read('/p/DTsomething/', page).reason, 'absent');
});

test('post: the longer code of a private account is the same post', () => {
    const page = [part({ environment: environment(records([{ pk: number(CODE), owner: ANNA, code: CODE + 'AbCdEfGhIjKlMnOpQrStUvWxYz01' }])) }, media('VIDEO', FULL))];
    assert.equal(read('/p/' + CODE + 'AbCdEfGhIjKlMnOpQrStUvWxYz01/', page).id, number(CODE));
});

/* ---------- the JSON sent with the page ---------- */

const wrap = data => ({
    require: [['ScheduledServerJS', 'handle', null, [{ __bbox: { require: [['RelayPrefetchedStreamCache', 'next', [],
        ['adp_XQueryRelayPreloader_0', { __bbox: { complete: true, result: { data }, sequence_number: 0 } }]]] } }]]]
});
const raw = (pk, more) => Object.assign({
    pk, id: pk + '_' + ANNA, media_type: 2, taken_at: 1798590000, original_width: 720, original_height: 1280, has_audio: true,
    user: { pk: ANNA, id: ANNA, username: null, is_private: false }, image_versions2: { candidates: [{ url: jpg(pk), width: 720, height: 1280 }] },
    video_versions: [{ type: 101, url: mp4(pk) }], video_dash_manifest: null, product_type: 'story'
}, more);
const owner = { pk: ANNA, username: 'anna.rossi', is_private: false };
const standalone = items => wrap({ xdt_api__v1__feed__reels_media: { reels_media: [{ id: ANNA, user: owner, items }] } });
const gallery = items => wrap({ xdt_api__v1__feed__reels_media__connection: { edges: [
    { node: { id: BEA, user: { pk: BEA, username: 'bea' }, items: [raw(C, { id: C + '_' + BEA, user: { pk: BEA, username: null } })] } },
    { node: { id: ANNA, user: owner, items } }] } });
const sent = (path, scripts, options, page) => read(path, page || [box('MAIN', FULL)], options, { scripts });

test('embedded: standalone and connection, name taken from the reel', () => {
    for (const build of [standalone, gallery]) for (const change of [{}, { user: undefined }, { user: { pk: ANNA } }, { pk: undefined }, { user: undefined, id: A }]) {
        const got = sent(STORY, [build([raw(B), raw(A, change)])]);
        assert.equal(got.ok, true, JSON.stringify([change, got.reason]));
        assert.deepEqual([got.source, got.id, got.item.video_versions[0].width], ['embedded', A, undefined]);
        assert.deepEqual(got.item.user, { pk: ANNA, username: 'anna.rossi', is_private: false });
    }
});

test('embedded: private if any copy says so', () => {
    const got = sent(STORY, [wrap({ list: [standalone([raw(A)]), { user: { pk: ANNA, username: 'anna.rossi', is_private: true } }] })]);
    assert.equal(got.item.user.is_private, true);
});

test('embedded: a public reel, sizes missing on the videos', () => {
    const inside = raw(A, { id: '999999999999999999999999999', code: CODE, product_type: 'clips', user: owner,
        video_versions: [{ type: 101, url: mp4('r') }, { type: 102, url: mp4('r') }],
        clips_metadata: { music_info: { music_consumption_info: { should_mute_audio: true } }, original_sound_info: null } });
    const got = sent('/reel/' + CODE + '/', [wrap({ xig_polaris_media: { __typename: 'XIGPolarisVideoMedia', pk: A, code: CODE, if_not_gated_logged_out: inside } })]);
    assert.deepEqual([got.ok, got.kind, got.item.id, got.item.has_music], [true, 'reel', A, true]);
    assert.deepEqual(got.item.clips_music_attribution_info, { should_mute_audio: true });
});

test('embedded: after moving inside the site it is about somebody else', () => {
    const old = [standalone([raw(A), raw(B)])];
    assert.equal(sent('/stories/bea/' + C + '/', old, {}, mobile({}, null, null)).reason, 'absent');
    assert.equal(sent('/stories/bea/' + A + '/', old).reason, 'owner');
    assert.equal(sent('/stories/bea/', old).reason, 'which');
    assert.equal(sent('/stories/bea/', old, { want: A, user: 'anna.rossi' }).id, A);
});

test('embedded: cut or broken JSON, and an id that lost digits', () => {
    const whole = JSON.stringify(standalone([raw(A)]));
    const broken = sent(STORY, [whole.slice(0, -40)]);
    assert.deepEqual([broken.reason, broken.report.broken], ['absent', 1]);
    const rounded = whole.replace('"pk":"' + A + '"', '"pk":' + A);
    assert.equal(sent(STORY, [rounded]).id, A, 'the double id is still exact');
    assert.equal(sent(STORY, [rounded.replace('"id":"' + A + '_' + ANNA + '",', '')]).ok, false);
    for (const pk of [A, C]) assert.equal(sent('/stories/anna.rossi/' + pk + '/', [standalone([raw(A, { id: C + '_' + ANNA })])]).ok, false, 'two numbers in one record');
});

test('people: the global id of a record is not the number of the person', () => {
    // Seen on public pages: pk 787132 and id 17841400573960012 are one person, and some records have only the second.
    const GLOBAL = '17841400573960012', name = { __typename: 'User', id: GLOBAL, username: 'anna.rossi' };
    const items = records([{ pk: A, owner: ANNA, code: CODE }]);
    delete items['client:reel:user'];
    const page = [part({ environment: environment(Object.assign({ [GLOBAL]: name }, items)) }, box('SECTION', FULL, {}, part(player(A), media('VIDEO', FULL))))];
    let got = read(STORY, page);
    assert.deepEqual(brief(got), [true, A, A], 'its owner is unknown here, not another person');
    assert.deepEqual(got.item.user.pk, ANNA);
    // The same post twice, once with each number.
    items['POLARIS_' + A] = Object.assign({}, items['XDTMediaDict:' + A], { __typename: 'XIGPolarisVideoMedia', id: 'POLARIS_' + A, user: { __ref: GLOBAL } });
    items[GLOBAL] = name;
    got = read('/reel/' + CODE + '/', [part({ environment: environment(items) }, box('MAIN', FULL, {}, media('VIDEO', FULL)))]);
    assert.deepEqual([got.ok, got.id, got.source], [true, A, 'relay']);
});

test('post: a record without its code, or with the short one, gets the code of the address', () => {
    const id = number(CODE), long = CODE + 'abcdefghijklmnopqrstuvwxyz12';
    for (const [path, more] of [['/p/' + CODE + '/', {}], ['/p/' + long + '/', { code: CODE }]]) {
        const got = sent(path, [wrap({ m: raw(id, more), v: 'video_versions ' + CODE })]);
        assert.deepEqual([got.ok, got.id, got.item.code], [true, id, path.split('/')[2]]);
    }
});

test('copies of one item that disagree are refused', () => {
    assert.equal(sent(STORY, [standalone([raw(A)]), standalone([raw(A, PHOTO)])]).reason, 'conflict');
});

test('signed out: the page says so, and only that is read of it', () => {
    const mark = inside => '{"define":[["DTSGInitialData",[],{' + inside + '},258]]}';
    assert.deepEqual([sent(STORY, [mark('')]).reason, sent(STORY, [mark('')]).report.session], ['login', 'out']);
    const signed = sent(STORY, [mark('"token":"NEVER"')]);
    assert.deepEqual([signed.reason, signed.report.session], ['absent', 'in']);
    assert.ok(!JSON.stringify(signed).includes('NEVER'));
    assert.equal(sent('/reel/' + CODE + '/', [mark(''), wrap({ m: raw(A, { code: CODE }) })]).ok, true, 'a public reel needs no session');
});

/* ---------- the player ---------- */

test('signed in after the page was read: a story on screen is not a reason to ask for an account', () => {
    const page = [part({ environment: environment({}) }, box('SECTION', FULL, {}, part(viewed(A, ANNA), media('IMG', FULL))))];
    assert.deepEqual(brief(read(STORY, page, {}, { scripts: [OUT] })), [false, 'absent', A]);
    assert.equal(read(STORY, [part({ environment: environment({}) }, box('SECTION', FULL))], {}, { scripts: [OUT] }).reason, 'login');
    assert.equal(read(STORY, page, {}, { scripts: [IN, OUT] }).report.session, 'in');
});

test('player: its MP4 only when it names this very story', () => {
    const page = id => [part(player(id, { ownerId: ANNA, dashInfo: { video_dash_manifest: '<MPD/>' } }), media('VIDEO', FULL))];
    const got = read(STORY, page(A));
    assert.deepEqual([got.source, got.item.user], ['player', { pk: ANNA }]);
    assert.deepEqual(got.item.video_versions, [{ url: mp4('hd-' + A) }, { url: mp4('sd-' + A) }]);
    assert.equal(read(STORY, page(B)).ok, false);
    assert.equal(read(STORY, page(B), { want: A }).ok, false);
    assert.deepEqual(brief(read('/stories/anna.rossi/', page(B))), [true, B, B]);
});

test('only a blob: nothing is invented', () => {
    const got = read(STORY, [part({ src: 'blob:' + SITE + '/z' }, media('VIDEO', FULL))]);
    assert.deepEqual([got.ok, got.reason, got.item], [false, 'absent', undefined]);
    const bad = standalone([raw(A, { video_versions: [{ url: 'blob:' + SITE + '/z' }, { url: 'https://evil.example/a.mp4' }, { url: 'http://x.cdninstagram.com/a.mp4' }, { url: 'https://cdninstagram.com.evil.example/a.mp4' }] })]);
    assert.equal(sent(STORY, [bad]).reason, 'files');
});

/* ---------- a hostile page ---------- */

test('hostile: getters are never run', () => {
    let ran = 0;
    const trap = target => {
        for (const k of ['pk', 'id', 'post', 'reel', 'store', 'environment', 'video_versions', 'value', 'videoFBID', 'media', 'code'])
            if (!(k in target)) Object.defineProperty(target, k, { enumerable: true, get() { ran++; throw new Error('x'); } });
        return target;
    };
    assert.equal(read(STORY, [part(trap({}), part({ media: trap({ image_versions2: {} }) }, media('VIDEO', FULL)))]).reason, 'absent');
    assert.equal(ran, 0);
});

test('hostile: stores that throw, lie or never end; loops; dead proxies', () => {
    const dead = Proxy.revocable({}, {}), self = { a: {} };
    dead.revoke();
    self.a.b = self;
    for (const props of [
        { store: { getState() { throw new Error('x'); } }, environment: { getStore() { return { getSource: () => null }; } } },
        { environment: { getStore: () => ({ getSource: () => ({ get() { throw new Error('x'); }, getRecordIDs: () => ({ length: 1e9 }) }) }) } },
        { store: { getState: () => ({ stories: { currentReelId: 'x', currentReelItemIndex: { toString() { throw new Error('x'); } }, reels: { get: () => 7 } } }) } },
        { media: dead.proxy }, self
    ]) assert.equal(read(STORY, [part(props, media('VIDEO', FULL))]).ok, false);
    const page = [part({}, media('VIDEO', FULL))], world = open(STORY, page);
    page[0].fiber.return = page[0].fiber;
    assert.equal(run(world).ok, false);
    world.document.querySelectorAll = () => { throw new Error('x'); };
    assert.equal(run(world).reason, 'error');
    const blind = open(STORY, [], { scripts: [standalone([raw(A)])] });
    blind.document.elementsFromPoint = () => { throw new Error('x'); };
    assert.equal(run(blind).id, A, 'without a screen the page still has its data');
});

test('hostile: a changed Object.prototype neither runs nor adds anything', () => {
    const world = open(STORY, mobile(two(0), post(A, ANNA), anna));
    vm.runInContext('var ran = 0; for (const k of ["ok", "reason", "visible", "item", "id", "url", "want", "video_dash_manifest"]) ' +
        'Object.defineProperty(Object.prototype, k, { configurable: true, get() { ran++; return "planted"; }, set() { ran++; } }); Object.prototype.follow = true;', world);
    const text = vm.runInContext('(' + FILE + ')({})', world);
    assert.equal(Object.getOwnPropertyDescriptor(text, 'id').value, A);
    assert.equal(world.ran, 0);
    assert.ok(!Object.keys(text.item).some(k => text.item[k] === 'planted'));
});

test('hostile: huge stores, objects and scripts stay inside the time limit', () => {
    const big = {};
    for (let i = 0; i < 300000; i++) big['k' + i] = { a: { b: { c: i } } };
    const ids = Array.from({ length: 1e6 }, (_, i) => 'r' + i);
    const source = { getRecordIDs: () => ids, get() { for (const end = performance.now() + 0.05; performance.now() < end;); return { pk: '1', image_versions2: {} }; } };
    const world = open(STORY, [part({ environment: { getStore: () => ({ getSource: () => source }) } }, part({ big }, media('VIDEO', FULL)))],
        { scripts: Array.from({ length: 12 }, () => JSON.stringify({ '"video_versions"': A, x: 'y'.repeat(3000000) })) });
    const start = Date.now(), got = run(world);
    assert.equal(got.reason, 'partial', 'it does not claim to have read everything');
    assert.equal(got.report.cut, true);
    assert.ok(Date.now() - start < 3000, 'took ' + (Date.now() - start) + ' ms');
});

test('relay: in an enormous store the newest records are read first', () => {
    const last = records(LIST), names = Array.from({ length: 150000 }, (_, i) => 'r' + i).concat(Object.keys(last)), old = { __typename: 'Old' };
    const source = { getRecordIDs: () => names, get: id => last[id] || old };
    const got = read('/stories/anna.rossi/', [part({ environment: { getStore: () => ({ getSource: () => source }) } }, part(player(B), media('VIDEO', FULL)))]);
    assert.deepEqual(brief(got), [true, B, B]);
    assert.equal(got.item.user.username, 'anna.rossi');
});

test('hostile: thousands of pictures, and the viewer at the end of the page', () => {
    const page = mobile(two(1), post(B, ANNA), anna), feed = Array.from({ length: 3000 }, (_, i) => media('IMG', [0, 2000 + i * 500, 412, 500], jpg('feed' + i)));
    assert.deepEqual(brief(read('/stories/anna.rossi/', feed.concat(page))), [true, B, B]);
    const last = part({ environment: environment(records(LIST)) }, part(viewed(B, ANNA), media('IMG', FULL)));
    assert.deepEqual(brief(read('/stories/anna.rossi/', feed.concat(last))), [true, B, B]);
});

test('the answer stays small and holds only the named fields', () => {
    const long = '<MPD>' + '<'.repeat(100000) + '</MPD>';
    const slides = Array.from({ length: 20 }, (_, i) => raw(String(4000000000000000000n + BigInt(i)), { id: undefined, video_dash_manifest: long, secret: 'no' }));
    const got = sent('/p/' + CODE + '/', [wrap({ m: raw(A, { code: CODE, media_type: 8, video_versions: null, carousel_media: slides, viewer: { token: 'no' }, user: owner }) })]);
    assert.equal(got.ok, true);
    assert.equal(got.item.carousel_media.length, 20);
    const text = JSON.stringify(got);
    assert.ok(text.length < 900000);
    assert.equal(got.item.carousel_media[0].video_dash_manifest, undefined, 'the manifests give way to the files');
    assert.equal(got.item.carousel_media[0].video_versions.length, 1);
    assert.ok(!/secret|token|viewer_/.test(text));
    const cut = sent(STORY, [standalone([raw(A, { video_dash_manifest: '<MPD>' + 'x'.repeat(500000) })])]);
    assert.equal(cut.item.video_dash_manifest, undefined, 'a manifest over the limit is dropped, never cut');
});

/* ---------- the address ---------- */

test('only stories, reels and posts of instagram.com, and pages that ask for something', () => {
    for (const bad of ['http://www.instagram.com/p/DTabc12345/', 'https://www.instagram.com.evil.example/p/DTabc12345/', 'https://instagram.evil/p/DTabc12345/',
        SITE + '/', SITE + '/reels/', SITE + '/reels/audio/123456/', SITE + '/anna.rossi/', SITE + '/stories/highlights/', 'https://www.instagram.com:8443/p/DTabc12345/'])
        assert.equal(read(bad, []).reason, 'address', bad);
    for (const path of ['/accounts/login/?next=%2Fstories%2Fanna%2F1%2F', '/accounts/onetap/']) assert.equal(read(path, [], { want: A }).reason, 'login');
    for (const path of ['/challenge/action/x/', '/auth_platform/?x=1', '/accounts/suspended/']) assert.equal(read(path, [], { want: A }).reason, 'check');
    for (const path of ['/anna.rossi/reel/' + CODE + '/?igsh=x', '/reel/' + CODE, '/tv/' + CODE + '/', '/p/' + CODE + '/'])
        assert.equal(sent(path, [wrap({ m: raw(A, { code: CODE }) })]).id, A, path);
    assert.equal(sent('/stories/Anna.Rossi/' + A, [standalone([raw(A)])]).id, A);
});

/* ---------- the one request ---------- */

const reply = (body, more) => Object.assign({ type: 'basic', status: 200, headers: { get: () => null }, text: async () => typeof body === 'string' ? body : JSON.stringify(body) }, more);
const OUT = '{"define":[["DTSGInitialData",[],{},258]]}', IN = '{"define":[["DTSGInitialData",[],{"token":"NEVER"},258]]}';

/** Starts, polls until there is an answer, and checks that nothing is left behind. */
async function ask(answer, options, more) {
    const calls = [], world = open((more || {}).path || STORY, [], Object.assign({ fetch: async (url, init) => { calls.push([url, init]); if (answer instanceof Error) throw answer; return answer; } }, more));
    const before = Object.getOwnPropertyNames(world.window).sort().join();
    let got = run(world, Object.assign({ do: 'ask', id: A, user: 'anna.rossi' }, options));
    const key = got.key;
    if (got.reason === 'pending') {
        assert.match(key, /^_[0-9a-f]{32}$/);
        assert.ok(!Object.keys(world.window).includes(key), 'not listed among the names of the page');
    }
    for (let i = 0; got.reason === 'pending' && i < 100; i++) {
        await new Promise(resolve => setTimeout(resolve, 2));
        got = run(world, { do: 'poll', key });
    }
    assert.equal(Object.getOwnPropertyNames(world.window).sort().join(), before, 'nothing is left on the window');
    if (key) assert.equal(run(world, { do: 'poll', key }).reason, 'gone', 'the answer is given once');
    assert.ok(calls.length <= 1, 'never repeated');
    return Object.assign(got, { calls });
}

test('ask: exactly one GET to www.instagram.com, checked like the rest', async () => {
    const got = await ask(reply({ status: 'ok', items: [raw(A, { user: owner })] }));
    assert.deepEqual([got.ok, got.id, got.source, got.item.user.username], [true, A, 'request', 'anna.rossi']);
    assert.equal(got.calls.length, 1);
    const [url, init] = got.calls[0];
    assert.equal(url, SITE + '/api/v1/media/' + A + '/info/');
    assert.deepEqual([init.method, init.mode, init.credentials, init.redirect, init.cache], ['GET', 'same-origin', 'same-origin', 'manual', 'no-store']);
    assert.deepEqual(Object.assign({}, init.headers), { 'X-IG-App-ID': '1217981644879628', 'X-Requested-With': 'XMLHttpRequest' });
    const wide = await ask(reply({}), {}, { agent: 'Windows NT 10.0' }), own = await ask(reply({}), {}, { inline: ['{"X-IG-App-ID":"123456789012345"}'] });
    assert.deepEqual([wide, own].map(r => r.calls[0][1].headers['X-IG-App-ID']), ['936619743392459', '123456789012345']);
    const post = await ask(reply({ status: 'ok', items: [raw(number(CODE), { user: owner, code: CODE })] }), { id: CODE });
    assert.deepEqual([got.kind, post.id, post.kind], ['story', number(CODE), 'reel']);
    const lit = { path: '/stories/highlights/179/' }, whole = () => reply({ status: 'ok', items: [raw(A, { user: owner })] });
    assert.equal((await ask(whole(), { user: undefined }, lit)).kind, 'highlight');
    assert.equal((await ask(whole(), {}, lit)).kind, 'story', 'the link named a person');
    // The page can be anywhere by now.
    assert.equal((await ask(whole(), {}, { path: '/p/' + CODE + '/' })).kind, 'story');
    assert.equal((await ask(whole(), { user: undefined }, { path: '/anna.rossi/' })).kind, 'highlight');
    const nameless = await ask(reply({ status: 'ok', items: [raw(number(CODE), { user: owner })] }), { id: CODE }, { path: '/p/' + CODE + '/' });
    assert.deepEqual([nameless.kind, nameless.item.code], ['post', CODE]);
});

test('ask: login, rate limit, security check, refusal and absence are told apart by the body', async () => {
    const reason = async (body, status, more, options) => { const r = await ask(body instanceof Error ? body : reply(body, Object.assign({ status: status || 200 }, more)), options, { scripts: [more && more.out ? OUT : IN] }); return r.reason; };
    const wait = { message: 'Please wait a few minutes before you try again.', require_login: true, status: 'fail' };
    assert.equal(await reason(wait, 401, { out: true }), 'login', 'signed out it is only the way to ask for an account');
    assert.equal(await reason(wait, 401), 'later');
    assert.equal((await ask(reply(wait, { status: 401 }))).reason, 'later', 'a page that does not say: a limit is always respected');
    assert.equal(await reason({ message: 'login_required', status: 'fail' }, 403), 'login');
    assert.equal(await reason({ message: 'login_required', status: 'fail' }), 'login', 'also with 200');
    assert.equal(await reason('', 401), 'login');
    assert.equal(await reason({ message: 'feedback_required', spam: true, status: 'fail' }, 400), 'later');
    assert.equal(await reason({ errors: [{ message: 'Rate limit exceeded', code: 1675004 }] }), 'later');
    assert.equal(await reason('', 429), 'later');
    assert.equal(await reason({ message: 'checkpoint_required', checkpoint_url: 'https://i.instagram.com/challenge/x', status: 'fail' }, 400), 'check');
    assert.equal(await reason({ message: 'challenge_required', status: 'fail' }), 'check');
    assert.equal(await reason({ message: 'Media not found or unavailable', status: 'fail' }, 400), 'absent');
    assert.equal(await reason({ status: 'ok', items: [] }), 'absent');
    assert.equal(await reason('{}', 404), 'absent');
    assert.equal(await reason('<!doctype html><title>Instagram</title>'), 'refused');
    assert.equal(await reason({ status: 'fail' }), 'refused');
    assert.equal(await reason({ status: 'ok', items: [raw(B)] }), 'refused', 'another story');
    assert.equal(await reason({ status: 'ok', items: [{ code: CODE, media_type: 1 }] }, 200, {}, { id: CODE }), 'refused', 'no number');
    assert.equal(await reason('Oops', 500), 'refused');
    assert.equal(await reason({ message: 'Service unavailable', status: 'fail' }, 503), 'refused');
    assert.equal(await reason('', 0, { type: 'opaqueredirect' }), 'refused', 'a redirect is never followed');
    assert.equal(await reason('', 0, { type: 'opaqueredirect', out: true }), 'login');
    assert.equal(await reason({ status: 'ok', items: [raw(A, { user: { pk: BEA, username: 'bea' }, id: A + '_' + BEA })] }), 'owner');
    assert.equal(await reason({ status: 'ok', items: [raw(A, { video_versions: null })] }), 'files');
    assert.equal(await reason('x'.repeat(3000001)), 'size');
    assert.equal(await reason(new TypeError('Failed to fetch')), 'network');
});

test('ask: refused before any request on another host or without a number', async () => {
    for (const [id, path] of [['x', STORY], ['', STORY], [A, 'https://m.instagram.com' + STORY], [A, 'https://evil.example/']]) {
        const world = open(path, [], { fetch: () => assert.fail('no request') });
        assert.equal(run(world, { do: 'ask', id }).reason, 'address');
    }
    assert.equal(run(open(STORY, []), { do: 'poll', key: 'document' }).reason, 'gone');
    assert.equal(run(open(STORY, []), { do: 'poll', key: '_' + '0'.repeat(32) }).reason, 'gone');
});

test('ask: stop cancels the request and leaves nothing', async () => {
    let aborted = false;
    const world = open(STORY, [], { fetch: (url, init) => new Promise((resolve, reject) => init.signal.addEventListener('abort', () => { aborted = true; reject(new Error('aborted')); })) });
    const { key } = run(world, { do: 'ask', id: A });
    assert.equal(run(world, { do: 'poll', key }).reason, 'pending');
    assert.equal(run(world, { do: 'stop', key }).reason, 'gone');
    assert.equal(aborted, true);
    assert.equal(run(world, { do: 'poll', key }).reason, 'gone');
});

/* ---------- what must never happen ---------- */

test('the report holds no names, numbers of items, addresses or tokens', async () => {
    const reports = [read('/stories/anna.rossi/', mobile(two(1), post(B, ANNA), anna)), carousel(1, {}), sent(STORY, [IN, standalone([raw(A)])]),
        read(STORY, relay('small', { redux: two(0), video: player(B) }), { want: C, user: 'bea' }), await ask(reply({ status: 'ok', items: [raw(A, { user: owner })] }))].map(r => r.report);
    const plain = value => typeof value === 'object' ? Object.values(value).every(plain) : typeof value === 'boolean' || (typeof value === 'number' && value < 1e6) || /^[a-z]{2,10}$/.test(value);
    for (const report of reports) {
        assert.ok(plain(report), JSON.stringify(report));
        assert.doesNotMatch(JSON.stringify(report), /anna|rossi|bea|3798|555000|https?:|SECRET|NEVER/);
    }
});

test('reading changes nothing in the page', () => {
    const world = open('/stories/anna.rossi/', mobile(two(1), post(B, ANNA), anna));
    const names = () => Object.getOwnPropertyNames(world.window).sort().join(), before = names();
    run(world);
    run(world, { follow: true });
    assert.equal(names(), before);
});

test('one place for the network, none for storage and logs, and only what Chromium 83 knows', () => {
    const code = FILE.replace(/\/\*[\s\S]*?\*\/|\/\/.*$/gm, ''), start = code.indexOf('async function send('), end = code.indexOf('function drop(');
    assert.ok(start > 0 && end > start);
    assert.equal(code.match(/fetch\(/g).length, 1);
    assert.ok(code.indexOf('fetch(') > start && code.indexOf('fetch(') < end);
    assert.doesNotMatch(code, /XMLHttpRequest\(|sendBeacon|WebSocket|EventSource|import\(|localStorage|sessionStorage|indexedDB|cookie|console\.|\beval\(|new Function|\.src\s*=|innerHTML|postMessage/);
    assert.doesNotMatch(code, /\?\?=|\|\|=|&&=|\.replaceAll\(|\.at\(|hasOwn\(|structuredClone|AbortSignal\.|checkVisibility|\.findLast|\.toSorted|\.toReversed|\.any\(|WeakRef|#[a-z]+\s*[=(;]|static\s*\{|\d_\d/);
    assert.match(FILE.trim(), /\}\)$/, 'one expression, without a semicolon');
});

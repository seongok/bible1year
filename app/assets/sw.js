// 아이폰·웹 버전 오프라인 지원 (안드로이드 앱에서는 쓰이지 않습니다).
// 로고·아이콘을 바꾸면 CACHE 이름의 숫자를 올려 주세요.
var CACHE = 'bible1year-v2';
var FILES = [
  './',
  './index.html',
  './manifest.webmanifest',
  './logo_mark.png',
  './logo_name.png',
  './logo_full.png',
  './apple-touch-icon.png',
  './icon-192.png',
  './icon-512.png',
  './icon-maskable-512.png'
];
var BASE = self.registration.scope;
var PAGE = new URL('./index.html', BASE).href;
var SAVED = {};
FILES.forEach(function (f) { SAVED[new URL(f, BASE).href] = true; });

self.addEventListener('install', function (e) {
  e.waitUntil(caches.open(CACHE).then(function (c) { return c.addAll(FILES); }).then(function () { return self.skipWaiting(); }));
});

self.addEventListener('activate', function (e) {
  e.waitUntil(caches.keys().then(function (keys) {
    return Promise.all(keys.filter(function (k) { return k !== CACHE; }).map(function (k) { return caches.delete(k); }));
  }).then(function () { return self.clients.claim(); }));
});

self.addEventListener('fetch', function (e) {
  var req = e.request;
  if (req.method !== 'GET') return;
  var url = new URL(req.url);
  if (url.origin !== self.location.origin) return;

  // 화면(index.html): 인터넷이 되면 새로 받아 수정 사항을 바로 반영, 안 되거나 4초 넘게 걸리면 저장본
  if (req.mode === 'navigate') {
    e.respondWith(pageFirstFromNetwork(req));
    return;
  }
  // 저장해 둔 그림·아이콘만 저장본으로 주고, 나머지는 손대지 않습니다.
  var key = url.origin + url.pathname;
  if (!SAVED[key]) return;
  e.respondWith(caches.match(key).then(function (hit) { return hit || fetch(req); }));
});

function pageFirstFromNetwork(req) {
  return new Promise(function (resolve) {
    var done = false;
    function finish(res) { if (!done && res) { done = true; resolve(res); } }
    function saved() { return caches.match(PAGE); }
    var timer = setTimeout(function () { saved().then(finish); }, 4000);
    // 브라우저의 임시 저장본(최대 10분)을 건너뛰고 서버에 새 버전이 있는지 확인
    fetch(req.url, { cache: 'no-cache', credentials: 'same-origin' }).then(function (res) {
      clearTimeout(timer);
      if (res.ok) { var copy = res.clone(); caches.open(CACHE).then(function (c) { c.put(PAGE, copy); }); }
      finish(res);
    }).catch(function () {
      clearTimeout(timer);
      saved().then(function (hit) { finish(hit || Response.error()); });
    });
  });
}

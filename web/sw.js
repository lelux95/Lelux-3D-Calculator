// Tiene l'app disponibile anche senza rete. I dati li gestisce Firestore.
const CACHE = "allenamenti-v3";
const SHELL = ["./", "index.html", "app.js?v=3", "manifest.webmanifest", "icons/icon-192.png", "icons/icon-512.png"];

self.addEventListener("install", (e) => {
  e.waitUntil(caches.open(CACHE).then((c) => c.addAll(SHELL)).then(() => self.skipWaiting()));
});
self.addEventListener("activate", (e) => {
  e.waitUntil(caches.keys().then((keys) => Promise.all(keys.filter((k) => (k.startsWith("allenamenti") || /^magazzino-v[1-5]$/.test(k)) && k !== CACHE).map((k) => caches.delete(k)))).then(() => self.clients.claim()));
});
self.addEventListener("fetch", (e) => {
  const url = new URL(e.request.url);
  if (e.request.method !== "GET") return;
  const sameOrigin = url.origin === self.location.origin;
  const sdk = url.hostname === "www.gstatic.com" && url.pathname.startsWith("/firebasejs/") || /^fonts\.(gstatic|googleapis)\.com$/.test(url.hostname);
  if (!sameOrigin && !sdk) return; // Firestore e login passano direttamente in rete
  if (url.pathname.includes("/__/auth/") || url.pathname.includes("/magazzino/")) return; // pagine di accesso: mai dalla cache
  // Prima la rete (cosi' gli aggiornamenti arrivano subito), poi la copia salvata
  e.respondWith(
    fetch(e.request).then((res) => {
      if (res.ok) { const copy = res.clone(); caches.open(CACHE).then((c) => c.put(e.request, copy)); }
      return res;
    }).catch(() => caches.match(e.request).then((r) => r || caches.match("index.html")))
  );
});

importScripts("https://www.gstatic.com/firebasejs/10.13.2/firebase-app-compat.js");
importScripts("https://www.gstatic.com/firebasejs/10.13.2/firebase-messaging-compat.js");

firebase.initializeApp({
apiKey: "AIzaSyA8SmUZRT4LlXiU4DatFS-lPML1NsXLExg",
authDomain: "brasileirao-da-depressao.firebaseapp.com",
projectId: "brasileirao-da-depressao",
storageBucket: "brasileirao-da-depressao.firebasestorage.app",
messagingSenderId: "737231835324",
appId: "1:737231835324:web:9d3306950e32ad830ac0b9",
measurementId: "G-LMTK3Y1CST"
});

const messaging = firebase.messaging();

messaging.onBackgroundMessage((payload) => {
const notification = payload.notification || {};
const title = notification.title || "Brasileirão da Depressão";
const options = {
body: notification.body || "Você tem um novo aviso.",
icon: "/images/logo-azul.jpeg",
data: payload.data || {},
tag: payload.data && payload.data.tipo
? payload.data.tipo + "-" + (payload.data.rodada || "")
: "brasileirao-aviso"
};

return self.registration.showNotification(title, options);
});

self.addEventListener("notificationclick", (event) => {
event.notification.close();

const targetUrl = new URL("/", self.location.origin).href;

event.waitUntil(
clients.matchAll({ type: "window", includeUncontrolled: true })
.then((windowClients) => {
for (const client of windowClients) {
if (client.url.startsWith(self.location.origin) && "focus" in client) {
return client.focus();
}
}

    return clients.openWindow(targetUrl);
  })

);
});


/* PWA — cache do shell; chamadas externas não são interceptadas. */
const PWA_CACHE_NAME = "brasileirao-pwa-v1";
const PWA_SHELL_URLS = [
    "/",
    "/index.html",
    "/manifest.webmanifest",
    "/images/logo-azul.jpeg"
];

self.addEventListener("install", (event) => {
    event.waitUntil(
        caches.open(PWA_CACHE_NAME)
            .then((cache) => cache.addAll(PWA_SHELL_URLS))
            .then(() => self.skipWaiting())
    );
});

self.addEventListener("activate", (event) => {
    event.waitUntil(
        caches.keys()
            .then((keys) => Promise.all(
                keys.filter((key) => key.startsWith("brasileirao-pwa-") && key !== PWA_CACHE_NAME)
                    .map((key) => caches.delete(key))
            ))
            .then(() => self.clients.claim())
    );
});

self.addEventListener("fetch", (event) => {
    const request = event.request;
    const url = new URL(request.url);
    if (request.method !== "GET" || url.origin !== self.location.origin) return;

    if (request.mode === "navigate") {
        event.respondWith(
            fetch(request).then((response) => {
                if (response && response.ok) {
                    const copy = response.clone();
                    caches.open(PWA_CACHE_NAME).then((cache) => cache.put("/", copy));
                }
                return response;
            }).catch(async () =>
                (await caches.match("/")) ||
                (await caches.match("/index.html")) ||
                Response.error()
            )
        );
        return;
    }

    if (PWA_SHELL_URLS.includes(url.pathname) || url.pathname.startsWith("/images/")) {
        event.respondWith(
            caches.match(request).then((cached) => {
                const network = fetch(request).then((response) => {
                    if (response && response.ok) {
                        const copy = response.clone();
                        caches.open(PWA_CACHE_NAME).then((cache) => cache.put(request, copy));
                    }
                    return response;
                });
                return cached || network;
            })
        );
    }
});

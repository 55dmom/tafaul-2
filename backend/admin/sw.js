// لوحة تفاؤل — service worker (PWA). Shell = cache, then refresh in background (opens instantly).
// /admin/api/* = network only: answers are never stored; the login POST never touches the cache.
const V="tafaul-admin-pwa-v4";const FONTS="tafaul-admin-fonts-v1";
const SHELL=["/admin/","/admin/p51.css?v=3","/admin/p51.js?v=4","/admin/nb.js?v=1","/admin/manifest.webmanifest","/admin/icon-180.png","/admin/icon-192.png","/admin/apple-touch-icon.png","/admin/favicon-32.png"];
self.addEventListener("install",e=>{e.waitUntil(caches.open(V).then(c=>c.addAll(SHELL)).then(()=>self.skipWaiting()));});
self.addEventListener("activate",e=>{e.waitUntil(caches.keys().then(ks=>Promise.all(ks.filter(k=>k!==V&&k!==FONTS).map(k=>caches.delete(k)))).then(()=>self.clients.claim()));});
const OFF=()=>new Response(JSON.stringify({ok:false,error:"offline"}),{status:503,headers:{"Content-Type":"application/json","Cache-Control":"no-store"}});
self.addEventListener("fetch",e=>{const q=e.request;if(q.method!=="GET")return;const u=new URL(q.url);
  if(u.hostname==="fonts.googleapis.com"||u.hostname==="fonts.gstatic.com"){
    e.respondWith(caches.open(FONTS).then(c=>c.match(q).then(hit=>hit||fetch(q).then(r=>{if(r.ok||r.type==="opaque")c.put(q,r.clone());return r;}))));return;}
  if(u.origin!==location.origin||!u.pathname.startsWith("/admin/"))return;
  if(u.pathname.startsWith("/admin/api/")){e.respondWith(fetch(q,{cache:"no-store"}).catch(OFF));return;}
  if(u.pathname==="/admin/sw.js")return;
  const key=q.mode==="navigate"?"/admin/":q;
  e.respondWith(caches.open(V).then(c=>c.match(key).then(hit=>{
    const net=fetch(q).then(r=>{if(r.ok&&r.type==="basic")c.put(key,r.clone());return r;}).catch(()=>hit||Response.error());
    if(hit){e.waitUntil(net);return hit;}return net;})));});

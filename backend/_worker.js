// Tafaul backend + admin API. Cloudflare Worker with D1 binding "DB".
// Privacy: no IP address or personal data is ever written to storage.
const PW_SALT = "CHANGE_ME_ADMIN_PW_SALT_BASE64"; // Set env.ADMIN_PW_SALT in Cloudflare Worker secrets
const PW_HASH = "CHANGE_ME_ADMIN_PW_HASH_BASE64"; // Set env.ADMIN_PW_HASH in Cloudflare Worker secrets
const PW_ITER = 100000;
const SESSION_DAYS = 30;
const LANGS = ["ar","en","zh-Hans","hi","es","fr","bn","pt","ru","id","ur"];
const DEFAULT_DOWNLOAD = "https://tafaul.sites.tab.bot/";
const MAX_PACK_BYTES = 800000;

const SCHEMA = [
 `CREATE TABLE IF NOT EXISTS installs (install_id TEXT PRIMARY KEY, first_seen INTEGER NOT NULL, last_seen INTEGER NOT NULL, app_version TEXT, lang TEXT, platform TEXT, country TEXT)`,
 `CREATE INDEX IF NOT EXISTS idx_installs_last ON installs(last_seen)`,
 `CREATE TABLE IF NOT EXISTS settings (key TEXT PRIMARY KEY, value TEXT)`,
 `CREATE TABLE IF NOT EXISTS messages (id INTEGER PRIMARY KEY AUTOINCREMENT, type TEXT NOT NULL, texts TEXT NOT NULL, starts_at INTEGER, ends_at INTEGER, max_version TEXT, active INTEGER NOT NULL DEFAULT 1, created_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS flags (key TEXT PRIMARY KEY, enabled INTEGER NOT NULL, description TEXT, updated_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS packs (id TEXT PRIMARY KEY, version INTEGER NOT NULL, titles TEXT NOT NULL, body TEXT NOT NULL, sha256 TEXT NOT NULL, size INTEGER NOT NULL, published INTEGER NOT NULL DEFAULT 1, updated_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS sessions (token_hash TEXT PRIMARY KEY, expires INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS rl (bucket TEXT PRIMARY KEY, n INTEGER NOT NULL, expires INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS users (sub TEXT PRIMARY KEY, email TEXT, created_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS user_settings (sub TEXT PRIMARY KEY, data TEXT NOT NULL, updated_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS user_sessions (token_hash TEXT PRIMARY KEY, sub TEXT NOT NULL, expires INTEGER NOT NULL)`,
 `CREATE INDEX IF NOT EXISTS idx_user_sessions_sub ON user_sessions(sub)`,
 `CREATE TABLE IF NOT EXISTS user_notes (sub TEXT PRIMARY KEY, data TEXT NOT NULL, updated_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS chat_threads (device_id TEXT PRIMARY KEY, name TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL, last_type TEXT, last_body TEXT, last_from TEXT, unread_admin INTEGER NOT NULL DEFAULT 0, unread_user INTEGER NOT NULL DEFAULT 0, app_version TEXT, lang TEXT, platform TEXT)`,
 `CREATE INDEX IF NOT EXISTS idx_chat_threads_upd ON chat_threads(updated_at)`,
 `CREATE TABLE IF NOT EXISTS chat_msgs (id INTEGER PRIMARY KEY AUTOINCREMENT, device_id TEXT NOT NULL, sender TEXT NOT NULL, type TEXT, body TEXT NOT NULL, created_at INTEGER NOT NULL)`,
 `CREATE INDEX IF NOT EXISTS idx_chat_msgs_dev ON chat_msgs(device_id, id)`,
 `CREATE TABLE IF NOT EXISTS page_posts (id INTEGER PRIMARY KEY AUTOINCREMENT, body TEXT NOT NULL DEFAULT '', images TEXT NOT NULL DEFAULT '[]', published INTEGER NOT NULL DEFAULT 1, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS act_day (day TEXT NOT NULL, install_id TEXT NOT NULL, opens INTEGER NOT NULL DEFAULT 0, pings INTEGER NOT NULL DEFAULT 0, first_at INTEGER NOT NULL, last_ping INTEGER NOT NULL, is_new INTEGER NOT NULL DEFAULT 0, secs INTEGER NOT NULL DEFAULT 0, sessions INTEGER NOT NULL DEFAULT 0, platform TEXT, PRIMARY KEY(day, install_id))`,
 `CREATE TABLE IF NOT EXISTS act_hour (day TEXT NOT NULL, hour INTEGER NOT NULL, opens INTEGER NOT NULL DEFAULT 0, PRIMARY KEY(day, hour))`,
 `CREATE TABLE IF NOT EXISTS page_images (id TEXT PRIMARY KEY, mime TEXT NOT NULL, data TEXT NOT NULL, w INTEGER, h INTEGER, size INTEGER NOT NULL, created_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS page_likes (post_id INTEGER NOT NULL, device_id TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(post_id, device_id))`,
 `CREATE TABLE IF NOT EXISTS page_users (sub TEXT PRIMARY KEY, uid TEXT NOT NULL UNIQUE, name TEXT, photo TEXT, verified INTEGER NOT NULL DEFAULT 0, blocked INTEGER NOT NULL DEFAULT 0, device_id TEXT, created_at INTEGER NOT NULL, updated_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS page_post_author (post_id INTEGER PRIMARY KEY, sub TEXT NOT NULL)`,
 `CREATE INDEX IF NOT EXISTS idx_page_post_author_sub ON page_post_author(sub)`,
 `CREATE TABLE IF NOT EXISTS page_user_uploads (id TEXT PRIMARY KEY, sub TEXT NOT NULL, created_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS page_reports (id INTEGER PRIMARY KEY AUTOINCREMENT, post_id INTEGER NOT NULL, comment_id INTEGER NOT NULL DEFAULT 0, reporter TEXT NOT NULL, reason TEXT, created_at INTEGER NOT NULL, resolved INTEGER NOT NULL DEFAULT 0, UNIQUE(post_id, comment_id, reporter))`,
 `CREATE TABLE IF NOT EXISTS page_post_log (sub TEXT PRIMARY KEY, last_at INTEGER NOT NULL)`,
 `CREATE TABLE IF NOT EXISTS page_comments (id INTEGER PRIMARY KEY AUTOINCREMENT, post_id INTEGER NOT NULL, sub TEXT, body TEXT NOT NULL, created_at INTEGER NOT NULL)`,
 `CREATE INDEX IF NOT EXISTS idx_page_comments_post ON page_comments(post_id, id)`,
 // v4.8 b36 (additive): terms acceptance, translations cache, verification requests, removal strikes
 `CREATE TABLE IF NOT EXISTS page_terms (sub TEXT PRIMARY KEY, accepted_at INTEGER NOT NULL, version TEXT)`,
 `CREATE TABLE IF NOT EXISTS page_translations (kind TEXT NOT NULL, ref_id INTEGER NOT NULL, lang TEXT NOT NULL, h TEXT NOT NULL, src TEXT, text TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(kind, ref_id, lang))`,
 `CREATE TABLE IF NOT EXISTS page_verify_requests (id INTEGER PRIMARY KEY AUTOINCREMENT, sub TEXT NOT NULL, note TEXT, status TEXT NOT NULL DEFAULT 'pending', tier INTEGER, message TEXT, created_at INTEGER NOT NULL, decided_at INTEGER)`,
 `CREATE UNIQUE INDEX IF NOT EXISTS idx_verify_pending ON page_verify_requests(sub) WHERE status='pending'`,
 `CREATE INDEX IF NOT EXISTS idx_verify_sub ON page_verify_requests(sub, id)`,
 `CREATE TABLE IF NOT EXISTS page_strikes (id INTEGER PRIMARY KEY AUTOINCREMENT, sub TEXT NOT NULL, kind TEXT, created_at INTEGER NOT NULL)`,
 `CREATE INDEX IF NOT EXISTS idx_strikes_sub ON page_strikes(sub)`,
 // v6.3 (Nov 2 2026, compliance): removal log — every admin/auto removal of user content (what, why = report ids, when). Author = salted one-way hash.
 `CREATE TABLE IF NOT EXISTS moderation_log (id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, actor TEXT NOT NULL, action TEXT NOT NULL, kind TEXT NOT NULL, target_id TEXT, author TEXT, report_ids TEXT, reasons TEXT, report_count INTEGER NOT NULL DEFAULT 0, excerpt TEXT, note TEXT, is_test INTEGER NOT NULL DEFAULT 0)`,
 `CREATE INDEX IF NOT EXISTS idx_modlog_at ON moderation_log(at)`,
 `CREATE TABLE IF NOT EXISTS page_attempts (id INTEGER PRIMARY KEY AUTOINCREMENT, at INTEGER NOT NULL, path TEXT, method TEXT, post_id INTEGER, comment_id INTEGER, who TEXT, auth TEXT, ua TEXT, code INTEGER, err TEXT, ms INTEGER)`,
];
let schemaReady = false;
async function ensureSchema(env) {
  if (schemaReady) return;
  await env.DB.batch(SCHEMA.map(s => env.DB.prepare(s)));
  // v4.8 b36 migration (safe, idempotent): page_users.tier (0 none, 1–4); old verified users become tier 1
  try {
    const has = await env.DB.prepare("SELECT COUNT(*) AS n FROM pragma_table_info('page_users') WHERE name='tier'").first();
    if (!has || !has.n) await env.DB.prepare("ALTER TABLE page_users ADD COLUMN tier INTEGER NOT NULL DEFAULT 0").run();
    await env.DB.prepare("UPDATE page_users SET tier=1 WHERE verified=1 AND tier=0").run();
  } catch (e) { return; }   // retry on the next request; nothing else depends on the column until it exists
  // v4.8.1: page_comments.parent_id (reply under a top-level comment; NULL = top-level). Additive, nullable.
  try {
    const hp = await env.DB.prepare("SELECT COUNT(*) AS n FROM pragma_table_info('page_comments') WHERE name='parent_id'").first();
    if (!hp || !hp.n) await env.DB.prepare("ALTER TABLE page_comments ADD COLUMN parent_id INTEGER").run();
  } catch (e) { return; }
  // v4.8 official: page_posts.video (YouTube video id, official posts only; NULL = no video). Additive, nullable.
  try {
    const hv = await env.DB.prepare("SELECT COUNT(*) AS n FROM pragma_table_info('page_posts') WHERE name='video'").first();
    if (!hv || !hv.n) await env.DB.prepare("ALTER TABLE page_posts ADD COLUMN video TEXT").run();
  } catch (e) { return; }
  schemaReady = true;
}

// ---------- helpers ----------
const enc = new TextEncoder();
function b64(buf){ let s=""; const a=new Uint8Array(buf); for (const c of a) s+=String.fromCharCode(c); return btoa(s); }
function unb64(s){ const b=atob(s); const a=new Uint8Array(b.length); for(let i=0;i<b.length;i++) a[i]=b.charCodeAt(i); return a; }
async function sha256hex(bytes){ const h=await crypto.subtle.digest("SHA-256", bytes); return [...new Uint8Array(h)].map(x=>x.toString(16).padStart(2,"0")).join(""); }
function timingEq(a,b){ if(a.length!==b.length) return false; let r=0; for(let i=0;i<a.length;i++) r|=a.charCodeAt(i)^b.charCodeAt(i); return r===0; }
const CORS = {"Access-Control-Allow-Origin":"*","Access-Control-Allow-Methods":"GET,POST,PUT,DELETE,OPTIONS","Access-Control-Allow-Headers":"Content-Type, Authorization","Access-Control-Max-Age":"86400"};
function json(obj, status=200, extra={}) {
  return new Response(JSON.stringify(obj), {status, headers:{"Content-Type":"application/json; charset=utf-8","Cache-Control":"no-store", ...extra}});
}
function api(obj, status=200, extra={}) { return json(obj, status, {...CORS, ...extra}); }
function cmpVer(a,b){ const pa=String(a||"0").split(".").map(n=>parseInt(n,10)||0), pb=String(b||"0").split(".").map(n=>parseInt(n,10)||0); for(let i=0;i<Math.max(pa.length,pb.length);i++){ const d=(pa[i]||0)-(pb[i]||0); if(d) return d>0?1:-1; } return 0; }
const VER_RE=/^\d{1,4}(\.\d{1,4}){0,3}$/;
const UUID_RE=/^[0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12}$/;
const LANG_RE=/^[A-Za-z]{2,3}([-_][A-Za-z0-9]{2,8}){0,2}$/;
function pickLang(map, lang){
  if (!map || typeof map!=="object") return null;
  if (lang && map[lang]) return {lang, v:map[lang]};
  if (lang){ const base=lang.split(/[-_]/)[0].toLowerCase(); for (const k of Object.keys(map)) if (k.split(/[-_]/)[0].toLowerCase()===base && map[k]) return {lang:k, v:map[k]}; }
  if (map.ar) return {lang:"ar", v:map.ar};
  const k=Object.keys(map).find(k=>map[k]); return k?{lang:k,v:map[k]}:null;
}
const iso = ms => ms==null ? null : new Date(ms).toISOString();
async function getSettings(env){ const r=await env.DB.prepare("SELECT key,value FROM settings").all(); const o={}; for(const x of r.results) { try{o[x.key]=JSON.parse(x.value);}catch{o[x.key]=x.value;} } return o; }
async function setSetting(env,k,v){ await env.DB.prepare("INSERT INTO settings(key,value) VALUES(?,?) ON CONFLICT(key) DO UPDATE SET value=excluded.value").bind(k, JSON.stringify(v)).run(); }

// Fixed-window counter in D1 (bucket keys never contain IPs).
async function bump(env, bucket, windowMs, now){
  const exp = now + windowMs;
  const row = await env.DB.prepare("INSERT INTO rl(bucket,n,expires) VALUES(?,1,?) ON CONFLICT(bucket) DO UPDATE SET n = CASE WHEN rl.expires < ? THEN 1 ELSE rl.n+1 END, expires = CASE WHEN rl.expires < ? THEN ? ELSE rl.expires END RETURNING n").bind(bucket, exp, now, now, exp).first();
  return row ? row.n : 1;
}
// In-memory, per-isolate burst limit per client address. Never persisted.
const mem = new Map();
function memLimit(key, max, windowMs, now){
  if (mem.size > 5000) mem.clear();
  const e = mem.get(key);
  if (!e || e.reset < now) { mem.set(key, {n:1, reset: now+windowMs}); return true; }
  e.n++; return e.n <= max;
}

// Country only (ISO 3166 alpha-2) from Cloudflare's edge; the address itself is never read into storage.
function countryOf(req){
  const c = String((req.cf && req.cf.country) || req.headers.get("CF-IPCountry") || "").toUpperCase();
  return (/^[A-Z]{2}$/.test(c) && c!=="XX" && c!=="T1") ? c : null;
}

// ---------- v3.9: options catalog (one list for the admin app and the web panel) + occasion theme modes ----------
const THEME_MODES = ["forced","optional","hidden"];
const THEME_ID_RE = /^[a-z0-9][a-z0-9_.-]{0,63}$/;
const CATALOG = {
  // v4.2: tiles listed in the app's DEFAULT Home order (HOME_TILE_IDS below); icon = the app's SF Symbol, emoji = web panel, color = tile tint
  tiles: [
    ["contact","تواصل معنا","bubble.left.and.bubble.right.fill","💬","green"],
    ["report","التقرير الشهري","chart.bar.fill","📊","teal"],["prayer","مواقيت الصلاة","clock.fill","🕌","indigo"],["adhkar","الأذكار","book.closed.fill","📘","green"],
    ["mushaf","المصحف","book.fill","📖","mushaf"],["story","بطاقة ستوري","sparkles","✨","purple"],["khatma","ختمتي","book.circle.fill","📗","khatma"],["countries","الدول (نسبة المستخدمين)","globe.europe.africa.fill","🌍","blue"],["tasbeeh","المسبحة والاستغفار","circle.hexagongrid.fill","📿","orange"],["zad","زاد اليوم","sun.horizon.fill","🌅","orange"],["asma","أسماء الله الحسنى","circle.dotted","۞","red"],["wird","الورد اليومي","text.book.closed.fill","📗","green"],["hifz","وضع الحفظ","brain","🧠","teal"],["kids","وضع الأطفال","balloon.fill","🎈","pink"],["dal","الدال على الخير","link.circle.fill","🔗","blue"],
    ["qibla","القبلة","location.north.line.fill","🧭","brown"],["quit","الإقلاع","leaf.fill","🍃","mint"],["duas","دعائي","hands.and.sparkles.fill","🤲","cyan"],
    ["habits","عاداتي","checklist","✅","pink"],["daily_goals","هدف اليوم","target","🎯","green"],["gratitude","نِعم اليوم","sparkles","✨","orange"],["calendar","التقويم","calendar","🗓️","teal"],
    ["occasions","المناسبات","calendar.badge.clock","🗓️","orange"],["challenge","تحدي الأسبوع","flag.checkered","🏁","red"],
    ["fasting","الصيام التطوعي","calendar","📅","purple"],["progress","تقدّمي","gauge.with.dots.needle.67percent","📈","blue"],["poems","أبيات الشعر","text.quote","📜","yellow"],
    ["favorites","المفضلة","star.fill","⭐","yellow"],["widget_design","تصميم الويدجت","square.on.square.squareshape.controlhandles","🧩","purple"],
    ["settings","الإعدادات","gearshape.fill","⚙️","gray"],["notes","ملاحظاتي","note.text","📝","orange"]
  ].map(([id,name,icon,emoji,color]) => ({ key: id==="contact" ? "show_contact_tg" : "show_"+id, id, name, icon, emoji, color, default: id!=="notes" && id!=="countries",
       min_app: id==="contact" ? "4.8" : id==="notes" ? "3.9" : id==="countries" ? "4.5" : (["story","calendar"].includes(id) ? "5.3" : ["zad","asma","wird","hifz","kids","dal"].includes(id) ? "5.1" : ["khatma","daily_goals","gratitude"].includes(id) ? "4.1" : "3.7") })),
  cards: [
    ["suggest","شريط الاقتراح"],["prayer_card","بطاقة الصلاة القادمة"],["friday_card","بطاقة يوم الجمعة"],["wird_card","بطاقة الورد اليومي (أندرويد)"],["verse_card","بطاقة العبارة"],["chips","أزرار التصنيفات"],["counter_card","عدّاد المستخدمين (الشارة فوق العنوان)"]
  ].map(([id,name]) => ({ key:"show_"+id, id, name, default:true, min_app: id==="friday_card"||id==="wird_card" ? "5.1" : "3.7" })).concat([
    { key:"show_moon", id:"moon", name:"حالة القمر (صورة القمر أعلى الرئيسية)", default:true, min_app:"3.10" },
    { key:"glass_default", id:"glass", name:"الزجاج الشفاف (افتراضي)", default:false, min_app:"3.10" },
    { key:"app_icon_follows_theme", id:"app_icon", name:"أيقونة التطبيق تتبع الثيم", default:true, min_app:"3.10" }]),
  // b89: the six Home categories — show_cat_<id>=false hides the whole category for everyone (no row = shown)
  categories: [
    ["quran","القرآن والتلاوة"],["prayer_time","الصلاة والوقت"],["adhkar_dua","الأذكار والدعاء"],
    ["habits_progress","عاداتي وتقدّمي"],["content","محتوى وفائدة"],["more","الإعدادات والمزيد"]
  ].map(([id,name]) => ({ key:"show_cat_"+id, id, name, default:true, min_app:"5.3" })),
  // b89: Home additions + Ramadan switches (no row = shown/on)
  extras: [
    { key:"show_search", id:"search", name:"شريط بحث الرئيسية", default:true, min_app:"5.3" },
    { key:"show_recent", id:"recent", name:"قسم آخر أزرار فُتحت", default:true, min_app:"5.3" },
    { key:"show_favorites_section", id:"favorites_section", name:"قسم المفضلة أعلى الرئيسية", default:true, min_app:"5.3" },
    { key:"ramadan_mode_enabled", id:"ramadan_mode", name:"وضع رمضان", default:true, min_app:"5.3" },
    { key:"suhur_enabled", id:"suhur", name:"تنبيه السحور", default:true, min_app:"5.3" },
  ],
  themes: [
    {id:"ramadan", name:"رمضان", palette:"midnight", accent:"gold"},
    {id:"eid-fitr", name:"عيد الفطر", palette:"emerald", accent:"gold"},
    {id:"dhul-hijjah", name:"العشر من ذي الحجة", palette:"desert", accent:"gold"},
    {id:"arafah", name:"يوم عرفة", palette:"desert", accent:"orange"},
    {id:"eid-adha", name:"عيد الأضحى", palette:"steel", accent:"gold"},
    {id:"hijri-new-year", name:"بداية العام الهجري", palette:"ocean", accent:"sky"},
    {id:"ashura", name:"عاشوراء", palette:"violet", accent:"indigo"},
    {id:"white-days", name:"الأيام البيض", palette:"graphite", accent:"sand"},
    {id:"yemen-unity", name:"عيد الوحدة اليمنية (٢٢ مايو)", palette:"yemen", accent:"gold", min_app:"3.10"},
    {id:"yemen-sep26", name:"ثورة ٢٦ سبتمبر", palette:"yemen", accent:"gold", min_app:"3.10"},
    {id:"saudi-national", name:"اليوم الوطني السعودي", palette:"saudi", accent:"emerald", min_app:"3.10"},
  ],
  // v3.10: built-in decoration sets the app carries (a pack theme names one with "decor":{"set":"<id>"})
  decor_sets: [
    {id:"ramadan", name:"فوانيس وهلال", emoji:"🏮"},
    {id:"eid-fitr", name:"زينة وبالونات العيد", emoji:"🎈"},
    {id:"eid-adha", name:"خرفان وزينة الأضحى", emoji:"🐑"},
    {id:"yemen", name:"أعلام اليمن", emoji:"🇾🇪"},
    {id:"saudi-national", name:"نخل وسيفين وزينة خضراء", emoji:"🌴"},
    {id:"dhul-hijjah", name:"نجوم ذهبية", emoji:"✨"},
    {id:"hijri-new-year", name:"هلال ونجمة", emoji:"🌙"},
    {id:"ashura", name:"نجوم فضية", emoji:"⭐"},
    {id:"white-days", name:"البدر", emoji:"🌕"},
  ],
  // v3.10: «نشر محتوى جديد» templates (admin v1.3 and the web panel read these; new templates need no app update)
  templates: [
    {id:"ramadan",name:"رمضان",icon:"moon.stars.fill",palette:"midnight",accent:"gold",ct:"رمضان مبارك 🌙",cb:"تقبّل الله منا ومنكم صالح الأعمال.",ci:"moon.stars.fill",cc:"gold",decor:"ramadan"},
    {id:"eid-fitr",name:"عيد الفطر",icon:"gift.fill",palette:"emerald",accent:"gold",ct:"عيدكم مبارك 🎉",cb:"تقبّل الله منا ومنكم، وكل عام وأنتم بخير.",ci:"gift.fill",cc:"emerald",decor:"eid-fitr"},
    {id:"eid-adha",name:"عيد الأضحى",icon:"gift.fill",palette:"steel",accent:"gold",ct:"عيد أضحى مبارك 🐑",cb:"تقبّل الله منا ومنكم، وكل عام وأنتم بخير.",ci:"gift.fill",cc:"teal",decor:"eid-adha"},
    {id:"national-day",name:"اليوم الوطني",icon:"star.fill",palette:"emerald",accent:"green",ct:"اليوم الوطني 🇸🇦",cb:"كل عام ووطننا بخير.",ci:"star.fill",cc:"green",decor:"saudi-national"},
    {id:"yemen-unity",name:"عيد الوحدة اليمنية",icon:"flag.fill",palette:"yemen",accent:"gold",ct:"عيد الوحدة اليمنية المجيد 🇾🇪",cb:"٢٢ مايو، كل عام واليمن بخير وأمن ووحدة.",ci:"flag.fill",cc:"rose",decor:"yemen",min_app:"3.10"},
    {id:"yemen-sep26",name:"ثورة ٢٦ سبتمبر",icon:"flag.fill",palette:"yemen",accent:"gold",ct:"ذكرى ثورة ٢٦ سبتمبر المجيدة 🇾🇪",cb:"كل عام واليمن بخير، وأهله في أمن وسلام.",ci:"flag.fill",cc:"rose",decor:"yemen",min_app:"3.10"},
  ],
  theme_modes: [{id:"forced", name:"إجباري"},{id:"optional", name:"اختياري"},{id:"hidden", name:"مخفي"}],
};
function cleanThemes(t){
  const out = {};
  if (!t || typeof t !== "object") return out;
  for (const [k,v] of Object.entries(t)) if (THEME_ID_RE.test(k) && THEME_MODES.includes(v) && v !== "hidden") out[k] = v;
  return out;
}
// ---------- v4.2: Home tile order (setting "home_order", set from the admin panels) ----------
const HOME_TILE_IDS = CATALOG.tiles.map(t => t.id);   // the app's default order
// panel PWA (Nov 3): 5.0/5.1 built-in tiles the 5.1 apps place by home_order (both apps filter the list to tiles they have). Kept only when the
// saved order names them — never auto-appended — so a saved order from before stays byte-identical in /v1/config; 4.8 clients ignore them.
const HOME_EXTRA51 = [];   // b89: every built-in tile (incl. story/calendar/zad/asma/wird/hifz/kids/dal) is in CATALOG.tiles now, so home_order covers all 31
function normHomeOrder(list){
  // known ids only (unknown ignored, duplicates dropped); every known id missing from the list is appended in default order
  const out = [];
  if (Array.isArray(list)) for (const x of list) { const id = String(x); if ((HOME_TILE_IDS.includes(id) || HOME_EXTRA51.includes(id)) && !out.includes(id)) out.push(id); }
  // v4.5: a missing id goes right after its default predecessor (so a new tile lands beside its group), else at the end
  HOME_TILE_IDS.forEach((id, i) => { if (out.includes(id)) return; let at = -1; for (let j = i - 1; j >= 0 && at < 0; j--) at = out.indexOf(HOME_TILE_IDS[j]); if (at >= 0) out.splice(at + 1, 0, id); else out.push(id); });
  return out;
}
// ---------- v4.5: iqama offsets (setting "iqama": {"fajr":25,...}; minutes 0–120; a missing prayer = the app's default) ----------
const IQAMA_KEYS = ["fajr","dhuhr","asr","maghrib","isha"];
const IQAMA_DEFAULTS = {fajr:25, dhuhr:20, asr:20, maghrib:10, isha:20};
function cleanIqama(o){
  const out = {};
  if (o && typeof o === "object") for (const k of IQAMA_KEYS) {
    const v = o[k] ?? o["iqama_"+k];
    if (v === null || v === undefined || v === "") continue;
    const n = Number(v);
    if (Number.isInteger(n) && n >= 0 && n <= 120) out[k] = n;
  }
  return out;
}
// ---------- v4.5: public countries share (percentages only; no counts, no per-install data), cached 5 minutes ----------
let COUNTRIES_CACHE = null;
async function countries(req, env, now){
  const addr = req.headers.get("CF-Connecting-IP") || "x";
  if (!memLimit("k:"+addr, 30, 60000, now)) return api({ok:false, error:"rate_limited"}, 429, {"Retry-After":"60"});
  if (!COUNTRIES_CACHE || now - COUNTRIES_CACHE.at > 300000) {
    const r = await env.DB.prepare("SELECT country AS k, COUNT(*) AS n FROM installs WHERE country IS NOT NULL AND length(country)=2 AND country<>'XX' AND country<>'T1' GROUP BY country ORDER BY n DESC").all();
    const rows = r.results || []; const tot = rows.reduce((a,x)=>a+x.n, 0);
    const TOP = 10; const list = [];
    if (tot > 0) {
      for (const x of rows.slice(0, TOP)) list.push({ code: String(x.k).toUpperCase(), pct: Math.round(x.n / tot * 1000) / 10 });
    }
    const rest = rows.slice(TOP).reduce((a,x)=>a+x.n, 0);
    const other_pct = tot > 0 && rest > 0 ? Math.round(rest / tot * 1000) / 10 : 0;
    COUNTRIES_CACHE = { at: now, body: { ok:true, updated_at: iso(now), countries: list, other_pct } };
  }
  return api(COUNTRIES_CACHE.body, 200, {"Cache-Control":"public, max-age=300"});
}
// ---------- public API ----------
// ---------- «نشاط التطبيق»: per-day/per-device aggregate of app opens (from /v1/ping) and usage seconds (from /v1/session). Day = Asia/Riyadh (UTC+3, no DST). Kept 90 days. ----------
const RIY = 3*3600000;
const riyDay = ms => new Date(ms + RIY).toISOString().slice(0,10);
const riyHour = ms => new Date(ms + RIY).getUTCHours();
async function logOpen(env, key, now, ex, platform){
  try {
    const day = riyDay(now);
    const isNew = !ex || (ex.first_seen != null && riyDay(ex.first_seen) === day) ? 1 : 0;
    const row = await env.DB.prepare("SELECT last_ping FROM act_day WHERE day=? AND install_id=?").bind(day, key).first();
    const prev = Math.max(row ? row.last_ping : 0, ex ? (ex.last_seen||0) : 0);
    const counted = (!row && !ex) || (now - prev > 600000) || (!row && prev === 0) ? 1 : 0;
    const stmts = [ env.DB.prepare(`INSERT INTO act_day(day,install_id,opens,pings,first_at,last_ping,is_new,secs,sessions,platform) VALUES(?,?,?,1,?,?,?,0,0,?)
      ON CONFLICT(day,install_id) DO UPDATE SET opens=act_day.opens+?, pings=act_day.pings+1, last_ping=?, platform=COALESCE(excluded.platform, act_day.platform)`)
      .bind(day, key, counted, now, now, isNew, platform, counted, now) ];
    if (counted) stmts.push(env.DB.prepare("INSERT INTO act_hour(day,hour,opens) VALUES(?,?,1) ON CONFLICT(day,hour) DO UPDATE SET opens=act_hour.opens+1").bind(day, riyHour(now)));
    if (Math.random() < 0.01) { const cut = riyDay(now - 90*86400000); stmts.push(env.DB.prepare("DELETE FROM act_day WHERE day<?").bind(cut), env.DB.prepare("DELETE FROM act_hour WHERE day<?").bind(cut)); }
    await env.DB.batch(stmts);
  } catch (e) { /* activity logging must never change the ping's answer */ }
}
async function sessionReport(req, env, now){
  const addr = req.headers.get("CF-Connecting-IP") || "x";
  if (!memLimit("s:"+addr, 30, 60000, now)) return api({ok:false, error:"rate_limited"}, 429, {"Retry-After":"60"});
  const text = await req.text();
  if (text.length > 1024) return api({ok:false,error:"too_large"},413);
  let b; try { b = JSON.parse(text); } catch { return api({ok:false,error:"bad_json"},400); }
  const id = String(b.install_id||"");
  if (!UUID_RE.test(id)) return api({ok:false,error:"bad_install_id"},400);
  let secs = Math.round(Number(b.seconds));
  if (!Number.isFinite(secs) || secs < 1) return api({ok:false,error:"bad_seconds"},400);
  secs = Math.min(secs, 4*3600);
  const key = id.toLowerCase(); const day = riyDay(now);
  const platform = /^[a-z]{2,12}$/.test(String(b.platform||"")) ? String(b.platform) : null;
  await env.DB.prepare(`INSERT INTO act_day(day,install_id,opens,pings,first_at,last_ping,is_new,secs,sessions,platform) VALUES(?,?,0,0,?,?,0,?,1,?)
    ON CONFLICT(day,install_id) DO UPDATE SET secs=MIN(86400, act_day.secs+excluded.secs), sessions=act_day.sessions+1`).bind(day, key, now, now, secs, platform).run();
  return api({ok:true});
}
let pubActCache = null;
async function publicActivity(env, now){
  if (pubActCache && pubActCache.at > now - 300000) return pubActCache.v;
  const today = riyDay(now), d7 = riyDay(now - 6*86400000);
  const [t, w] = await env.DB.batch([
    env.DB.prepare("SELECT COUNT(*) AS active, COALESCE(SUM(secs),0) AS secs FROM act_day WHERE day=?").bind(today),
    env.DB.prepare("SELECT COUNT(DISTINCT install_id) AS active, COALESCE(SUM(secs),0) AS secs FROM act_day WHERE day>=?").bind(d7),
  ]);
  const v = { active_today: t.results[0].active, hours_today: Math.round(t.results[0].secs/360)/10, active_week: w.results[0].active, hours_week: Math.round(w.results[0].secs/360)/10, updated_at: iso(now) };
  pubActCache = { at: now, v }; return v;
}
async function activity(env, now){
  const D = 86400000, today = riyDay(now), d7 = riyDay(now - 6*D), d14 = riyDay(now - 13*D);
  const q = (sql, ...a) => env.DB.prepare(sql).bind(...a);
  const [t, w, days, hT, h7, since, ver] = await env.DB.batch([
    q("SELECT COUNT(*) AS active, COALESCE(SUM(is_new),0) AS new, COALESCE(SUM(opens),0) AS opens, COALESCE(SUM(secs),0) AS secs, COALESCE(SUM(CASE WHEN secs>0 THEN 1 ELSE 0 END),0) AS secs_users FROM act_day WHERE day=?", today),
    q("SELECT COUNT(DISTINCT install_id) AS active, COUNT(DISTINCT CASE WHEN is_new=1 THEN install_id END) AS new, COALESCE(SUM(opens),0) AS opens, COALESCE(SUM(secs),0) AS secs, COUNT(DISTINCT CASE WHEN secs>0 THEN install_id END) AS secs_users FROM act_day WHERE day>=?", d7),
    q("SELECT day, COUNT(*) AS active, COALESCE(SUM(is_new),0) AS new, COALESCE(SUM(opens),0) AS opens, COALESCE(SUM(secs),0) AS secs, COALESCE(SUM(CASE WHEN secs>0 THEN 1 ELSE 0 END),0) AS secs_users FROM act_day WHERE day>=? GROUP BY day ORDER BY day", d14),
    q("SELECT hour, SUM(opens) AS opens FROM act_hour WHERE day=? GROUP BY hour", today),
    q("SELECT hour, SUM(opens) AS opens FROM act_hour WHERE day>=? GROUP BY hour", d7),
    q("SELECT MIN(day) AS d FROM act_day"),
    q("SELECT COUNT(*) AS n FROM act_day WHERE day>=? AND sessions>0", d7),
  ]);
  const fix = r => { const x = r || {}; const a = x.active||0, su = x.secs_users||0; return { active:a, new:x.new||0, returning: Math.max(0, a-(x.new||0)), opens:x.opens||0, secs:x.secs||0, secs_users:su, avg_secs: su ? Math.round((x.secs||0)/su) : null }; };
  const hours = r => { const o = Array(24).fill(0); for (const x of r.results) o[x.hour] = x.opens; return o; };
  const dm = new Map(days.results.map(x => [x.day, x])); const list = [];
  for (let i = 13; i >= 0; i--) { const d = riyDay(now - i*D); list.push({ day: d, ...fix(dm.get(d)) }); }
  return { ok:true, tz:"Asia/Riyadh", today: { day: today, ...fix(t.results[0]) }, week: { from: d7, ...fix(w.results[0]) }, days: list, hours_today: hours(hT), hours_7d: hours(h7), since: since.results[0] ? since.results[0].d : null, session_reports_7d: ver.results[0].n };
}

async function ping(req, env, now){
  const addr = req.headers.get("CF-Connecting-IP") || "x";
  if (!memLimit("p:"+addr, 30, 60000, now)) return api({ok:false, error:"rate_limited"}, 429, {"Retry-After":"60"});
  const text = await req.text();
  if (text.length > 2048) return api({ok:false,error:"too_large"},413);
  let b; try { b = JSON.parse(text); } catch { return api({ok:false,error:"bad_json"},400); }
  const id = String(b.install_id||"");
  if (!UUID_RE.test(id)) return api({ok:false,error:"bad_install_id"},400);
  const ver = VER_RE.test(String(b.app_version||"")) ? String(b.app_version) : null;
  const lang = LANG_RE.test(String(b.lang||"")) ? String(b.lang) : null;
  const platform = /^[a-z]{2,12}$/.test(String(b.platform||"")) ? String(b.platform) : null;
  const cc = countryOf(req);
  const key = id.toLowerCase();
  const ex = await env.DB.prepare("SELECT last_seen, first_seen, app_version, lang FROM installs WHERE install_id=?").bind(key).first();
  await logOpen(env, key, now, ex, platform);   // «نشاط التطبيق»: every ping, throttled ones included
  if (ex) {
    // throttle: one write per install per 10 minutes unless version/lang changed
    if (now - ex.last_seen < 600000 && ex.app_version===ver && ex.lang===lang) return api({ok:true, throttled:true});
    await env.DB.prepare("UPDATE installs SET last_seen=?, app_version=COALESCE(?,app_version), lang=COALESCE(?,lang), platform=COALESCE(?,platform), country=COALESCE(?,country) WHERE install_id=?").bind(now, ver, lang, platform, cc, key).run();
    return api({ok:true});
  }
  // new installs: global cap per minute protects the counter from floods
  const n = await bump(env, "new:"+Math.floor(now/60000), 120000, now);
  if (n > 300) return api({ok:false, error:"rate_limited"}, 429, {"Retry-After":"120"});
  if (Math.random() < 0.02) await env.DB.prepare("DELETE FROM rl WHERE expires<?").bind(now).run();
  await env.DB.prepare("INSERT INTO installs(install_id,first_seen,last_seen,app_version,lang,platform,country) VALUES(?,?,?,?,?,?,?) ON CONFLICT(install_id) DO NOTHING").bind(key, now, now, ver, lang, platform, cc).run();
  return api({ok:true, new:true});
}

// v4.8.1 «الشريط السفلي» + «صفحات» + «تواصل معنا» (settings key app_nav). /v1/config.nav is ABSENT until the owner sets something → apps keep their built-in default.
const NAV_TABS = [
  {id:"home", name:"الرئيسية", icon:"house.fill"}, {id:"pages", name:"صفحات", icon:"photo.on.rectangle.angled"},
  {id:"adhkar", name:"أذكاري", icon:"book.closed.fill"}, {id:"duas", name:"دعائي", icon:"hands.and.sparkles.fill"},
  {id:"settings", name:"الإعدادات", icon:"gearshape.fill"}, {id:"mushaf", name:"المصحف", icon:"book.fill"},
  {id:"prayer", name:"مواقيت الصلاة", icon:"clock.fill"}, {id:"khatma", name:"ختمتي", icon:"book.circle.fill"},
  {id:"tasbeeh", name:"المسبحة والاستغفار", icon:"circle.hexagongrid.fill"}, {id:"qibla", name:"القبلة", icon:"location.north.line.fill"},
  {id:"contact", name:"تواصل معنا", icon:"bubble.left.and.bubble.right.fill"}, {id:"habits", name:"عاداتي", icon:"checklist"},
  {id:"favorites", name:"المفضلة", icon:"star.fill"}, {id:"notes", name:"ملاحظاتي", icon:"note.text"}];
const NAV_TAB_IDS = NAV_TABS.map(t => t.id);
const NAV_DEFAULT = ["pages","adhkar","home","duas","settings"];   // the 4.8 bar, right to left as the app shows it
const NAV_LANGS = ["ar","en","id","es","fr","pt","ru","hi","bn","ur","zh"];
function cleanNav(n){
  const o = {}; if (!n || typeof n !== "object") return o;
  if (Array.isArray(n.tabs)) { const t = []; for (const x of n.tabs) { const id = String(x); if (NAV_TAB_IDS.includes(id) && !t.includes(id)) t.push(id); } if (t.length >= 1 && t.length <= 6) o.tabs = t; }
  if (n.hide_pages === true) o.hide_pages = true;
  if (n.contact_title && typeof n.contact_title === "object") { const ct = {}; for (const l of NAV_LANGS) { const v = clip(n.contact_title[l], 40); if (v) ct[l] = v; } if (Object.keys(ct).length) o.contact_title = ct; }
  return o;
}
function navOut(n, lang){
  const c = cleanNav(n); if (!Object.keys(c).length) return null;
  const out = {};
  if (c.tabs) { let t = c.tabs.slice(); if (c.hide_pages) t = t.filter(x => x !== "pages"); if (!t.length) t = ["home"]; out.tabs = t; }
  if (c.hide_pages) out.hide_pages = true;
  if (c.contact_title) { const p = pickLang(c.contact_title, lang); if (p) out.contact_title = p.v; out.contact_titles = c.contact_title; }
  return out;
}
async function config(req, env, now, url){
  const addr = req.headers.get("CF-Connecting-IP") || "x";
  if (!memLimit("c:"+addr, 60, 60000, now)) return api({ok:false, error:"rate_limited"}, 429, {"Retry-After":"60"});
  const v = VER_RE.test(url.searchParams.get("v")||"") ? url.searchParams.get("v") : null;
  const lang = LANG_RE.test(url.searchParams.get("lang")||"") ? url.searchParams.get("lang") : "ar";
  const s = await getSettings(env);
  const out = { ok:true, server_time: iso(now), show_counter: !!s.show_counter };
  if (out.show_counter) {
    const r = await env.DB.prepare("SELECT COUNT(*) AS n FROM installs").first();
    out.user_count = r.n;
  }
  const msgs = await env.DB.prepare("SELECT * FROM messages WHERE active=1 AND (starts_at IS NULL OR starts_at<=?) AND (ends_at IS NULL OR ends_at>?) ORDER BY id DESC LIMIT 20").bind(now, now).all();
  out.messages = [];
  for (const m of msgs.results) {
    if (m.max_version && v && cmpVer(v, m.max_version) >= 0) continue; // only for app versions below max_version
    let texts={}; try{texts=JSON.parse(m.texts);}catch{}
    const p = pickLang(texts, lang); if (!p) continue;
    out.messages.push({ id: m.id, type: m.type, title: p.v.title||"", body: p.v.body||"", lang: p.lang, starts_at: iso(m.starts_at), ends_at: iso(m.ends_at) });
  }
  const lv = s.latest_version;
  if (lv && lv.version) {
    const note = pickLang(lv.notes||{}, lang);
    out.latest_version = { version: lv.version, min_version: lv.min_version||null, update_note: note?note.v:"", download_url: lv.download_url||DEFAULT_DOWNLOAD, published_at: iso(lv.updated_at) };
    if (v) { out.latest_version.update_available = cmpVer(v, lv.version) < 0; out.latest_version.update_required = !!(lv.min_version && cmpVer(v, lv.min_version) < 0); }
  } else out.latest_version = null;
  const fl = await env.DB.prepare("SELECT key, enabled FROM flags ORDER BY key").all();
  out.flags = {}; for (const f of fl.results) out.flags[f.key] = !!f.enabled;
  { const iq = cleanIqama(s.iqama); if (Object.keys(iq).length) { out.iqama = iq; for (const [k,v] of Object.entries(iq)) out["iqama_"+k] = v; } }   // v4.5: absent = app defaults
  out.home_order = Array.isArray(s.home_order) ? normHomeOrder(s.home_order) : null;   // v4.2: null = never set (the app keeps its default order)
  out.themes = cleanThemes(s.themes);   // v3.9: {"ramadan":"forced","eid-fitr":"optional"}; a missing id = hidden
  const pk = await env.DB.prepare("SELECT id, version, titles, sha256, size FROM packs WHERE published=1 ORDER BY id").all();
  out.content_packs = pk.results.map(p => { let t={}; try{t=JSON.parse(p.titles);}catch{} const pt=pickLang(t, lang); return { id:p.id, version:p.version, url:`${url.origin}/v1/pack/${encodeURIComponent(p.id)}?v=${p.version}`, sha256:p.sha256, title: pt?pt.v:p.id, size:p.size }; });
  if (ICONS51.on && v && cmpVer(v, ICONS51.min) >= 0 && isAndroidApp(req) && !out.content_packs.some(p => p.id === ICONS51.id)) { const pt = pickLang(ICONS51.titles, lang); out.content_packs.push({ id:ICONS51.id, version:ICONS51.version, url:`${url.origin}/v1/pack/${ICONS51.id}?v=${ICONS51.version}`, sha256:ICONS51.sha256, title: pt?pt.v:ICONS51.id, size:ICONS51.size }); }   // v5.1.2 icons: Android ≥ 5.1 only
  if (s.show_activity === true) { try { out.public_activity = await publicActivity(env, now); } catch {} }   // v4.8 beta: key present only while the panel switch is ON
  { const nv = navOut(s.app_nav, lang); if (nv) out.nav = nv; }   // v4.8.1: absent = the app's built-in bar / labels
  if (NB.on && v && cmpVer(v, NB.native_min) >= 0) { const nb = nbClean(s.new_badges), live = nbLive(nb, now, false); if (live.length) { out.new_tiles = live; out.new_tiles_days = nb.days; } }   // v5.2 «جديد» badges (iOS b53 / Android vc67)
  else if (NB.on && v && cmpVer(v, NB.interim_min) >= 0) { try { const pi = await nbPackInfo(env, s, now, url); if (pi) out.content_packs.push(pi); } catch {} }   // shipped 5.1: optional text marker (panel switch, off by default)
  return api(out, 200, {"Cache-Control":"public, max-age=60", "Vary":"User-Agent"});   // v5.1.2: content_packs differ by platform
}


// v5.1.2 «أيقونات جديدة» (prepared 06:22Z; approved by السالمي 2026-11-03 09:35 Riyadh «مضبوط»; published ~06:37Z): new icons for the 5.0/5.1 buttons, ANDROID >= 5.1 ONLY.
// Rides the apps' existing content-pack path: a pack whose theme is forced and carries only decor.icons (no palette/accent, so colours stay the user's).
// iPhone never gets it (iOS URLSession UA = "<app>/<build> CFNetwork… Darwin…"; Android HttpURLConnection UA = "Dalvik/2.1.0 (Linux; U; Android …)"); the pack also says min_app_version 5.1.
// Rollback = ICONS51.on=false (the app deletes a pack its fresh config no longer lists).
const ICONS51 = { on: true, id: "icons51", version: 2, min: "5.1", body: "{\"schema\":1,\"kind\":\"ui\",\"id\":\"icons51\",\"min_app_version\":\"5.1\",\"title\":{\"ar\":\"أيقونات تفاؤل الجديدة\",\"en\":\"New Tafaul icons\",\"id\":\"Ikon Tafaul baru\",\"es\":\"Nuevos iconos de Tafaul\",\"fr\":\"Nouvelles icônes Tafaul\",\"pt\":\"Novos ícones do Tafaul\",\"ru\":\"Новые значки Tafaul\",\"hi\":\"Tafaul के नए आइकन\",\"bn\":\"Tafaul-এর নতুন আইকন\",\"ur\":\"تفاؤل کے نئے آئیکن\",\"zh-Hans\":\"Tafaul 新图标\"},\"theme\":{\"id\":\"icons51\",\"force\":false,\"decor\":{\"icons\":{\"contact\":\"sf:character.bubble\",\"in:telegram-logo\":\"sf:character.bubble\",\"quit\":\"sf:plant\",\"tab:quit\":\"sf:plant\",\"in:leaf.fill\":\"sf:plant\",\"zad\":\"sf:scroll.fill\",\"asma\":\"sf:moon\",\"wird\":\"sf:bookmark\",\"hifz\":\"sf:graduationcap.fill\",\"in:brain\":\"sf:graduationcap.fill\",\"kids\":\"sf:butterfly\",\"dal\":\"sf:handshake\"}}}}", sha256: "28860700dc277509ed83aec1b1fb8b9880fc05eb2106a4f1d77295aea502370b", size: 827, titles: {"ar": "أيقونات تفاؤل الجديدة", "en": "New Tafaul icons", "id": "Ikon Tafaul baru", "es": "Nuevos iconos de Tafaul", "fr": "Nouvelles icônes Tafaul", "pt": "Novos ícones do Tafaul", "ru": "Новые значки Tafaul", "hi": "Tafaul के नए आइकन", "bn": "Tafaul-এর নতুন আইকন", "ur": "تفاؤل کے نئے آئیکن", "zh-Hans": "Tafaul 新图标"} };
function isAndroidApp(req){ const ua = String(req.headers.get("User-Agent")||""); return /Dalvik\/|\bAndroid\b/.test(ua) && !/CFNetwork|Darwin/.test(ua); }
async function pack(env, id){
  if (id === NB.pack_id && NB.on) return await nbPack(env, Date.now());   // v5.2 «جديد» interim (text marker) — see NB
  if (id === ICONS51.id && ICONS51.on) return new Response(ICONS51.body, {status:200, headers:{...CORS, "Content-Type":"application/json; charset=utf-8", "ETag":`"${ICONS51.sha256}"`, "X-Content-SHA256":ICONS51.sha256, "X-Pack-Version":String(ICONS51.version), "Cache-Control":"public, max-age=300"}});
  const p = await env.DB.prepare("SELECT body, sha256, version FROM packs WHERE id=? AND published=1").bind(id).first();
  if (!p) return api({ok:false,error:"not_found"},404);
  return new Response(p.body, {status:200, headers:{...CORS, "Content-Type":"application/json; charset=utf-8", "ETag":`"${p.sha256}"`, "X-Content-SHA256":p.sha256, "X-Pack-Version":String(p.version), "Cache-Control":"public, max-age=300"}});
}

// v5.2 «علامة جديد» (PREPARED 2026-11-03, worker ebe68923 — NOT published; السالمي 9:55 AM: «اي ميزه او إضافه تنطاق للتطبيق تريد عليها علامها»).
// Setting "new_badges" = {days, interim, items:[{id, at, until}], updated}. Missing setting = NB.defaults (the 8 tiles he circled).
//  • Apps with the native badge (iOS b53 / Android vc67, app version >= NB.native_min) get /v1/config
//      "new_tiles":[{"id","since","until"}] + "new_tiles_days": N. The phone shows a «جديد» pill on that Home tile, hides it for good once
//      the tile is opened, and after N days from the first time that phone saw it; "until" (optional end date) stops it for everyone.
//      Nothing is sent back; the phone keeps its own "opened" list.
//  • Shipped 5.1 apps (5.1 <= v < native_min) have no badge view. ONLY if the panel switch «interim» is ON they get a tiny text-only
//      content pack "newmark" that appends NB.mark to those tile names (Arabic UI only) through the apps' existing pack "texts" overrides.
//      It changes the name everywhere that name appears (screen title too), it cannot disappear per user, and it ends at until / at+days.
//  • Older apps (4.8) get nothing. Rollback: delete the setting (panel «رجوع للافتراضي») or set NB.on=false and republish.
const NB = { on: true, native_min: "5.1.2", interim_min: "5.1", days_default: 14, days_max: 120, pack_id: "newmark", mark: " 🆕",
  defaults: ["tasbeeh","asma","zad","wird","hifz","kids","dal","qibla"],
  // the apps' own Arabic UI keys for each built-in tile (all verified present in the shipped en tables of iOS b52 and Android vc66)
  keys: {"report": "التقرير الشهري", "prayer": "مواقيت الصلاة", "adhkar": "الأذكار", "mushaf": "المصحف", "tasbeeh": "المسبحة والاستغفار", "zad": "زاد اليوم", "asma": "أسماء الله الحسنى", "wird": "الورد اليومي", "hifz": "وضع الحفظ", "kids": "وضع الأطفال", "dal": "الدال على الخير", "qibla": "القبلة", "quit": "الإقلاع", "duas": "دعائي", "habits": "عاداتي", "occasions": "المناسبات", "challenge": "تحدي الأسبوع", "fasting": "الصيام التطوعي", "progress": "تقدّمي", "poems": "أبيات الشعر", "favorites": "المفضلة", "widget_design": "تصميم الويدجت", "settings": "الإعدادات", "khatma": "ختمتي", "gratitude": "نِعم اليوم", "daily_goals": "هدف اليوم", "notes": "ملاحظاتي", "countries": "الدول"} };
const NB_IDS = Object.keys(NB.keys).concat(["contact"]);
function nbClean(v){
  const o = (v && typeof v === "object") ? v : null;
  const days = Math.min(NB.days_max, Math.max(1, parseInt(o && o.days, 10) || NB.days_default));
  const items = [];
  const src = o && Array.isArray(o.items) ? o.items : NB.defaults.map(id => ({ id, at: null, until: null }));
  for (const x of src.slice(0, 60)) {
    const id = String(x && x.id || ""); if (!NB_IDS.includes(id) || items.some(i => i.id === id)) continue;
    const at = Number.isFinite(x.at) ? x.at : null, until = Number.isFinite(x.until) ? x.until : null;
    items.push({ id, at, until });
  }
  return { days, interim: !!(o && o.interim), items, updated: o && Number.isFinite(o.updated) ? o.updated : null, is_default: !o };
}
// [{id, since, until}] still running at `now` (since = the marking stamp: re-marking a tile shows it again on phones that opened it)
function nbLive(nb, now, forInterim){
  return nb.items.map(i => {
    let end = i.until;
    if (forInterim && i.at != null) { const e = i.at + nb.days * 86400000; end = end == null ? e : Math.min(end, e); }
    return { id: i.id, since: i.at == null ? "v5.2" : new Date(i.at).toISOString(), until: end == null ? null : new Date(end).toISOString(), _end: end };
  }).filter(i => i._end == null || i._end > now).map(({_end, ...r}) => r);
}
function nbPackBody(nb, now){
  const live = nbLive(nb, now, true).filter(i => NB.keys[i.id]);
  if (!live.length) return null;
  const texts = {}; for (const i of live) texts[NB.keys[i.id]] = { ar: NB.keys[i.id] + NB.mark };
  return JSON.stringify({ schema:1, kind:"ui", id:NB.pack_id, min_app_version:NB.interim_min, title:{ ar:"علامة «جديد»", en:"New features" }, texts });
}
async function nbPackInfo(env, s, now, url){
  const nb = nbClean(s.new_badges); if (!nb.interim) return null;
  const body = nbPackBody(nb, now); if (!body) return null;
  const bytes = enc.encode(body), sha = await sha256hex(bytes);
  // version = the last save (seconds). When an item's time runs out the body (and sha) change under the same version: both apps re-download
  // a listed pack whose sha differs at an equal version (iOS Remote.packsToOffer / Android port), and drop it when it is no longer listed.
  const version = Math.max(1, Math.floor((nb.updated || 0) / 1000));
  return { id:NB.pack_id, version, url:`${url.origin}/v1/pack/${NB.pack_id}?v=${version}`, sha256:sha, title:"علامة «جديد»", size:bytes.length };
}
async function nbPack(env, now){
  const s = await getSettings(env); const nb = nbClean(s.new_badges);
  const body = nb.interim ? nbPackBody(nb, now) : null;
  if (!body) return api({ok:false,error:"not_found"},404);
  const sha = await sha256hex(enc.encode(body));
  return new Response(body, {status:200, headers:{...CORS, "Content-Type":"application/json; charset=utf-8", "ETag":`"${sha}"`, "X-Content-SHA256":sha, "Cache-Control":"public, max-age=60"}});
}

// ---------- admin ----------
async function pbkdf2(pw, salt){
  const k = await crypto.subtle.importKey("raw", enc.encode(pw), "PBKDF2", false, ["deriveBits"]);
  return b64(await crypto.subtle.deriveBits({name:"PBKDF2", hash:"SHA-256", salt, iterations:PW_ITER}, k, 256));
}
function cookie(req, name){ const c=req.headers.get("Cookie")||""; for (const part of c.split(/;\s*/)) { const i=part.indexOf("="); if (i>0 && part.slice(0,i)===name) return part.slice(i+1); } return null; }
async function authed(req, env, now){
  const t = cookie(req, "tf_admin"); if (!t || t.length < 20) return false;
  const h = await sha256hex(enc.encode(t));
  const r = await env.DB.prepare("SELECT expires FROM sessions WHERE token_hash=?").bind(h).first();
  return !!(r && r.expires > now);
}
function sameOrigin(req, url){ const o=req.headers.get("Origin"); return !o || o===url.origin; }
function clean(s, max){ return String(s==null?"":s).trim().slice(0, max); }
function parseTime(x){ if (x==null || x==="") return null; const t = typeof x==="number" ? x : Date.parse(x); return isFinite(t) ? t : NaN; }
function cleanTexts(obj, fields){
  const out={};
  if (!obj || typeof obj!=="object") return out;
  for (const [k,v] of Object.entries(obj)) {
    if (!LANG_RE.test(k)) continue;
    if (fields) { const e={}; let any=false; for (const f of fields){ e[f]=clean(v&&v[f], f==="body"?4000:200); if(e[f]) any=true; } if (any) out[k]=e; }
    else { const s=clean(v, 2000); if (s) out[k]=s; }
  }
  return out;
}

async function stats(env, now){
  const D=86400000;
  const q = (sql, ...a) => env.DB.prepare(sql).bind(...a);
  const [tot, a1, a7, a30, n7, byC, byV, byL, byDay, byP] = await env.DB.batch([
    q("SELECT COUNT(*) AS n FROM installs"),
    q("SELECT COUNT(*) AS n FROM installs WHERE last_seen>?", now-D),
    q("SELECT COUNT(*) AS n FROM installs WHERE last_seen>?", now-7*D),
    q("SELECT COUNT(*) AS n FROM installs WHERE last_seen>?", now-30*D),
    q("SELECT COUNT(*) AS n FROM installs WHERE first_seen>?", now-7*D),
    q("SELECT COALESCE(country,'??') AS k, COUNT(*) AS n FROM installs GROUP BY k ORDER BY n DESC LIMIT 100"),
    q("SELECT COALESCE(app_version,'?') AS k, COUNT(*) AS n FROM installs GROUP BY k ORDER BY n DESC LIMIT 50"),
    q("SELECT COALESCE(lang,'?') AS k, COUNT(*) AS n FROM installs GROUP BY k ORDER BY n DESC LIMIT 50"),
    q("SELECT (first_seen/86400000) AS d, COUNT(*) AS n FROM installs WHERE first_seen>? GROUP BY d ORDER BY d", now-14*D),
    q("SELECT COALESCE(platform,'?') AS k, COUNT(*) AS n FROM installs GROUP BY k ORDER BY n DESC LIMIT 10"),
  ]);
  const one = r => r.results[0].n;
  let users = 0; try { users = (await env.DB.prepare("SELECT COUNT(*) AS n FROM users").first()).n; } catch {}
  return { users, total: one(tot), active_24h: one(a1), active_7d: one(a7), active_30d: one(a30), new_7d: one(n7),
    by_country: byC.results, by_version: byV.results, by_lang: byL.results, by_platform: byP.results,
    new_by_day: byDay.results.map(r => ({ day: new Date(r.d*86400000).toISOString().slice(0,10), n: r.n })) };
}

// ---------- v4.8 beta: «تواصل معنا» chat threads + «صفحات» posts (additive; no existing table/key touched) ----------
const CHAT_TYPES = ["suggestion","question","inquiry"];
const DEV_RE = /^[A-Za-z0-9-]{16,64}$/;
const MAX_IMG_BYTES = 700000;
const clip = (s,n) => String(s==null?"":s).replace(/\u0000/g,"").trim().slice(0,n);
function chatMsgOut(m){ return { id:m.id, from:m.sender, type:m.type||null, body:m.body, at:iso(m.created_at) }; }
async function chatHistory(env, dev){
  const r = await env.DB.prepare("SELECT * FROM chat_msgs WHERE device_id=? ORDER BY id ASC LIMIT 500").bind(dev).all();
  return r.results.map(chatMsgOut);
}
async function pagesProfile(env){
  const s = await getSettings(env); const p = (s.pages_profile && typeof s.pages_profile==="object") ? s.pages_profile : {};
  return { name: clip(p.name,60) || "تفاؤل", bio: clip(p.bio,300), verified: true };
}
// v4.8 official: one YouTube video per OFFICIAL post (free; nothing hosted here). Users can never attach video.
const YT_ID_RE = /^[A-Za-z0-9_-]{11}$/;
function parseYouTube(v){
  const s = String(v==null?"":v).trim(); if (!s) return "";
  if (YT_ID_RE.test(s)) return s;
  let u; try { u = new URL(/^[a-z]+:\/\//i.test(s) ? s : "https://"+s); } catch { return null; }
  const host = u.hostname.toLowerCase().replace(/^(www|m|music)\./,"");
  let id = null;
  if (host === "youtu.be") id = u.pathname.split("/")[1];
  else if (host === "youtube.com" || host === "youtube-nocookie.com") {
    if (u.pathname === "/watch") id = u.searchParams.get("v");
    else { const m = u.pathname.match(/^\/(?:shorts|embed|live|v|e)\/([^/?#]+)/); if (m) id = m[1]; }
  }
  return id && YT_ID_RE.test(id) ? id : null;
}
function videoOut(id, origin){
  if (!id || !YT_ID_RE.test(id)) return null;
  return { provider:"youtube", youtube_id:id, url:"https://www.youtube.com/watch?v="+id, embed_url:"https://www.youtube-nocookie.com/embed/"+id,
    player_url: origin+"/v1/pages/player/"+id, thumbnail:"https://i.ytimg.com/vi/"+id+"/hqdefault.jpg" };
}
const VIDEO_KEYS = ["video","video_url","youtube","youtube_id","youtube_url","video_id"];
function postOut(p, origin, lk){
  let ims=[]; try{ ims=JSON.parse(p.images)||[]; }catch{}
  const o = { id:p.id, text:p.body||"", images: ims.map(i => ({ id:i.id, url: origin+"/v1/pages/img/"+i.id, w:i.w||null, h:i.h||null })), published: !!p.published, at: iso(p.created_at), updated_at: iso(p.updated_at) };
  o.video = p.author_sub ? null : videoOut(p.video, origin);
  if (lk) { o.likes = lk.counts.get(p.id) || 0; if (lk.mine) o.liked = lk.mine.has(p.id); if (lk.comments) o.comments = lk.comments.get(p.id) || 0; }
  if (lk && lk.langs) o.lang = lk.langs.get(p.id) || detectLang(p.body) || null;
  if (lk && lk.authors && p.author_sub) {
    const a = lk.authors.get(p.author_sub);
    o.author = a ? ugcUserOut(a, origin) : { uid:null, name:"مستخدم", photo:null, verified:false, tier:0, tier_name:null, badge_color:null };
    if (lk.me) o.mine = p.author_sub === lk.me;
  }
  return o;
}
// ---------- v4.8 beta: user posts in «صفحات» (Google sign-in + profile), moderation, reports ----------
const OFFICIAL_COLOR = "#1D9BF0";
const TIER_META = [null,
  {name:"موثّق", name_en:"Verified", color:"#22A559", color_name:"أخضر"},
  {name:"ناشط", name_en:"Active", color:"#8B5CF6", color_name:"بنفسجي"},
  {name:"مميز", name_en:"Distinguished", color:"#F97316", color_name:"برتقالي"},
  {name:"نخبة", name_en:"Elite", color:"#D4AF37", color_name:"ذهبي"}];
const TIER_DEFAULTS = [null,
  {days:7,   posts:5,  likes:30,   comments:0,   no_reports:true},
  {days:30,  posts:15, likes:200,  comments:30,  no_reports:true},
  {days:60,  posts:35, likes:800,  comments:120, no_reports:true},
  {days:120, posts:70, likes:2500, comments:400, no_reports:true}];
function tierOf(u){ const t = parseInt(u && u.tier,10)||0; if (t>=1 && t<=4) return t; return u && u.verified ? 1 : 0; }
function ugcUserOut(u, origin){ const t = tierOf(u); return { uid:u.uid, name: u.name || "مستخدم", photo: u.photo ? origin+"/v1/pages/img/"+u.photo : null, verified: t>0, tier:t, tier_name: t ? TIER_META[t].name : null, badge_color: t ? TIER_META[t].color : null }; }
async function getTiers(env){
  const s = await getSettings(env); const st = Array.isArray(s.verify_tiers) ? s.verify_tiers : [];
  const out = [];
  for (let t=1;t<=4;t++){
    const d = TIER_DEFAULTS[t], o = st.find(x => x && x.tier===t) || {};
    const n = (v,def) => { const x = parseInt(v,10); return Number.isFinite(x) && x>=0 && x<=1000000 ? x : def; };
    out.push({ tier:t, name:TIER_META[t].name, name_en:TIER_META[t].name_en, color:TIER_META[t].color, color_name:TIER_META[t].color_name,
      days:n(o.days,d.days), posts:n(o.posts,d.posts), likes:n(o.likes,d.likes), comments:n(o.comments,d.comments), no_reports: o.no_reports===undefined ? d.no_reports : !!o.no_reports });
  }
  return out;
}
const DEFAULT_TERMS_AR = `شروط نشر المحتوى في «صفحات» تفاؤل

بنشرك في «صفحات» فأنت توافق على ما يلي:

١) الاحترام: لا سبّ ولا شتم ولا استهزاء ولا كراهية ولا تحريض، ولا نزاعات طائفية أو سياسية.
٢) المحتوى الديني: القرآن الكريم يُنقل بنصّه الصحيح بلا تحريف، والحديث لا يُنشر إلا بذكر مصدر صحيح. يُمنع نشر الأحاديث الموضوعة أو المكذوبة، وإسناد كلام غير ثابت إلى النبي ﷺ.
٣) لا إعلانات ولا بيع ولا روابط ترويجية أو مزعجة (سبام).
٤) لا موسيقى ولا صور أو مقاطع خادشة للحياء أو مخالفة للقيم الإسلامية.
٥) لا انتحال: لا تنتحل اسم أي شخص أو جهة، ولا اسم «تفاؤل» أو الإدارة.
٦) تنشر مرة واحدة كل ٢٤ ساعة، حفاظًا على جودة المحتوى.
٧) لإدارة تفاؤل حذف أي منشور أو تعليق أو صورة، وتعديل اسم الحساب أو صورته، ومنع الحساب من النشر عند المخالفة.
٨) البلاغات التي تصل من المستخدمين تُراجع من الإدارة، والقرار النهائي لإدارة تفاؤل.
٩) الحقوق: لا تنشر إلا صورة أو نصًا أو مقطعًا تملكه أو عندك حق نشره. المحتوى الذي يُبلَّغ عنه ويثبت أنه يخالف حقوق غيرك يُحذف، ويُسجَّل الحذف وسببه.
١٠) أنت المسؤول عمّا تنشره، ونسأل الله أن يجعل ما ننشره نافعًا.`;
const DEFAULT_TERMS_EN = `Posting terms for Tafaul «Pages»

By posting you agree to the following:

1) Respect: no insults, hate, mockery or incitement, and no sectarian or political disputes.
2) Religious content: Qur'an must be quoted exactly as written; hadith may only be posted with a sound (sahih) source. No fabricated hadith and nothing falsely attributed to the Prophet ﷺ.
3) No ads, selling, promotional links or spam.
4) No music and no indecent images or clips contrary to Islamic values.
5) No impersonation of any person or organisation, nor of «Tafaul» or its administration.
6) One post per 24 hours.
7) The Tafaul administration may delete any post, comment or image, change an account's name or photo, and block an account from posting.
8) User reports are reviewed by the administration; its decision is final.
9) Rights: only post images, text or clips that you own or have the right to share. Reported content that infringes someone else's rights is removed, and the removal and its reason are logged.
10) You are responsible for what you post.`;
// v6.3 (Nov 2 2026): the default terms in the app's other 9 languages (incl. the rights clause ٩). Served as terms_local for GET /v1/pages/terms?lang=xx.
const DEFAULT_TERMS_I18N = {
"id": "Ketentuan posting di «Halaman» Tafaul\n\nDengan memposting, Anda menyetujui hal-hal berikut:\n\n1) Saling menghormati: dilarang menghina, membenci, mengejek atau menghasut, serta dilarang perselisihan sektarian atau politik.\n2) Konten agama: Al-Qur'an harus dikutip persis sesuai teksnya; hadis hanya boleh diposting dengan sumber yang sahih. Dilarang hadis palsu dan apa pun yang secara keliru disandarkan kepada Nabi ﷺ.\n3) Dilarang iklan, jualan, tautan promosi atau spam.\n4) Dilarang musik serta gambar atau klip tidak senonoh yang bertentangan dengan nilai-nilai Islam.\n5) Dilarang meniru orang atau lembaga mana pun, termasuk «Tafaul» atau pengelolanya.\n6) Satu postingan setiap 24 jam.\n7) Pengelola Tafaul boleh menghapus postingan, komentar atau gambar apa pun, mengubah nama atau foto akun, dan memblokir akun dari memposting.\n8) Laporan pengguna ditinjau oleh pengelola; keputusannya bersifat final.\n9) Hak cipta: hanya posting gambar, teks atau klip milik Anda sendiri atau yang Anda berhak bagikan. Konten yang dilaporkan dan terbukti melanggar hak orang lain akan dihapus, dan penghapusan beserta alasannya dicatat.\n10) Anda bertanggung jawab atas apa yang Anda posting.",
"es": "Condiciones de publicación en «Páginas» de Tafaul\n\nAl publicar aceptas lo siguiente:\n\n1) Respeto: nada de insultos, odio, burlas ni incitación, ni disputas sectarias o políticas.\n2) Contenido religioso: el Corán debe citarse exactamente como está escrito; los hadices solo pueden publicarse con una fuente auténtica (sahih). Nada de hadices inventados ni nada atribuido falsamente al Profeta ﷺ.\n3) Nada de anuncios, ventas, enlaces promocionales ni spam.\n4) Nada de música ni imágenes o vídeos indecentes contrarios a los valores islámicos.\n5) No suplantes a ninguna persona u organización, ni a «Tafaul» ni a su administración.\n6) Una publicación cada 24 horas.\n7) La administración de Tafaul puede borrar cualquier publicación, comentario o imagen, cambiar el nombre o la foto de una cuenta y bloquear una cuenta para que no publique.\n8) Los reportes de los usuarios los revisa la administración; su decisión es definitiva.\n9) Derechos: publica solo imágenes, textos o vídeos que sean tuyos o que tengas derecho a compartir. El contenido reportado que infrinja derechos de otros se elimina, y la eliminación y su motivo quedan registrados.\n10) Eres responsable de lo que publicas.",
"fr": "Conditions de publication dans les «Pages» de Tafaul\n\nEn publiant, vous acceptez ce qui suit :\n\n1) Respect : pas d'insultes, de haine, de moqueries ni d'incitation, ni de disputes confessionnelles ou politiques.\n2) Contenu religieux : le Coran doit être cité exactement tel qu'il est écrit ; un hadith ne peut être publié qu'avec une source authentique (sahih). Pas de hadiths inventés ni rien d'attribué faussement au Prophète ﷺ.\n3) Pas de publicité, de vente, de liens promotionnels ni de spam.\n4) Pas de musique ni d'images ou de vidéos indécentes contraires aux valeurs islamiques.\n5) N'usurpez l'identité d'aucune personne ou organisation, ni de «Tafaul» ou de son administration.\n6) Une publication toutes les 24 heures.\n7) L'administration de Tafaul peut supprimer toute publication, tout commentaire ou toute image, modifier le nom ou la photo d'un compte et empêcher un compte de publier.\n8) Les signalements des utilisateurs sont examinés par l'administration ; sa décision est définitive.\n9) Droits : ne publiez que des images, textes ou vidéos qui vous appartiennent ou que vous avez le droit de partager. Un contenu signalé qui porte atteinte aux droits d'autrui est supprimé, et la suppression ainsi que son motif sont consignés.\n10) Vous êtes responsable de ce que vous publiez.",
"pt": "Termos de publicação nas «Páginas» do Tafaul\n\nAo publicar, você concorda com o seguinte:\n\n1) Respeito: nada de insultos, ódio, zombaria ou incitação, nem disputas sectárias ou políticas.\n2) Conteúdo religioso: o Alcorão deve ser citado exatamente como está escrito; hadices só podem ser publicados com fonte autêntica (sahih). Nada de hadices inventados nem nada atribuído falsamente ao Profeta ﷺ.\n3) Nada de anúncios, vendas, links promocionais ou spam.\n4) Nada de música nem imagens ou vídeos indecentes contrários aos valores islâmicos.\n5) Não se passe por nenhuma pessoa ou organização, nem pelo «Tafaul» ou pela sua administração.\n6) Uma publicação a cada 24 horas.\n7) A administração do Tafaul pode apagar qualquer publicação, comentário ou imagem, alterar o nome ou a foto de uma conta e bloquear uma conta de publicar.\n8) As denúncias dos usuários são analisadas pela administração; a decisão dela é final.\n9) Direitos: publique apenas imagens, textos ou vídeos que sejam seus ou que você tenha o direito de compartilhar. Conteúdo denunciado que viole direitos de outras pessoas é removido, e a remoção e o seu motivo ficam registrados.\n10) Você é responsável pelo que publica.",
"ru": "Правила публикации в «Страницах» Tafaul\n\nПубликуя, вы соглашаетесь со следующим:\n\n1) Уважение: никаких оскорблений, ненависти, насмешек и подстрекательства, никаких религиозно-сектантских и политических споров.\n2) Религиозный контент: Коран цитируется точно, без искажений; хадис можно публиковать только с указанием достоверного (сахих) источника. Запрещены выдуманные хадисы и всё, что ложно приписывается Пророку ﷺ.\n3) Никакой рекламы, продаж, рекламных ссылок и спама.\n4) Никакой музыки и непристойных изображений или роликов, противоречащих исламским ценностям.\n5) Не выдавайте себя за другого человека или организацию, в том числе за «Tafaul» или его администрацию.\n6) Одна публикация раз в 24 часа.\n7) Администрация Tafaul может удалить любую публикацию, комментарий или изображение, изменить имя или фото аккаунта и запретить аккаунту публиковать.\n8) Жалобы пользователей рассматривает администрация; её решение окончательно.\n9) Права: публикуйте только изображения, тексты или ролики, которые принадлежат вам или которыми вы вправе делиться. Контент, на который пожаловались и который нарушает чужие права, удаляется, а удаление и его причина записываются в журнал.\n10) Вы несёте ответственность за то, что публикуете.",
"hi": "तफ़ाउल «पेज» में पोस्ट करने की शर्तें\n\nपोस्ट करके आप इन बातों से सहमत होते हैं:\n\n1) सम्मान: कोई गाली, नफ़रत, मज़ाक उड़ाना या भड़काना नहीं, और कोई सांप्रदायिक या राजनीतिक विवाद नहीं।\n2) धार्मिक सामग्री: क़ुरआन को ठीक वैसे ही उद्धृत करें जैसा लिखा है; हदीस केवल सही (सहीह) स्रोत के साथ पोस्ट करें। मनगढ़ंत हदीसें और पैगंबर ﷺ से झूठी जोड़ी गई कोई भी बात मना है।\n3) कोई विज्ञापन, बिक्री, प्रचार लिंक या स्पैम नहीं।\n4) कोई संगीत नहीं, और इस्लामी मूल्यों के विरुद्ध अश्लील चित्र या क्लिप नहीं।\n5) किसी व्यक्ति या संस्था का, या «तफ़ाउल» या उसके प्रबंधन का रूप धारण न करें।\n6) हर 24 घंटे में एक पोस्ट।\n7) तफ़ाउल का प्रबंधन कोई भी पोस्ट, टिप्पणी या चित्र हटा सकता है, खाते का नाम या फ़ोटो बदल सकता है और खाते को पोस्ट करने से रोक सकता है।\n8) उपयोगकर्ताओं की रिपोर्टों की समीक्षा प्रबंधन करता है; उसका निर्णय अंतिम है।\n9) अधिकार: केवल वही चित्र, पाठ या क्लिप पोस्ट करें जो आपके अपने हों या जिन्हें साझा करने का आपको अधिकार हो। रिपोर्ट की गई जो सामग्री दूसरों के अधिकारों का उल्लंघन करती है, उसे हटा दिया जाता है, और हटाने तथा उसके कारण का रिकॉर्ड रखा जाता है।\n10) आप जो पोस्ट करते हैं उसकी ज़िम्मेदारी आपकी है।",
"bn": "তাফাউল «পেজ»-এ পোস্ট করার শর্তাবলি\n\nপোস্ট করার মাধ্যমে আপনি নিচের বিষয়গুলোতে সম্মত হচ্ছেন:\n\n1) সম্মান: কোনো গালি, ঘৃণা, উপহাস বা উসকানি নয়, এবং কোনো সাম্প্রদায়িক বা রাজনৈতিক বিতর্ক নয়।\n2) ধর্মীয় বিষয়বস্তু: কুরআন হুবহু লেখা অনুযায়ী উদ্ধৃত করতে হবে; হাদিস শুধু সহিহ সূত্রসহ পোস্ট করা যাবে। জাল হাদিস এবং নবী ﷺ-এর নামে মিথ্যা আরোপিত কিছুই চলবে না।\n3) কোনো বিজ্ঞাপন, বিক্রি, প্রচারমূলক লিংক বা স্প্যাম নয়।\n4) কোনো সংগীত নয়, এবং ইসলামি মূল্যবোধের পরিপন্থী অশ্লীল ছবি বা ক্লিপ নয়।\n5) কোনো ব্যক্তি বা প্রতিষ্ঠানের, কিংবা «তাফাউল» বা এর পরিচালনার ছদ্মবেশ ধারণ করবেন না।\n6) প্রতি ২৪ ঘণ্টায় একটি পোস্ট।\n7) তাফাউল পরিচালনা যেকোনো পোস্ট, মন্তব্য বা ছবি মুছে দিতে, অ্যাকাউন্টের নাম বা ছবি বদলাতে এবং অ্যাকাউন্টকে পোস্ট করা থেকে বিরত রাখতে পারে।\n8) ব্যবহারকারীদের রিপোর্ট পরিচালনা পর্যালোচনা করে; তাদের সিদ্ধান্তই চূড়ান্ত।\n9) অধিকার: শুধু সেই ছবি, লেখা বা ক্লিপ পোস্ট করুন যা আপনার নিজের অথবা যা শেয়ার করার অধিকার আপনার আছে। রিপোর্ট করা যে বিষয়বস্তু অন্যের অধিকার লঙ্ঘন করে তা মুছে ফেলা হয়, এবং মুছে ফেলা ও তার কারণ লিপিবদ্ধ করা হয়।\n10) আপনি যা পোস্ট করেন তার দায় আপনার।",
"ur": "تفاؤل «صفحات» میں پوسٹ کرنے کی شرائط\n\nپوسٹ کر کے آپ درج ذیل باتوں سے اتفاق کرتے ہیں:\n\n1) احترام: کوئی گالی، نفرت، مذاق اڑانا یا اشتعال انگیزی نہیں، اور کوئی فرقہ وارانہ یا سیاسی جھگڑا نہیں۔\n2) دینی مواد: قرآن کریم کو بالکل اسی طرح نقل کریں جیسے لکھا ہے؛ حدیث صرف صحیح حوالے کے ساتھ پوسٹ کریں۔ من گھڑت احادیث اور نبی ﷺ کی طرف غلط منسوب کوئی بات منع ہے۔\n3) کوئی اشتہار، خرید و فروخت، تشہیری لنک یا اسپام نہیں۔\n4) کوئی موسیقی نہیں، اور اسلامی اقدار کے خلاف نازیبا تصاویر یا کلپس نہیں۔\n5) کسی شخص یا ادارے کا، یا «تفاؤل» یا اس کی انتظامیہ کا روپ نہ دھاریں۔\n6) ہر 24 گھنٹے میں ایک پوسٹ۔\n7) تفاؤل کی انتظامیہ کوئی بھی پوسٹ، تبصرہ یا تصویر حذف کر سکتی ہے، اکاؤنٹ کا نام یا تصویر بدل سکتی ہے اور اکاؤنٹ کو پوسٹ کرنے سے روک سکتی ہے۔\n8) صارفین کی رپورٹس کا جائزہ انتظامیہ لیتی ہے؛ اس کا فیصلہ حتمی ہے۔\n9) حقوق: صرف وہی تصویر، تحریر یا کلپ پوسٹ کریں جو آپ کی اپنی ہو یا جسے شیئر کرنے کا آپ کو حق ہو۔ رپورٹ کیا گیا جو مواد دوسروں کے حقوق کی خلاف ورزی کرے وہ حذف کر دیا جاتا ہے، اور حذف کرنے اور اس کی وجہ کا ریکارڈ رکھا جاتا ہے۔\n10) آپ جو پوسٹ کرتے ہیں اس کے ذمہ دار آپ ہیں۔",
"zh-Hans": "Tafaul「页面」发帖条款\n\n发帖即表示你同意以下内容：\n\n1) 尊重：不得辱骂、仇恨、嘲讽或煽动，不得进行教派或政治争论。\n2) 宗教内容：古兰经必须按原文准确引用；圣训只能在注明可靠（萨希哈）出处的情况下发布。禁止伪造的圣训以及任何错误归于先知 ﷺ 的言论。\n3) 不得发布广告、销售信息、推广链接或垃圾信息。\n4) 不得发布音乐，以及违背伊斯兰价值观的不雅图片或视频。\n5) 不得冒充任何个人或机构，包括「Tafaul」或其管理方。\n6) 每 24 小时只能发一条帖子。\n7) Tafaul 管理方可以删除任何帖子、评论或图片，修改账号的名称或头像，并禁止账号发帖。\n8) 用户举报由管理方审核；其决定为最终决定。\n9) 权利：只发布你自己拥有或有权分享的图片、文字或视频。被举报且侵犯他人权利的内容将被删除，删除操作及其原因会被记录。\n10) 你需对自己发布的内容负责。"
};
const TERMS_LANGS = ["ar","en","id","es","fr","pt","ru","hi","bn","ur","zh-Hans"];
function termsLang(l){ l = String(l||"").trim(); if (!l) return null; const low = l.toLowerCase(); if (low.startsWith("zh")) return "zh-Hans"; const b = low.split(/[-_]/)[0]; return TERMS_LANGS.includes(b) ? b : null; }
async function getTerms(env, lang){
  const s = await getSettings(env); const t = (s.pub_terms && typeof s.pub_terms==="object") ? s.pub_terms : {};
  const ti = (t.i18n && typeof t.i18n==="object") ? t.i18n : {};
  const out = { terms: t.text ? String(t.text) : DEFAULT_TERMS_AR, terms_en: t.text_en ? String(t.text_en) : DEFAULT_TERMS_EN, updated_at: t.updated_at ? iso(t.updated_at) : null, version: String(t.updated_at || "d2"), is_default: !t.text && !t.text_en };
  const L = termsLang(lang);
  if (L) out.terms_local = L === "ar" ? out.terms : L === "en" ? out.terms_en : (ti[L] ? String(ti[L]) : (DEFAULT_TERMS_I18N[L] || out.terms_en));
  if (L) out.terms_lang = L;
  return out;
}
// ----- language guess (script + stopwords; free, instant) and server-side translation cache -----
function h32(s){ let h = 0x811c9dc5; for (let i=0;i<s.length;i++){ h ^= s.charCodeAt(i); h = Math.imul(h, 16777619) >>> 0; } return h.toString(16)+":"+s.length; }
const SW = {
  en:"the and is are of to in for with that this you be it on as your was have not but they we".split(" "),
  es:"el los las de que y en un una es por con para se del al lo como más pero sus".split(" "),
  fr:"le les des et est un une que pour dans pas vous du au sur ce qui avec sont plus".split(" "),
  pt:"os as de que em um uma não para com por é do da dos das mas você ao se mais são".split(" "),
  id:"yang dan di ke dari untuk dengan ini itu adalah tidak pada kita anda akan saya juga bisa".split(" ")};
function detectLang(text){
  const t = String(text||""); const c = re => (t.match(re)||[]).length;
  if (c(/\p{L}/gu) < 3) return null;
  const sc = { ar:c(/[\u0600-\u06FF\u0750-\u077F\uFB50-\uFDFF\uFE70-\uFEFF]/g), zh:c(/[\u4E00-\u9FFF\u3400-\u4DBF]/g), hi:c(/[\u0900-\u097F]/g), bn:c(/[\u0980-\u09FF]/g), ru:c(/[\u0400-\u04FF]/g), lat:c(/[A-Za-z\u00C0-\u024F]/g) };
  let best = "lat", bv = -1; for (const k of Object.keys(sc)) if (sc[k] > bv) { best = k; bv = sc[k]; }
  if (bv < 3) return null;
  if (best === "ar") return c(/[ٹڈڑںۓےھ]/g) >= 2 ? "ur" : "ar";
  if (best !== "lat") return best;
  const words = t.toLowerCase().match(/[a-zà-ÿ']+/g) || [];
  const score = {}; for (const k of Object.keys(SW)) { const set = new Set(SW[k]); score[k] = words.reduce((n,w) => n + (set.has(w)?1:0), 0); }
  const ranked = Object.keys(score).sort((a,b) => score[b]-score[a]);
  return score[ranked[0]] >= 2 && score[ranked[0]] >= score[ranked[1]] + 1 ? ranked[0] : null;
}
const baseLang = l => String(l||"").toLowerCase().split(/[-_]/)[0];
const GTX_TARGET = { "zh-hans":"zh-CN", "zh":"zh-CN", "zh-hant":"zh-TW" };
async function gtxTranslate(text, tl){
  const lines = String(text).split("\n"); const chunks = []; let cur = "";
  for (let ln of lines) {
    while (ln.length > 1500) { if (cur) { chunks.push(cur); cur = ""; } chunks.push(ln.slice(0,1500)); ln = ln.slice(1500); }
    if ((cur ? cur.length+1 : 0) + ln.length > 1500) { chunks.push(cur); cur = ln; } else cur = cur ? cur+"\n"+ln : ln;
  }
  if (cur || !chunks.length) chunks.push(cur);
  let src = null; const outs = [];
  for (const ch of chunks) {
    if (!ch.trim()) { outs.push(ch); continue; }
    let d = null, err = null;
    for (let a = 0; a < 3 && !d; a++) {   // the free route is occasionally flaky: retry
      try {
        const r = await fetch("https://translate.googleapis.com/translate_a/single", { method:"POST", headers:{"Content-Type":"application/x-www-form-urlencoded;charset=UTF-8"},
          body: "client=gtx&sl=auto&tl="+encodeURIComponent(tl)+"&dt=t&q="+encodeURIComponent(ch), signal: AbortSignal.timeout(6000) });
        if (!r.ok) throw new Error("gtx_"+r.status);
        const j = await r.json();
        if (!Array.isArray(j) || !Array.isArray(j[0])) throw new Error("gtx_shape");
        d = j;
      } catch (e) { err = e; if (a < 2) await new Promise(res => setTimeout(res, 300*(a+1))); }
    }
    if (!d) throw err || new Error("gtx_failed");
    if (!src && typeof d[2] === "string") src = d[2];
    outs.push(d[0].map(s => (s && s[0]) || "").join(""));
  }
  return { text: outs.join("\n"), src };
}
async function loadLangs(env, kind, rows, textOf){
  const m = new Map(); const ids = rows.map(r => r.id).filter(Number.isInteger); if (!ids.length) return m;
  const qs = ids.map(()=>"?").join(",");
  const r = await env.DB.prepare("SELECT ref_id, src, h FROM page_translations WHERE kind=? AND ref_id IN ("+qs+")").bind(kind, ...ids).all();
  const hv = new Map(rows.map(x => [x.id, h32(textOf(x))]));
  for (const x of r.results) if (x.src && hv.get(x.ref_id) === x.h) m.set(x.ref_id, baseLang(x.src) === "zh" ? "zh-Hans" : x.src);
  return m;
}
async function userStats(env, u, now){
  const sub = u.sub;
  const q = async (sql, ...a) => { const r = await env.DB.prepare(sql).bind(...a).first(); return (r && r.n) || 0; };
  const posts = await q("SELECT COUNT(*) n FROM page_post_author WHERE sub=?", sub);
  const likes = await q("SELECT COUNT(*) n FROM page_likes l JOIN page_post_author a ON a.post_id=l.post_id WHERE a.sub=?", sub);
  const comments = await q("SELECT COUNT(*) n FROM page_comments c JOIN page_post_author a ON a.post_id=c.post_id WHERE a.sub=? AND c.sub IS NOT NULL AND c.sub<>?", sub, sub);
  const reports = await q("SELECT COUNT(*) n FROM page_reports r LEFT JOIN page_post_author a ON a.post_id=r.post_id LEFT JOIN page_comments c ON c.id=r.comment_id AND r.comment_id>0 WHERE r.resolved=0 AND ((r.comment_id=0 AND a.sub=?) OR c.sub=?)", sub, sub);
  const removed = await q("SELECT COUNT(*) n FROM page_strikes WHERE sub=?", sub);
  return { account_age_days: Math.max(0, Math.floor((now - u.created_at)/86400000)), posts, likes, comments, reports, removed };
}
function tierMeets(stats, t){ return stats.account_age_days >= t.days && stats.posts >= t.posts && stats.likes >= t.likes && stats.comments >= t.comments && (!t.no_reports || (stats.reports === 0 && stats.removed === 0)); }
function tiersEval(stats, tiers){ const meets = {}; let suggested = 0; for (const t of tiers) { meets[t.tier] = tierMeets(stats, t); if (meets[t.tier]) suggested = t.tier; } return { meets, suggested_tier: suggested }; }
async function strike(env, sub, kind, now){ if (sub) await env.DB.prepare("INSERT INTO page_strikes(sub,kind,created_at) VALUES(?,?,?)").bind(sub, kind, now).run(); }
function vreqOut(r){ return r ? { id:r.id, status:r.status, tier: r.tier||null, note:r.note||null, message:r.message||null, at: iso(r.created_at), decided_at: iso(r.decided_at) } : null; }
async function ugcAuthors(env, rows){
  const subs = [...new Set(rows.map(r => r.author_sub).filter(Boolean))];
  const m = new Map(); if (!subs.length) return m;
  const r = await env.DB.prepare("SELECT * FROM page_users WHERE sub IN ("+subs.map(()=>"?").join(",")+")").bind(...subs).all();
  for (const u of r.results) m.set(u.sub, u);
  return m;
}
const IMG_ID_RE = /^[A-Za-z0-9_-]{8,40}$/;
const RESERVED_NAME_RE = /(تفاؤل|تفاول|tafa'?ul|tafaul|tafaol|official|رسمي|admin|الإدارة|الادارة)/i;
// ───── v6.3 (Nov 2 2026, compliance): removal log + full account deletion ─────
async function modAuthor(sub){ return sub ? (await sha256hex(enc.encode("tafaul-modlog-v1:"+sub))).slice(0,16) : null; }
async function modLog(env, o, now){   // never breaks the removal it records
  try {
    await ensureSchema(env);
    await env.DB.prepare("INSERT INTO moderation_log(at,actor,action,kind,target_id,author,report_ids,reasons,report_count,excerpt,note,is_test) VALUES(?,?,?,?,?,?,?,?,?,?,?,?)").bind(
      now || Date.now(), o.actor || "admin", o.action || "delete", o.kind || "post", o.target_id == null ? null : String(o.target_id), await modAuthor(o.sub),
      o.report_ids && o.report_ids.length ? o.report_ids.join(",") : null, o.reasons && o.reasons.length ? JSON.stringify(o.reasons.slice(0,20).map(r => String(r).slice(0,200))) : null,
      o.report_ids ? o.report_ids.length : (o.report_count || 0), o.excerpt ? String(o.excerpt).replace(/\s+/g," ").slice(0,120) : null, o.note ? String(o.note).slice(0,300) : null,
      o.sub && String(o.sub).startsWith("test-") ? 1 : 0).run();
  } catch (e) { console.log("modlog failed", e && e.message); }
}
async function pageReportsFor(env, pid, cid){   // open + resolved reports on a post (cid 0) or a comment
  const r = (await env.DB.prepare("SELECT id, reason FROM page_reports WHERE post_id=? AND comment_id=? ORDER BY id").bind(pid, cid||0).all()).results;
  return { ids: r.map(x => "p" + x.id), reasons: r.map(x => x.reason).filter(Boolean) };
}
async function storyReportsFor(env, sid){
  const r = (await env.DB.prepare("SELECT rowid AS id, reason FROM story_reports WHERE story_id=? ORDER BY rowid").bind(sid).all()).results;
  return { ids: r.map(x => "s" + sid + "." + x.id), reasons: r.map(x => x.reason).filter(Boolean) };
}
// Everything «صفحات» / «ذكرني» holds for one Google account: profile (name, photo), posts (+ their images, comments, likes, reports, translations),
// the account's comments (+ replies under them), its likes (by the profile's device id), its reports, stories (+ media, views, reactions, replies),
// uploads, terms acceptance, verification requests, strikes, posting log. Removal-log rows keep only kind/time/report ids; their author becomes "deleted".
async function pagesDeleteAccount(env, sub){
  const counts = { posts:0, comments:0, likes:0, stories:0, uploads:0, profile:0 };
  if (!sub) return counts;
  const u = await env.DB.prepare("SELECT * FROM page_users WHERE sub=?").bind(sub).first();
  for (const x of (await env.DB.prepare("SELECT post_id FROM page_post_author WHERE sub=?").bind(sub).all()).results) { if (await ugcDeletePost(env, x.post_id)) counts.posts++; }
  try { await storiesSchema(env); const n = await env.DB.prepare("SELECT COUNT(*) AS n FROM stories WHERE sub=?").bind(sub).first(); counts.stories = n ? n.n : 0; await storiesDeleteBySub(env, sub); } catch (e) { console.log("stories delete", e && e.message); }
  const cm = await env.DB.prepare("SELECT COUNT(*) AS n FROM page_comments WHERE sub=?").bind(sub).first(); counts.comments = cm ? cm.n : 0;
  const ups = (await env.DB.prepare("SELECT id FROM page_user_uploads WHERE sub=?").bind(sub).all()).results; counts.uploads = ups.length;
  const dev = u && u.device_id ? String(u.device_id) : null;
  if (dev) { const lk = await env.DB.prepare("SELECT COUNT(*) AS n FROM page_likes WHERE device_id=?").bind(dev).first(); counts.likes = lk ? lk.n : 0; }
  const photo = u && u.photo ? String(u.photo) : null;
  const ah = await modAuthor(sub);
  await env.DB.batch([
    env.DB.prepare("DELETE FROM page_translations WHERE kind='c' AND ref_id IN (SELECT id FROM page_comments WHERE parent_id IN (SELECT id FROM page_comments WHERE sub=?))").bind(sub),
    env.DB.prepare("DELETE FROM page_reports WHERE comment_id IN (SELECT id FROM page_comments WHERE parent_id IN (SELECT id FROM page_comments WHERE sub=?))").bind(sub),
    env.DB.prepare("DELETE FROM page_comments WHERE parent_id IN (SELECT id FROM page_comments WHERE sub=?)").bind(sub),
    env.DB.prepare("DELETE FROM page_translations WHERE kind='c' AND ref_id IN (SELECT id FROM page_comments WHERE sub=?)").bind(sub),
    env.DB.prepare("DELETE FROM page_reports WHERE comment_id IN (SELECT id FROM page_comments WHERE sub=?)").bind(sub),
    env.DB.prepare("DELETE FROM page_comments WHERE sub=?").bind(sub),
    ...(dev ? [ env.DB.prepare("DELETE FROM page_likes WHERE device_id=?").bind(dev), env.DB.prepare("DELETE FROM page_reports WHERE reporter=?").bind(dev) ] : []),
    ...(photo ? [ env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(photo) ] : []),
    ...ups.map(x => env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(x.id)),
    env.DB.prepare("DELETE FROM page_user_uploads WHERE sub=?").bind(sub),
    env.DB.prepare("DELETE FROM page_users WHERE sub=?").bind(sub),
    env.DB.prepare("DELETE FROM page_terms WHERE sub=?").bind(sub),
    env.DB.prepare("DELETE FROM page_verify_requests WHERE sub=?").bind(sub),
    env.DB.prepare("DELETE FROM page_strikes WHERE sub=?").bind(sub),
    env.DB.prepare("DELETE FROM page_post_log WHERE sub=?").bind(sub),
    env.DB.prepare("UPDATE moderation_log SET author='deleted', excerpt=NULL WHERE author=?").bind(ah),
  ]);
  counts.profile = u ? 1 : 0;
  return counts;
}
async function ugcDeletePost(env, id){
  const old = await env.DB.prepare("SELECT images FROM page_posts WHERE id=?").bind(id).first();
  if (!old) return false;
  let ims=[]; try{ ims=JSON.parse(old.images)||[]; }catch{}
  await env.DB.batch([
    env.DB.prepare("DELETE FROM page_translations WHERE kind='c' AND ref_id IN (SELECT id FROM page_comments WHERE post_id=?)").bind(id),
    env.DB.prepare("DELETE FROM page_translations WHERE kind='p' AND ref_id=?").bind(id),
    env.DB.prepare("DELETE FROM page_posts WHERE id=?").bind(id),
    env.DB.prepare("DELETE FROM page_likes WHERE post_id=?").bind(id),
    env.DB.prepare("DELETE FROM page_post_author WHERE post_id=?").bind(id),
    env.DB.prepare("DELETE FROM page_reports WHERE post_id=?").bind(id),
    env.DB.prepare("DELETE FROM page_comments WHERE post_id=?").bind(id),
    ...ims.map(i => env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(i.id)),
    ...ims.map(i => env.DB.prepare("DELETE FROM page_user_uploads WHERE id=?").bind(i.id)),
  ]);
  return true;
}
// v5.5 (Oct 31): 1.2 MB raw (base64 ≈ 1.6 MB, under D1's 2 MB value limit) so a 1080×1350 share card goes up pixel-exact at JPEG q92. Was 500 KB.
const UGC_IMG_MAX = 1200000;
async function ugcStoreImage(env, b, now){
  const mime = ["image/jpeg","image/png"].includes(b.mime) ? b.mime : "image/jpeg";
  let bytes; try { bytes = unb64(String(b.data||"").replace(/^data:[^,]*,/,"")); } catch { return {error:"bad_image"}; }
  if (!bytes.length) return {error:"bad_image"};
  if (bytes.length > UGC_IMG_MAX) return {error:"image_too_big"};
  const jpg = bytes[0]===0xFF && bytes[1]===0xD8, png = bytes[0]===0x89 && bytes[1]===0x50;
  if (!jpg && !png) return {error:"bad_image_type"};
  const id = b64(crypto.getRandomValues(new Uint8Array(12))).replace(/[+/=]/g, c => ({"+":"-","/":"_","=":""}[c]));
  const w = Math.max(0, Math.min(10000, parseInt(b.w,10)||0)) || null, h = Math.max(0, Math.min(10000, parseInt(b.h,10)||0)) || null;
  await env.DB.prepare("INSERT INTO page_images(id,mime,data,w,h,size,created_at) VALUES(?,?,?,?,?,?,?)").bind(id, jpg ? "image/jpeg" : "image/png", b64(bytes), w, h, bytes.length, now).run();
  return { id, w, h, size: bytes.length };
}
// Owner → user private message: the user's «تواصل معنا» thread (device linked to the account; moved to the newest device on profile save).
async function ugcMessage(env, u, body, now){
  const dev = u.device_id;
  if (!dev || !DEV_RE.test(dev)) return null;
  await env.DB.prepare(`INSERT INTO chat_threads(device_id,name,created_at,updated_at,last_type,last_body,last_from,unread_admin,unread_user) VALUES(?,?,?,?,NULL,?,'admin',0,1)
    ON CONFLICT(device_id) DO UPDATE SET name=COALESCE(chat_threads.name, excluded.name), updated_at=excluded.updated_at, last_body=excluded.last_body, last_from='admin', unread_admin=0, unread_user=chat_threads.unread_user+1`)
    .bind(dev, u.name||null, now, now, body.slice(0,200)).run();
  const ins = await env.DB.prepare("INSERT INTO chat_msgs(device_id,sender,type,body,created_at) VALUES(?,?,?,?,?) RETURNING *").bind(dev,"admin",null,body,now).first();
  return { device_id: dev, message: chatMsgOut(ins) };
}
async function replyParent(env, pid, raw){   // v4.8.1: a reply always hangs under a TOP-LEVEL comment of the same post
  const id = parseInt(raw,10)||0; if (!id) return { ok:true, parent:null };
  const c = await env.DB.prepare("SELECT id, parent_id FROM page_comments WHERE id=? AND post_id=?").bind(id, pid).first();
  if (!c) return { ok:false };
  return { ok:true, parent: c.parent_id || c.id };
}
async function commentsOut(env, rows, origin, me){
  const subs = [...new Set(rows.map(r => r.sub).filter(Boolean))]; const m = new Map();
  if (subs.length) { const r = await env.DB.prepare("SELECT * FROM page_users WHERE sub IN ("+subs.map(()=>"?").join(",")+")").bind(...subs).all(); for (const u of r.results) m.set(u.sub, u); }
  const prof = await pagesProfile(env);
  return rows.map(c => {
    const o = { id:c.id, post_id:c.post_id, text:c.body, at: iso(c.created_at), parent_id: c.parent_id || null };
    o.lang = detectLang(c.body) || null;
    if (!c.sub) o.author = { uid:null, name: prof.name, photo:null, verified:true, official:true, tier:0, tier_name:null, badge_color: OFFICIAL_COLOR };
    else { const u = m.get(c.sub); o.author = u ? ugcUserOut(u, origin) : { uid:null, name:"مستخدم", photo:null, verified:false, tier:0, tier_name:null, badge_color:null }; if (me) o.mine = c.sub === me; o._u = u || null; }
    return o;
  });
}
async function pagesMe(req, env, now, url, path){
  const sub = await userFromBearer(req, env, now);
  if (!sub) return api({ok:false,error:"unauthorized"},401);
  if (!memLimit("ugc:"+sub, 60, 60000, now)) return api({ok:false,error:"rate_limited"},429);
  const u = await env.DB.prepare("SELECT * FROM page_users WHERE sub=?").bind(sub).first();
  if (path === "/v1/pages/me" && req.method === "GET") {
    const last = u ? await env.DB.prepare("SELECT last_at AS t FROM page_post_log WHERE sub=?").bind(sub).first() : null;
    const next = last && last.t && now - last.t < 86400000 ? iso(last.t + 86400000) : null;
    const tacc = await env.DB.prepare("SELECT accepted_at FROM page_terms WHERE sub=?").bind(sub).first();
    const vr = await env.DB.prepare("SELECT * FROM page_verify_requests WHERE sub=? ORDER BY id DESC LIMIT 1").bind(sub).first();
    return api({ok:true, profile: u ? {...ugcUserOut(u, url.origin), has_photo: !!u.photo} : null, blocked: !!(u && u.blocked), can_post: !!(u && u.name && u.photo && !u.blocked), next_post_at: next,
      terms_accepted: !!tacc, tier: u ? tierOf(u) : 0, verify_request: vreqOut(vr)});
  }
  if (path === "/v1/pages/me/verify" && req.method === "GET") {
    const vr = await env.DB.prepare("SELECT * FROM page_verify_requests WHERE sub=? ORDER BY id DESC LIMIT 1").bind(sub).first();
    const tiers = await getTiers(env);
    const stats = u ? await userStats(env, u, now) : null;
    return api({ok:true, tier: u ? tierOf(u) : 0, profile: u ? ugcUserOut(u, url.origin) : null, request: vreqOut(vr), can_request: !!(u && u.name && u.photo && !u.blocked && tierOf(u) < 4 && !(vr && vr.status==="pending")), stats, tiers});
  }
  let b={}; try{ b=await req.json(); }catch{ return api({ok:false,error:"bad_json"},400); }
  if (u && u.blocked) return api({ok:false,error:"blocked"},403);
  if (path === "/v1/pages/me/upload" && req.method === "POST") {
    const n = await bump(env, "ugcimg:"+sub+":"+Math.floor(now/86400000), 86400000, now);
    if (n > 60) return api({ok:false,error:"too_many_uploads"},429);
    const im = await ugcStoreImage(env, b, now);
    if (im.error) return api({ok:false,error:im.error}, im.error==="image_too_big"?413:400);
    await env.DB.prepare("INSERT INTO page_user_uploads(id,sub,created_at) VALUES(?,?,?)").bind(im.id, sub, now).run();
    return api({ok:true, image:{...im, url: url.origin+"/v1/pages/img/"+im.id}});
  }
  if (path === "/v1/pages/me" && req.method === "POST") {
    const name = clip(b.name, 40).replace(/\s+/g," ");
    if ([...name].length < 2) return api({ok:false,error:"name_too_short"},400);
    if (RESERVED_NAME_RE.test(name)) return api({ok:false,error:"name_reserved"},400);
    let photo = u ? u.photo : null;
    if (b.photo_id !== undefined) {
      const pid = String(b.photo_id||"");
      if (!pid) photo = null;
      else if (!IMG_ID_RE.test(pid)) return api({ok:false,error:"bad_photo"},400);
      else if (pid !== photo) {
        const own = await env.DB.prepare("SELECT id FROM page_user_uploads WHERE id=? AND sub=?").bind(pid, sub).first();
        if (!own) return api({ok:false,error:"bad_photo"},400);
        if (photo) await env.DB.batch([ env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(photo), env.DB.prepare("DELETE FROM page_user_uploads WHERE id=?").bind(photo) ]);
        photo = pid;
      }
    }
    const dev = DEV_RE.test(String(b.device_id||"")) ? String(b.device_id) : (u ? u.device_id : null);
    // keep the private conversation with the account: move the old device's thread to this device when this device has none
    if (u && u.device_id && dev && u.device_id !== dev) {
      const oldT = await env.DB.prepare("SELECT device_id FROM chat_threads WHERE device_id=?").bind(u.device_id).first();
      const newT = await env.DB.prepare("SELECT device_id FROM chat_threads WHERE device_id=?").bind(dev).first();
      if (oldT && !newT) await env.DB.batch([
        env.DB.prepare("UPDATE chat_msgs SET device_id=? WHERE device_id=?").bind(dev, u.device_id),
        env.DB.prepare("UPDATE chat_threads SET device_id=? WHERE device_id=?").bind(dev, u.device_id),
      ]);
    }
    let row;
    if (u) row = await env.DB.prepare("UPDATE page_users SET name=?, photo=?, device_id=?, updated_at=? WHERE sub=? RETURNING *").bind(name, photo, dev, now, sub).first();
    else {
      const uid = b64(crypto.getRandomValues(new Uint8Array(9))).replace(/[+/=]/g, c => ({"+":"-","/":"_","=":""}[c]));
      row = await env.DB.prepare("INSERT INTO page_users(sub,uid,name,photo,verified,blocked,device_id,created_at,updated_at) VALUES(?,?,?,?,0,0,?,?,?) RETURNING *").bind(sub, uid, name, photo, dev, now, now).first();
    }
    return api({ok:true, profile: {...ugcUserOut(row, url.origin), has_photo: !!row.photo}, can_post: !!(row.name && row.photo)});
  }
  if (path === "/v1/pages/me/accept_terms" && req.method === "POST") {
    const t = await getTerms(env);
    await env.DB.prepare("INSERT INTO page_terms(sub,accepted_at,version) VALUES(?,?,?) ON CONFLICT(sub) DO NOTHING").bind(sub, now, t.version).run();
    return api({ok:true, terms_accepted:true});
  }
  if (path === "/v1/pages/me/verify_request" && req.method === "POST") {
    if (!u || !u.name || !u.photo) return api({ok:false,error:"profile_required"},403);
    if (tierOf(u) >= 4) return api({ok:false,error:"max_tier"},409);
    const pend = await env.DB.prepare("SELECT * FROM page_verify_requests WHERE sub=? AND status='pending'").bind(sub).first();
    if (pend) return api({ok:false,error:"already_pending", request: vreqOut(pend)},409);
    const n = await bump(env, "vreq:"+sub+":"+Math.floor(now/86400000), 86400000, now);
    if (n > 3) return api({ok:false,error:"too_many_requests"},429);
    let row;
    try { row = await env.DB.prepare("INSERT INTO page_verify_requests(sub,note,status,created_at) VALUES(?,?,'pending',?) RETURNING *").bind(sub, clip(b.note, 500) || null, now).first(); }
    catch (e) { return api({ok:false,error:"already_pending"},409); }
    return api({ok:true, request: vreqOut(row)});
  }
  if (path === "/v1/pages/me/post" && req.method === "POST") {
    // owner's rule (Oct 27 5:26 PM): only the official «تفاؤل» account posts video — users never can
    if (b && typeof b === "object" && VIDEO_KEYS.some(k => b[k] != null && b[k] !== "" && b[k] !== false)) return api({ok:false,error:"video_official_only",message:"الفيديو للحساب الرسمي فقط"},403);
    if (!u || !u.name || !u.photo) return api({ok:false,error:"profile_required"},403);
    if (b.accept_terms === true) await env.DB.prepare("INSERT INTO page_terms(sub,accepted_at,version) VALUES(?,?,?) ON CONFLICT(sub) DO NOTHING").bind(sub, now, (await getTerms(env)).version).run();
    else if (!(await env.DB.prepare("SELECT sub FROM page_terms WHERE sub=?").bind(sub).first())) return api({ok:false,error:"terms_required",message:"لازم توافق على شروط النشر أول"},403);
    const body = clip(b.text, 2000);
    const ids = Array.isArray(b.images) ? [...new Set(b.images.map(String).filter(x=>IMG_ID_RE.test(x)))].slice(0,4) : [];
    if (!body && !ids.length) return api({ok:false,error:"empty"},400);
    // the owner's rule (Oct 27 2:34 PM): one post per user every 24 hours (rolling)
    const last = await env.DB.prepare("SELECT last_at AS t FROM page_post_log WHERE sub=?").bind(sub).first();
    if (last && last.t && now - last.t < 86400000) {
      const secs = Math.ceil((last.t + 86400000 - now)/1000), h = Math.floor(secs/3600), m = Math.ceil((secs%3600)/60);
      const left = h ? (m ? h+" ساعة و"+m+" دقيقة" : h+" ساعة") : Math.max(1,m)+" دقيقة";
      return api({ok:false,error:"too_many_posts", rule:"one_post_per_24h", retry_after: secs, next_post_at: iso(last.t + 86400000), message:"تقدر تنشر منشور واحد كل ٢٤ ساعة — تقدر تنشر بعد "+left},429,{"Retry-After": String(secs)});
    }
    const ims = [];
    for (const id of ids) {
      const r = await env.DB.prepare("SELECT i.id,i.w,i.h FROM page_images i JOIN page_user_uploads x ON x.id=i.id WHERE i.id=? AND x.sub=?").bind(id, sub).first();
      if (r && r.id !== u.photo) ims.push({id:r.id, w:r.w, h:r.h});
    }
    if (!body && !ims.length) return api({ok:false,error:"empty"},400);
    const row = await env.DB.prepare("INSERT INTO page_posts(body,images,published,created_at,updated_at) VALUES(?,?,1,?,?) RETURNING *").bind(body, JSON.stringify(ims), now, now).first();
    await env.DB.batch([ env.DB.prepare("INSERT INTO page_post_author(post_id,sub) VALUES(?,?)").bind(row.id, sub),
      env.DB.prepare("INSERT INTO page_post_log(sub,last_at) VALUES(?,?) ON CONFLICT(sub) DO UPDATE SET last_at=excluded.last_at").bind(sub, now) ]);
    row.author_sub = sub;
    const lk = { counts:new Map(), mine:new Set(), authors:new Map([[sub,u]]), me:sub };
    return api({ok:true, post: postOut(row, url.origin, lk)});
  }
  if (path === "/v1/pages/me/comment" && req.method === "POST") {
    if (!u || !u.name || !u.photo) return api({ok:false,error:"profile_required"},403);
    const pid = parseInt(b.post_id,10)||0; const body = clip(b.text, 1000);
    if (!body) return api({ok:false,error:"empty"},400);
    const post = await env.DB.prepare("SELECT id FROM page_posts WHERE id=? AND published=1").bind(pid).first();
    if (!post) return api({ok:false,error:"not_found"},404);
    const h1 = await bump(env, "ugccom:"+sub+":"+Math.floor(now/3600000), 3600000, now);
    if (h1 > 40) return api({ok:false,error:"too_many_comments"},429);
    const par = await replyParent(env, pid, b.parent_id); if (!par.ok) return api({ok:false,error:"parent_not_found"},404);
    const row = await env.DB.prepare("INSERT INTO page_comments(post_id,sub,body,created_at,parent_id) VALUES(?,?,?,?,?) RETURNING *").bind(pid, sub, body, now, par.parent).first();
    const out = (await commentsOut(env, [row], url.origin, sub))[0]; delete out._u;
    return api({ok:true, comment: out});
  }
  if (path === "/v1/pages/me/comment_delete" && req.method === "POST") {
    const id = parseInt(b.id,10)||0;
    const c = await env.DB.prepare("SELECT sub FROM page_comments WHERE id=?").bind(id).first();
    if (!c || c.sub !== sub) return api({ok:false,error:"not_found"},404);
    await env.DB.batch([ env.DB.prepare("DELETE FROM page_translations WHERE kind='c' AND ref_id IN (SELECT id FROM page_comments WHERE parent_id=?)").bind(id), env.DB.prepare("DELETE FROM page_reports WHERE comment_id IN (SELECT id FROM page_comments WHERE parent_id=?)").bind(id), env.DB.prepare("DELETE FROM page_comments WHERE parent_id=?").bind(id),
      env.DB.prepare("DELETE FROM page_comments WHERE id=?").bind(id), env.DB.prepare("DELETE FROM page_reports WHERE comment_id=?").bind(id), env.DB.prepare("DELETE FROM page_translations WHERE kind='c' AND ref_id=?").bind(id) ]);
    return api({ok:true});
  }
  if (path === "/v1/pages/me/delete" && req.method === "POST") {
    const id = parseInt(b.id,10)||0;
    const a = await env.DB.prepare("SELECT sub FROM page_post_author WHERE post_id=?").bind(id).first();
    if (!a || a.sub !== sub) return api({ok:false,error:"not_found"},404);
    await ugcDeletePost(env, id);
    return api({ok:true});
  }
  return api({ok:false,error:"not_found"},404);
}
// v4.8 beta likes: one row per (post, device); counts computed for the listed posts only.
async function likeInfo(env, rows, dev){
  const ids = rows.map(r => r.id).filter(x => Number.isInteger(x));
  const counts = new Map(); let mine = null;
  if (!ids.length) return { counts, mine: dev ? new Set() : null, comments: new Map() };
  const qs = ids.map(() => "?").join(",");
  const c = await env.DB.prepare("SELECT post_id, COUNT(*) n FROM page_likes WHERE post_id IN ("+qs+") GROUP BY post_id").bind(...ids).all();
  for (const r of c.results) counts.set(r.post_id, r.n);
  const comments = new Map();
  const cc = await env.DB.prepare("SELECT post_id, COUNT(*) n FROM page_comments WHERE post_id IN ("+qs+") GROUP BY post_id").bind(...ids).all();
  for (const r of cc.results) comments.set(r.post_id, r.n);
  if (dev) {
    mine = new Set();
    const m = await env.DB.prepare("SELECT post_id FROM page_likes WHERE device_id=? AND post_id IN ("+qs+")").bind(dev, ...ids).all();
    for (const r of m.results) mine.add(r.post_id);
  }
  return { counts, mine, comments };
}
async function chatPublic(req, env, now, url, path){
  const ipKey = "chat:"+(req.headers.get("CF-Connecting-IP")||"");
  if (!memLimit(ipKey, 120, 60000, now)) return api({ok:false,error:"rate_limited"},429);
  if (path === "/v1/chat" && req.method === "GET") {
    const dev = String(url.searchParams.get("device_id")||"");
    if (!DEV_RE.test(dev)) return api({ok:false,error:"bad_device"},400);
    const t = await env.DB.prepare("SELECT * FROM chat_threads WHERE device_id=?").bind(dev).first();
    if (!t) return api({ok:true, exists:false, name:null, unread:0, messages:[]});
    const peek = url.searchParams.get("peek") === "1";
    if (peek) return api({ok:true, exists:true, unread: t.unread_user||0, updated_at: iso(t.updated_at)});
    const msgs = await chatHistory(env, dev);
    const unread = t.unread_user||0;
    if (unread) await env.DB.prepare("UPDATE chat_threads SET unread_user=0 WHERE device_id=?").bind(dev).run();
    return api({ok:true, exists:true, name:t.name||null, unread, messages:msgs});
  }
  if (path === "/v1/chat/send" && req.method === "POST") {
    let b={}; try{ b=await req.json(); }catch{ return api({ok:false,error:"bad_json"},400); }
    const dev = String(b.device_id||"");
    if (!DEV_RE.test(dev)) return api({ok:false,error:"bad_device"},400);
    const body = clip(b.body, 2000);
    if (!body) return api({ok:false,error:"empty"},400);
    const type = CHAT_TYPES.includes(b.type) ? b.type : "question";
    const n = await bump(env, "chat:"+dev+":"+Math.floor(now/3600000), 3600000, now);
    if (n > 30) return api({ok:false,error:"too_many_messages"},429);
    const name = clip(b.name, 60) || null;
    const ver = VER_RE.test(String(b.app_version||"")) ? String(b.app_version) : null;
    const lang = LANG_RE.test(String(b.lang||"")) ? String(b.lang) : null;
    const plat = ["ios","android"].includes(b.platform) ? b.platform : null;
    const ins = await env.DB.prepare("INSERT INTO chat_msgs(device_id,sender,type,body,created_at) VALUES(?,?,?,?,?) RETURNING *").bind(dev,"user",type,body,now).first();
    await env.DB.prepare(`INSERT INTO chat_threads(device_id,name,created_at,updated_at,last_type,last_body,last_from,unread_admin,unread_user,app_version,lang,platform) VALUES(?,?,?,?,?,?,'user',1,0,?,?,?)
      ON CONFLICT(device_id) DO UPDATE SET name=COALESCE(excluded.name, chat_threads.name), updated_at=excluded.updated_at, last_type=excluded.last_type, last_body=excluded.last_body, last_from='user', unread_admin=chat_threads.unread_admin+1, app_version=COALESCE(excluded.app_version, chat_threads.app_version), lang=COALESCE(excluded.lang, chat_threads.lang), platform=COALESCE(excluded.platform, chat_threads.platform)`)
      .bind(dev,name,now,now,type,body.slice(0,200),ver,lang,plat).run();
    return api({ok:true, message: chatMsgOut(ins)});
  }
  return api({ok:false,error:"not_found"},404);
}
async function pagesPublic(req, env, now, url, path){
  if (path === "/v1/pages" && req.method === "GET") {
    const before = parseInt(url.searchParams.get("before")||"0",10)||0;
    const limit = Math.min(50, Math.max(1, parseInt(url.searchParams.get("limit")||"30",10)||30));
    const v2 = url.searchParams.get("v") === "2";
    const who = v2 ? "" : " AND a.sub IS NULL";
    const r = before>0
      ? await env.DB.prepare("SELECT p.*, a.sub AS author_sub FROM page_posts p LEFT JOIN page_post_author a ON a.post_id=p.id WHERE p.published=1"+who+" AND p.id<? ORDER BY p.id DESC LIMIT ?").bind(before, limit).all()
      : await env.DB.prepare("SELECT p.*, a.sub AS author_sub FROM page_posts p LEFT JOIN page_post_author a ON a.post_id=p.id WHERE p.published=1"+who+" ORDER BY p.id DESC LIMIT ?").bind(limit).all();
    const dq = String(url.searchParams.get("device_id")||"");
    const lk = await likeInfo(env, r.results, DEV_RE.test(dq) ? dq : null);
    if (v2) { lk.authors = await ugcAuthors(env, r.results); lk.me = await userFromBearer(req, env, now); lk.langs = await loadLangs(env, "p", r.results, p => p.body||""); }
    const out = r.results.map(p => postOut(p, url.origin, lk));
    if (!v2) for (const o of out) delete o.author;
    return api({ok:true, profile: await pagesProfile(env), posts: out});
  }
  if (path === "/v1/pages/me" || path.startsWith("/v1/pages/me/")) return await pagesMe(req, env, now, url, path);
  if (path === "/v1/pages/comments" && req.method === "GET") {
    if (!memLimit("com:"+(req.headers.get("CF-Connecting-IP")||""), 120, 60000, now)) return api({ok:false,error:"rate_limited"},429);
    const pid = parseInt(url.searchParams.get("post_id")||"0",10)||0;
    const post = await env.DB.prepare("SELECT id FROM page_posts WHERE id=? AND published=1").bind(pid).first();
    if (!post) return api({ok:false,error:"not_found"},404);
    const r = await env.DB.prepare("SELECT * FROM page_comments WHERE post_id=? ORDER BY id ASC LIMIT 300").bind(pid).all();
    const me = await userFromBearer(req, env, now);
    const out = (await commentsOut(env, r.results, url.origin, me)).map(c => { delete c._u; return c; });
    return api({ok:true, post_id: pid, comments: out});
  }
  if (path === "/v1/pages/report" && req.method === "POST") {
    if (!memLimit("rep:"+(req.headers.get("CF-Connecting-IP")||""), 30, 600000, now)) return api({ok:false,error:"rate_limited"},429);
    let b={}; try{ b=await req.json(); }catch{ return api({ok:false,error:"bad_json"},400); }
    const dev = String(b.device_id||""); if (!DEV_RE.test(dev)) return api({ok:false,error:"bad_device"},400);
    const pid = parseInt(b.post_id,10)||0;
    const post = await env.DB.prepare("SELECT id FROM page_posts WHERE id=?").bind(pid).first();
    if (!post) return api({ok:false,error:"not_found"},404);
    let cid = parseInt(b.comment_id,10)||0;
    if (cid) { const c = await env.DB.prepare("SELECT id FROM page_comments WHERE id=? AND post_id=?").bind(cid, pid).first(); if (!c) return api({ok:false,error:"not_found"},404); }
    await env.DB.prepare("INSERT OR IGNORE INTO page_reports(post_id,comment_id,reporter,reason,created_at) VALUES(?,?,?,?,?)").bind(pid, cid, dev, clip(b.reason,300)||null, now).run();
    return api({ok:true});
  }
  if (path === "/v1/pages/like" && req.method === "POST") {
    const ipKey = "like:"+(req.headers.get("CF-Connecting-IP")||"");
    if (!memLimit(ipKey, 120, 60000, now)) return api({ok:false,error:"rate_limited"},429);
    let b={}; try{ b=await req.json(); }catch{ return api({ok:false,error:"bad_json"},400); }
    const dev = String(b.device_id||"");
    if (!DEV_RE.test(dev)) return api({ok:false,error:"bad_device"},400);
    const pid = parseInt(b.post_id,10);
    if (!(pid > 0)) return api({ok:false,error:"bad_post"},400);
    const post = await env.DB.prepare("SELECT id FROM page_posts WHERE id=? AND published=1").bind(pid).first();
    if (!post) return api({ok:false,error:"not_found"},404);
    const like = b.like !== false;
    if (like) await env.DB.prepare("INSERT OR IGNORE INTO page_likes(post_id,device_id,created_at) VALUES(?,?,?)").bind(pid, dev, now).run();
    else await env.DB.prepare("DELETE FROM page_likes WHERE post_id=? AND device_id=?").bind(pid, dev).run();
    const c = await env.DB.prepare("SELECT COUNT(*) n FROM page_likes WHERE post_id=?").bind(pid).first();
    return api({ok:true, post_id: pid, liked: like, likes: (c && c.n) || 0});
  }
  if (path === "/v1/pages/terms" && req.method === "GET") {
    const t = await getTerms(env, url.searchParams.get("lang"));
    return api({ok:true, terms:t.terms, terms_en:t.terms_en, ...(t.terms_local ? {terms_local:t.terms_local, terms_lang:t.terms_lang} : {}), version:t.version, updated_at:t.updated_at, tiers: await getTiers(env), official:{ name:"تفاؤل", badge_color: OFFICIAL_COLOR, note:"الحساب الرسمي وحده بالأزرق" }});
  }
  if (path === "/v1/pages/translate" && req.method === "GET") {
    if (!memLimit("tr:"+(req.headers.get("CF-Connecting-IP")||""), 60, 60000, now)) return api({ok:false,error:"rate_limited"},429);
    const pid = parseInt(url.searchParams.get("post_id")||"0",10)||0, cid = parseInt(url.searchParams.get("comment_id")||"0",10)||0;
    const lang = String(url.searchParams.get("lang")||"");
    if (!LANG_RE.test(lang)) return api({ok:false,error:"bad_lang"},400);
    const tb = baseLang(lang); const tl = GTX_TARGET[lang.toLowerCase()] || GTX_TARGET[tb] || tb;
    let kind, ref, text;
    if (cid) {
      const c = await env.DB.prepare("SELECT c.id, c.body FROM page_comments c JOIN page_posts p ON p.id=c.post_id WHERE c.id=? AND p.published=1").bind(cid).first();
      if (!c) return api({ok:false,error:"not_found"},404); kind="c"; ref=c.id; text=c.body||"";
    } else {
      const p = await env.DB.prepare("SELECT id, body FROM page_posts WHERE id=? AND published=1").bind(pid).first();
      if (!p) return api({ok:false,error:"not_found"},404); kind="p"; ref=p.id; text=p.body||"";
    }
    if (!text.trim()) return api({ok:true, post_id:pid||undefined, comment_id:cid||undefined, lang, source_lang:null, same_language:true, translated_text:"", cached:false});
    const hh = h32(text);
    const out = (src, same, tx, cached) => api({ok:true, post_id: cid?undefined:ref, comment_id: cid?ref:undefined, lang, source_lang: src, same_language: same, translated_text: same ? "" : tx, cached, machine:true});
    const hit = await env.DB.prepare("SELECT * FROM page_translations WHERE kind=? AND ref_id=? AND lang=?").bind(kind, ref, tl).first();
    if (hit && hit.h === hh) { const same = baseLang(hit.src||"") === tb || (hit.text==="" && !!hit.src); return out(hit.src, same, hit.text, true); }
    let r;
    try { r = await gtxTranslate(text, tl); } catch (e) { return api({ok:false,error:"translate_failed"},502); }
    const same = !!r.src && baseLang(r.src) === tb;
    await env.DB.prepare("INSERT INTO page_translations(kind,ref_id,lang,h,src,text,created_at) VALUES(?,?,?,?,?,?,?) ON CONFLICT(kind,ref_id,lang) DO UPDATE SET h=excluded.h, src=excluded.src, text=excluded.text, created_at=excluded.created_at").bind(kind, ref, tl, hh, r.src||null, same ? "" : r.text, now).run();
    return out(r.src, same, r.text, false);
  }
  const pm = path.match(/^\/v1\/pages\/player\/([A-Za-z0-9_-]{11})$/);
  if (pm && req.method === "GET") {   // tiny embed page: gives in-app web views a real https origin/referrer so YouTube's player loads
    const id = pm[1], src = "https://www.youtube-nocookie.com/embed/"+id+"?playsinline=1&rel=0&modestbranding=1&origin="+encodeURIComponent(url.origin)+(url.searchParams.get("autoplay")==="1"?"&autoplay=1":"");
    const html = '<!doctype html><html lang="ar"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1,maximum-scale=1"><meta name="referrer" content="strict-origin-when-cross-origin"><title>تفاؤل</title><style>html,body{margin:0;height:100%;background:#000}iframe{position:fixed;inset:0;width:100%;height:100%;border:0}</style></head><body><iframe src="'+src+'" title="YouTube" allow="accelerometer; autoplay; clipboard-write; encrypted-media; gyroscope; picture-in-picture; web-share" referrerpolicy="strict-origin-when-cross-origin" allowfullscreen></iframe></body></html>';
    return new Response(html, {status:200, headers:{"Content-Type":"text/html; charset=utf-8","Cache-Control":"public, max-age=86400","Referrer-Policy":"strict-origin-when-cross-origin", ...CORS}});
  }
  const m = path.match(/^\/v1\/pages\/img\/([A-Za-z0-9_-]{8,40})$/);
  if (m && req.method === "GET") {
    const im = await env.DB.prepare("SELECT mime,data FROM page_images WHERE id=?").bind(m[1]).first();
    if (!im) return new Response("Not found", {status:404, headers:CORS});
    return new Response(unb64(im.data), {status:200, headers:{...CORS, "Content-Type": im.mime, "Cache-Control":"public, max-age=31536000, immutable"}});
  }
  return api({ok:false,error:"not_found"},404);
}
async function adminBeta(req, env, now, url, p, b){
  if (p === "/activity" && req.method === "GET") { const a = await activity(env, now); const st = await getSettings(env); a.show_activity = st.show_activity === true; return json(a); }
  if (p === "/activity/diag" && req.method === "GET") {   // read-only: compares the installs table with the activity log
    const since = parseInt(url.searchParams.get("since")||"0",10) || (now - 3*3600000);
    const a = await env.DB.prepare("SELECT COUNT(*) n FROM installs WHERE last_seen>=?").bind(since).first();
    const b2 = await env.DB.prepare("SELECT COUNT(DISTINCT install_id) n, SUM(opens) o, SUM(pings) p FROM act_day WHERE last_ping>=?").bind(since).first();
    const c = await env.DB.prepare("SELECT app_version v, platform pl, COUNT(*) n FROM installs WHERE last_seen>=? GROUP BY app_version, platform ORDER BY n DESC").bind(since).all();
    return json({ok:true, since: iso(since), installs_seen: a.n, act_devices: b2.n, act_opens: b2.o, act_pings: b2.p, by_version: c.results});
  }
  if (p === "/activity/visibility" && req.method === "POST") { await setSetting(env, "show_activity", b.show === true); pubActCache = null; return json({ok:true, show_activity: b.show === true}); }
  if (p === "/activity/delete_install" && req.method === "POST") {   // maintenance: remove test device ids from the activity table
    const ids = (Array.isArray(b.ids) ? b.ids : []).map(x => String(x).toLowerCase()).filter(x => UUID_RE.test(x)).slice(0, 50);
    const st = [];
    for (const i of ids) {
      const rows = (await env.DB.prepare("SELECT day, opens, first_at FROM act_day WHERE install_id=?").bind(i).all()).results;
      for (const r of rows) if (r.opens > 0) st.push(env.DB.prepare("UPDATE act_hour SET opens=MAX(0, opens-?) WHERE day=? AND hour=?").bind(r.opens, r.day, riyHour(r.first_at)));
      st.push(env.DB.prepare("DELETE FROM act_day WHERE install_id=?").bind(i));
    }
    if (st.length) await env.DB.batch(st);
    return json({ok:true, removed: ids.length});
  }
  // ---- chats ----
  if (p === "/chats" && req.method === "GET") {
    const r = await env.DB.prepare("SELECT t.*, (SELECT COUNT(*) FROM chat_msgs m WHERE m.device_id=t.device_id) AS n FROM chat_threads t ORDER BY t.updated_at DESC LIMIT 300").all();
    const unread_total = r.results.reduce((a,t)=>a+(t.unread_admin?1:0),0);
    return json({ok:true, unread_total, threads: r.results.map(t => ({ device_id:t.device_id, label: "#"+t.device_id.replace(/-/g,"").slice(0,6).toUpperCase(), name:t.name||null, last_type:t.last_type, last_body:t.last_body, last_from:t.last_from, unread:t.unread_admin||0, seen_by_user: !t.unread_user, count:t.n, app_version:t.app_version, lang:t.lang, platform:t.platform, created_at:iso(t.created_at), updated_at:iso(t.updated_at) }))});
  }
  if (p === "/chats/get" && req.method === "GET") {
    const dev = String(url.searchParams.get("device_id")||"");
    if (!DEV_RE.test(dev)) return json({ok:false,error:"bad_device"},400);
    const t = await env.DB.prepare("SELECT * FROM chat_threads WHERE device_id=?").bind(dev).first();
    if (!t) return json({ok:false,error:"not_found"},404);
    if (t.unread_admin) await env.DB.prepare("UPDATE chat_threads SET unread_admin=0 WHERE device_id=?").bind(dev).run();
    return json({ok:true, thread:{ device_id:dev, label:"#"+dev.replace(/-/g,"").slice(0,6).toUpperCase(), name:t.name||null, app_version:t.app_version, lang:t.lang, platform:t.platform, seen_by_user: !t.unread_user, created_at:iso(t.created_at) }, messages: await chatHistory(env, dev)});
  }
  if (p === "/chats/reply" && req.method === "POST") {
    const dev = String(b.device_id||""); const body = clip(b.body, 4000);
    if (!DEV_RE.test(dev)) return json({ok:false,error:"bad_device"},400);
    if (!body) return json({ok:false,error:"empty"},400);
    const t = await env.DB.prepare("SELECT device_id FROM chat_threads WHERE device_id=?").bind(dev).first();
    if (!t) return json({ok:false,error:"not_found"},404);
    const ins = await env.DB.prepare("INSERT INTO chat_msgs(device_id,sender,type,body,created_at) VALUES(?,?,?,?,?) RETURNING *").bind(dev,"admin",null,body,now).first();
    await env.DB.prepare("UPDATE chat_threads SET updated_at=?, last_body=?, last_from='admin', unread_admin=0, unread_user=unread_user+1 WHERE device_id=?").bind(now, body.slice(0,200), dev).run();
    return json({ok:true, message: chatMsgOut(ins)});
  }
  if (p === "/chats/delete_message" && req.method === "POST") {
    const id = parseInt(b.id,10); if (!id) return json({ok:false,error:"bad_id"},400);
    await env.DB.prepare("DELETE FROM chat_msgs WHERE id=?").bind(id).run();
    return json({ok:true});
  }
  if (p === "/chats/delete" && req.method === "POST") {
    const dev = String(b.device_id||""); if (!DEV_RE.test(dev)) return json({ok:false,error:"bad_device"},400);
    await env.DB.batch([ env.DB.prepare("DELETE FROM chat_msgs WHERE device_id=?").bind(dev), env.DB.prepare("DELETE FROM chat_threads WHERE device_id=?").bind(dev) ]);
    return json({ok:true});
  }
  // ---- pages ----
  if (p === "/pages" && req.method === "GET") {
    const r = await env.DB.prepare("SELECT p.* FROM page_posts p LEFT JOIN page_post_author a ON a.post_id=p.id WHERE a.sub IS NULL ORDER BY p.id DESC LIMIT 200").all();
    const lk = await likeInfo(env, r.results, null);
    const tl = await env.DB.prepare("SELECT COUNT(*) n FROM page_likes").first();
    return json({ok:true, profile: await pagesProfile(env), total_likes: (tl && tl.n) || 0, posts: r.results.map(x => postOut(x, url.origin, lk))});
  }
  if (p === "/pages/profile" && req.method === "POST") {
    const name = clip(b.name,60); if (!name) return json({ok:false,error:"empty"},400);
    await setSetting(env, "pages_profile", {name, bio: clip(b.bio,300)});
    return json({ok:true, profile: await pagesProfile(env)});
  }
  if (p === "/ugc/tall_images" && req.method === "GET") {   // v4.8.1: images taller than 1.6:1 (their tap area spills onto the post above in apps ≤4.8)
    const out = [];
    for (const r of (await env.DB.prepare("SELECT id, images FROM page_posts").all()).results) { let ims=[]; try{ ims=JSON.parse(r.images)||[]; }catch{}
      for (const i of ims) { if (i && i.w && i.h && i.h / i.w > 1.6) out.push({ post_id:r.id, id:i.id, w:i.w, h:i.h, url: url.origin+"/v1/pages/img/"+i.id }); } }
    return json({ok:true, images: out});
  }
  if (p === "/ugc/image_swap" && req.method === "POST") {   // v4.8.1: point a post at a re-framed copy (new id → new URL, so phones don't keep the old cached file)
    const pid = parseInt(b.post_id,10)||0, oldId = String(b.old_id||""), newId = String(b.new_id||"");
    const post = await env.DB.prepare("SELECT id, images FROM page_posts WHERE id=?").bind(pid).first(); if (!post) return json({ok:false,error:"not_found"},404);
    const ni = await env.DB.prepare("SELECT id, w, h FROM page_images WHERE id=?").bind(newId).first(); if (!ni) return json({ok:false,error:"new_image_not_found"},404);
    let ims=[]; try{ ims=JSON.parse(post.images)||[]; }catch{}
    let hit=false; ims = ims.map(i => { if (i && i.id === oldId) { hit=true; return {...i, id:ni.id, w:ni.w, h:ni.h}; } return i; });
    if (!hit) return json({ok:false,error:"old_image_not_in_post"},404);
    await env.DB.prepare("UPDATE page_posts SET images=? WHERE id=?").bind(JSON.stringify(ims), pid).run();
    return json({ok:true, post_id:pid, images: ims});
  }
  if (p === "/pages/upload" && req.method === "POST") {
    const mime = ["image/jpeg","image/png","image/webp"].includes(b.mime) ? b.mime : null;
    if (!mime) return json({ok:false,error:"bad_image_type"},400);
    let bytes; try { bytes = unb64(String(b.data||"").replace(/^data:[^,]*,/,"")); } catch { return json({ok:false,error:"bad_image"},400); }
    if (!bytes.length) return json({ok:false,error:"bad_image"},400);
    if (bytes.length > MAX_IMG_BYTES) return json({ok:false,error:"image_too_big"},413);
    const id = b64(crypto.getRandomValues(new Uint8Array(12))).replace(/[+/=]/g, c => ({"+":"-","/":"_","=":""}[c]));
    const w = Math.max(0, Math.min(10000, parseInt(b.w,10)||0)) || null, h = Math.max(0, Math.min(10000, parseInt(b.h,10)||0)) || null;
    await env.DB.prepare("INSERT INTO page_images(id,mime,data,w,h,size,created_at) VALUES(?,?,?,?,?,?,?)").bind(id, mime, b64(bytes), w, h, bytes.length, now).run();
    return json({ok:true, image:{ id, url: url.origin+"/v1/pages/img/"+id, w, h, size: bytes.length }});
  }
  if (p === "/pages/save" && req.method === "POST") {
    const body = clip(b.text, 5000);
    const ids = Array.isArray(b.images) ? b.images.map(String).filter(x=>/^[A-Za-z0-9_-]{8,40}$/.test(x)).slice(0,10) : [];
    // one optional YouTube video (URL or 11-char id). Key absent = keep the current video on edit (older panels/apps); null/"" = remove.
    const vKey = ["video","video_url","youtube_url","youtube_id"].find(k => Object.prototype.hasOwnProperty.call(b,k));
    let vIn = vKey ? b[vKey] : undefined;
    if (vIn && typeof vIn === "object") vIn = vIn.youtube_id || vIn.url || "";
    let vid;  // undefined = untouched
    if (vKey) { vid = parseYouTube(vIn); if (vid === null) return json({ok:false,error:"bad_video",message:"رابط يوتيوب غير صحيح"},400); }
    const editId = parseInt(b.id,10)||0;
    let keepVid = null;
    if (editId && vid === undefined) { const o = await env.DB.prepare("SELECT video FROM page_posts WHERE id=?").bind(editId).first(); keepVid = o ? o.video : null; }
    if (!body && !ids.length && !vid && !keepVid) return json({ok:false,error:"empty"},400);
    if (editId && vid && await env.DB.prepare("SELECT post_id FROM page_post_author WHERE post_id=?").bind(editId).first()) return json({ok:false,error:"video_official_only",message:"الفيديو للحساب الرسمي فقط"},403);
    const ims = [];
    for (const id of ids) { const r = await env.DB.prepare("SELECT id,w,h FROM page_images WHERE id=?").bind(id).first(); if (r) ims.push({id:r.id, w:r.w, h:r.h}); }
    const pub = b.published === false ? 0 : 1;
    const id = parseInt(b.id,10)||0;
    let row;
    if (id) {
      const old = await env.DB.prepare("SELECT images FROM page_posts WHERE id=?").bind(id).first();
      if (!old) return json({ok:false,error:"not_found"},404);
      row = vid === undefined
        ? await env.DB.prepare("UPDATE page_posts SET body=?, images=?, published=?, updated_at=? WHERE id=? RETURNING *").bind(body, JSON.stringify(ims), pub, now, id).first()
        : await env.DB.prepare("UPDATE page_posts SET body=?, images=?, published=?, updated_at=?, video=? WHERE id=? RETURNING *").bind(body, JSON.stringify(ims), pub, now, vid || null, id).first();
      let oldIms=[]; try{ oldIms=JSON.parse(old.images)||[]; }catch{}
      const keep = new Set(ims.map(i=>i.id)); const gone = oldIms.map(i=>i.id).filter(x=>!keep.has(x));
      if (gone.length) await env.DB.batch(gone.map(g => env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(g)));
    } else {
      row = await env.DB.prepare("INSERT INTO page_posts(body,images,published,created_at,updated_at,video) VALUES(?,?,?,?,?,?) RETURNING *").bind(body, JSON.stringify(ims), pub, now, now, vid || null).first();
    }
    return json({ok:true, post: postOut(row, url.origin)});
  }
  if (p === "/pages/delete" && req.method === "POST") {
    const id = parseInt(b.id,10); if (!id) return json({ok:false,error:"bad_id"},400);
    if (!(await ugcDeletePost(env, id))) return json({ok:false,error:"not_found"},404);
    return json({ok:true});
  }
  if (p === "/pages/cleanup_images" && req.method === "POST") { // orphaned uploads older than 1 day
    const all = (await env.DB.prepare("SELECT images FROM page_posts").all()).results; const used = new Set();
    for (const x of all) { try { for (const i of JSON.parse(x.images)||[]) used.add(i.id); } catch {} }
    const cand = (await env.DB.prepare("SELECT id FROM page_images WHERE created_at<?").bind(now-86400000).all()).results.filter(r=>!used.has(r.id));
    if (cand.length) await env.DB.batch(cand.map(r => env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(r.id)));
    return json({ok:true, removed: cand.length});
  }

  // ---- v4.8 beta: review of user posts / profiles / comments / reports, verification, blocking, private messages ----
  if (p.startsWith("/ugc/")) {
    const userBy = async uid => uid && typeof uid === "string" ? await env.DB.prepare("SELECT * FROM page_users WHERE uid=?").bind(uid).first() : null;
    if (p === "/ugc/posts" && req.method === "GET") {
      const r = await env.DB.prepare("SELECT p.*, a.sub AS author_sub FROM page_posts p JOIN page_post_author a ON a.post_id=p.id ORDER BY p.id DESC LIMIT 300").all();
      const lk = await likeInfo(env, r.results, null); lk.authors = await ugcAuthors(env, r.results); lk.langs = new Map();
      const rep = new Map(); for (const x of (await env.DB.prepare("SELECT post_id, COUNT(*) n FROM page_reports WHERE resolved=0 AND comment_id=0 GROUP BY post_id").all()).results) rep.set(x.post_id, x.n);
      return json({ok:true, posts: r.results.map(x => { const o = postOut(x, url.origin, lk); const u = lk.authors.get(x.author_sub); if (o.author && u) o.author.blocked = !!u.blocked; o.reports = rep.get(x.id)||0; return o; })});
    }
    if (p === "/ugc/users" && req.method === "GET") {
      const r = await env.DB.prepare(`SELECT u.*, (SELECT COUNT(*) FROM page_post_author a WHERE a.sub=u.sub) AS posts, (SELECT COUNT(*) FROM page_comments c WHERE c.sub=u.sub) AS comments,
        (SELECT COUNT(*) FROM page_reports r JOIN page_post_author a ON a.post_id=r.post_id WHERE a.sub=u.sub AND r.comment_id=0 AND r.resolved=0) AS reports,
        (SELECT COUNT(*) FROM chat_threads t WHERE t.device_id=u.device_id) AS has_thread FROM page_users u ORDER BY u.updated_at DESC LIMIT 500`).all();
      const pend = new Set((await env.DB.prepare("SELECT sub FROM page_verify_requests WHERE status='pending'").all()).results.map(x => x.sub));
      return json({ok:true, pending_verify: pend.size, users: r.results.map(u => ({...ugcUserOut(u, url.origin), verify_pending: pend.has(u.sub), blocked: !!u.blocked, posts:u.posts, comments:u.comments, reports:u.reports, can_message: !!u.device_id, thread_device_id: u.has_thread ? u.device_id : null, created_at: iso(u.created_at), updated_at: iso(u.updated_at)}))});
    }
    if (p === "/ugc/user" && req.method === "POST") {
      const u = await userBy(b.uid); if (!u) return json({ok:false,error:"not_found"},404);
      let name = u.name, photo = u.photo, verified = u.verified, blocked = u.blocked, tier = tierOf(u);
      if (b.name !== undefined) name = clip(b.name, 40) || null;
      if (b.clear_photo === true && photo) { await env.DB.batch([ env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(photo), env.DB.prepare("DELETE FROM page_user_uploads WHERE id=?").bind(photo) ]); photo = null; }
      if (b.tier !== undefined) { const t = parseInt(b.tier,10); if (!(t>=0 && t<=4)) return json({ok:false,error:"bad_tier"},400); tier = t; verified = t>0 ? 1 : 0; }
      else if (typeof b.verified === "boolean") { verified = b.verified ? 1 : 0; tier = b.verified ? (tier>0 ? tier : 1) : 0; }
      if (typeof b.blocked === "boolean") blocked = b.blocked ? 1 : 0;
      const row = await env.DB.prepare("UPDATE page_users SET name=?, photo=?, verified=?, blocked=?, tier=?, updated_at=? WHERE uid=? RETURNING *").bind(name, photo, verified, blocked, tier, now, u.uid).first();
      return json({ok:true, user: {...ugcUserOut(row, url.origin), name_set: !!row.name, blocked: !!row.blocked}});
    }
    if (p === "/ugc/delete_user" && req.method === "POST") {   // the profile and everything it posted (v6.3: same cascade as «حذف حسابي» + removal log)
      const u = await userBy(b.uid); if (!u) return json({ok:false,error:"not_found"},404);
      const rep = (await env.DB.prepare("SELECT r.id, r.reason FROM page_reports r LEFT JOIN page_post_author a ON a.post_id=r.post_id LEFT JOIN page_comments c ON c.id=r.comment_id AND r.comment_id>0 WHERE (r.comment_id=0 AND a.sub=?) OR (r.comment_id>0 AND c.sub=?) ORDER BY r.id").bind(u.sub, u.sub).all()).results;
      await modLog(env, { actor:"admin", action:"delete_account", kind:"account", target_id:u.uid, sub:u.sub, report_ids: rep.map(x => "p"+x.id), reasons: rep.map(x => x.reason).filter(Boolean), note: clip(b.reason, 300) || null }, now);
      const removed = await pagesDeleteAccount(env, u.sub);
      try { await env.DB.prepare("UPDATE moderation_log SET note=COALESCE(note||' · ','')||? WHERE id=(SELECT MAX(id) FROM moderation_log WHERE kind='account' AND target_id=?)").bind(`posts ${removed.posts}, comments ${removed.comments}, stories ${removed.stories}, likes ${removed.likes}`, u.uid).run(); } catch {}
      if (String(u.sub).startsWith("test-")) await env.DB.batch([ env.DB.prepare("DELETE FROM user_sessions WHERE sub=?").bind(u.sub), env.DB.prepare("DELETE FROM users WHERE sub=?").bind(u.sub) ]);
      return json({ok:true, removed});
    }
    if (p === "/ugc/delete_post" && req.method === "POST") {
      const id = parseInt(b.id,10)||0;
      const au = await env.DB.prepare("SELECT sub FROM page_post_author WHERE post_id=?").bind(id).first();
      const prow = await env.DB.prepare("SELECT body, images FROM page_posts WHERE id=?").bind(id).first();
      const prep = await pageReportsFor(env, id, 0);
      const ncom = await env.DB.prepare("SELECT COUNT(*) AS n FROM page_comments WHERE post_id=?").bind(id).first();
      if (!(await ugcDeletePost(env, id))) return json({ok:false,error:"not_found"},404);
      if (au) await strike(env, au.sub, "post", now);
      let nim = 0; try { nim = (JSON.parse(prow && prow.images || "[]") || []).length; } catch {}
      await modLog(env, { actor:"admin", action:"delete", kind:"post", target_id:id, sub: au ? au.sub : null, report_ids: prep.ids, reasons: prep.reasons, excerpt: (prow && prow.body) || (nim ? "[صورة]" : ""),
        note: [clip(b.reason,200), nim ? `${nim} صورة` : "", ncom && ncom.n ? `${ncom.n} تعليق حُذف معه` : "", au ? "" : "منشور رسمي"].filter(Boolean).join(" · ") || null }, now);
      return json({ok:true});
    }
    if (p === "/ugc/remove_image" && req.method === "POST") {
      const id = parseInt(b.post_id,10)||0; const imgId = String(b.image_id||"");
      const row = await env.DB.prepare("SELECT * FROM page_posts WHERE id=?").bind(id).first(); if (!row) return json({ok:false,error:"not_found"},404);
      let ims=[]; try{ ims=JSON.parse(row.images)||[]; }catch{}
      const left = ims.filter(i => i.id !== imgId); if (left.length === ims.length) return json({ok:false,error:"image_not_in_post"},404);
      const au = await env.DB.prepare("SELECT sub FROM page_post_author WHERE post_id=?").bind(id).first(); if (au) await strike(env, au.sub, "image", now);
      const irep = await pageReportsFor(env, id, 0);
      await modLog(env, { actor:"admin", action: (!left.length && !String(row.body||"").trim()) ? "delete" : "remove_image", kind:"image", target_id: id + "/" + imgId, sub: au ? au.sub : null, report_ids: irep.ids, reasons: irep.reasons, excerpt: "[صورة] " + String(row.body||""), note: clip(b.reason,200) || null }, now);
      if (!left.length && !String(row.body||"").trim()) { await ugcDeletePost(env, id); return json({ok:true, post_deleted:true}); }
      await env.DB.batch([ env.DB.prepare("UPDATE page_posts SET images=?, updated_at=? WHERE id=?").bind(JSON.stringify(left), now, id),
        env.DB.prepare("DELETE FROM page_images WHERE id=?").bind(imgId), env.DB.prepare("DELETE FROM page_user_uploads WHERE id=?").bind(imgId) ]);
      return json({ok:true, post_deleted:false});
    }
    if (p === "/ugc/whois" && req.method === "GET") {   // v4.8.1 diagnostic: map an attempts-log hash back to its likes / its account (owner-only)
      const h = String(url.searchParams.get("h")||"").toLowerCase(); if (!/^[0-9a-f]{8}$/.test(h)) return json({ok:false,error:"bad_hash"},400);
      const liked = []; const devs = new Set();
      for (const r of (await env.DB.prepare("SELECT post_id, device_id, created_at FROM page_likes").all()).results) { if ((await sha256hex(enc.encode(String(r.device_id)))).slice(0,8) === h) { liked.push({post_id:r.post_id, at: iso(r.created_at)}); devs.add(r.device_id); } }
      let user = null;
      for (const r of (await env.DB.prepare("SELECT token_hash, sub FROM user_sessions").all()).results) { if (r.token_hash.slice(0,8) === h) { const u = await env.DB.prepare("SELECT sub, uid, name, photo, verified, blocked, created_at FROM page_users WHERE sub=?").bind(r.sub).first(); const t = await env.DB.prepare("SELECT accepted_at FROM page_terms WHERE sub=?").bind(r.sub).first(); user = { has_page_profile: !!u, name: u && u.name || null, has_photo: !!(u && u.photo), blocked: !!(u && u.blocked), uid: u && u.uid || null, terms_accepted: !!t, created_at: u ? iso(u.created_at) : null }; break; } }
      return json({ok:true, hash:h, liked_posts: liked, user});
    }
    if (p === "/ugc/attempts" && req.method === "GET") {   // v4.8.1 diagnostic log of «صفحات» write attempts
      const lim = Math.min(500, parseInt(url.searchParams.get("limit")||"200",10)||200);
      const r = await env.DB.prepare("SELECT * FROM page_attempts ORDER BY id DESC LIMIT ?").bind(lim).all();
      return api({ok:true, attempts: r.results.map(a => ({...a, at: iso(a.at)}))});
    }
    if (p === "/ugc/comments" && req.method === "GET") {
      const pid = parseInt(url.searchParams.get("post_id")||"0",10)||0;
      const r = pid ? await env.DB.prepare("SELECT c.*, p.body AS post_body FROM page_comments c LEFT JOIN page_posts p ON p.id=c.post_id WHERE c.post_id=? ORDER BY c.id ASC LIMIT 500").bind(pid).all()
                    : await env.DB.prepare("SELECT c.*, p.body AS post_body FROM page_comments c LEFT JOIN page_posts p ON p.id=c.post_id ORDER BY c.id DESC LIMIT 300").all();
      const rep = new Map(); for (const x of (await env.DB.prepare("SELECT comment_id, COUNT(*) n FROM page_reports WHERE resolved=0 AND comment_id>0 GROUP BY comment_id").all()).results) rep.set(x.comment_id, x.n);
      const out = (await commentsOut(env, r.results, url.origin, null)).map((c,i) => { if (c.author && c._u) c.author.blocked = !!c._u.blocked; delete c._u; c.post_text = String(r.results[i].post_body||"").slice(0,120); c.reports = rep.get(c.id)||0; return c; });
      return json({ok:true, comments: out});
    }
    if (p === "/ugc/comment" && req.method === "POST") {   // the owner comments as the official account
      const pid = parseInt(b.post_id,10)||0; const body = clip(b.text, 1000); if (!body) return json({ok:false,error:"empty"},400);
      const post = await env.DB.prepare("SELECT id FROM page_posts WHERE id=?").bind(pid).first(); if (!post) return json({ok:false,error:"not_found"},404);
      const par = await replyParent(env, pid, b.parent_id); if (!par.ok) return json({ok:false,error:"parent_not_found"},404);
      const row = await env.DB.prepare("INSERT INTO page_comments(post_id,sub,body,created_at,parent_id) VALUES(?,NULL,?,?,?) RETURNING *").bind(pid, body, now, par.parent).first();
      const out = (await commentsOut(env, [row], url.origin, null))[0]; delete out._u; return json({ok:true, comment: out});
    }
    if (p === "/ugc/comment_delete" && req.method === "POST") {
      const id = parseInt(b.id,10)||0;
      const cu = await env.DB.prepare("SELECT sub, post_id, body FROM page_comments WHERE id=?").bind(id).first(); if (cu && cu.sub) await strike(env, cu.sub, "comment", now);
      if (cu) { const crep = await pageReportsFor(env, cu.post_id, id); const nrep = await env.DB.prepare("SELECT COUNT(*) AS n FROM page_comments WHERE parent_id=?").bind(id).first();
        await modLog(env, { actor:"admin", action:"delete", kind:"comment", target_id: cu.post_id + "/" + id, sub: cu.sub, report_ids: crep.ids, reasons: crep.reasons, excerpt: cu.body, note: [clip(b.reason,200), nrep && nrep.n ? `${nrep.n} رد حُذف معه` : "", cu.sub ? "" : "تعليق رسمي"].filter(Boolean).join(" · ") || null }, now); }
      await env.DB.batch([ env.DB.prepare("DELETE FROM page_translations WHERE kind='c' AND ref_id IN (SELECT id FROM page_comments WHERE parent_id=?)").bind(id), env.DB.prepare("DELETE FROM page_reports WHERE comment_id IN (SELECT id FROM page_comments WHERE parent_id=?)").bind(id), env.DB.prepare("DELETE FROM page_comments WHERE parent_id=?").bind(id),
      env.DB.prepare("DELETE FROM page_comments WHERE id=?").bind(id), env.DB.prepare("DELETE FROM page_reports WHERE comment_id=?").bind(id), env.DB.prepare("DELETE FROM page_translations WHERE kind='c' AND ref_id=?").bind(id) ]);
      return json({ok:true});
    }
    if (p === "/ugc/reports" && req.method === "GET") {
      const r = await env.DB.prepare(`SELECT r.*, p.body AS post_body, c.body AS comment_body, CASE WHEN r.comment_id>0 THEN c.sub ELSE a.sub END AS target_sub, CASE WHEN r.comment_id>0 AND c.id IS NOT NULL AND c.sub IS NULL THEN 1 ELSE 0 END AS target_official FROM page_reports r LEFT JOIN page_posts p ON p.id=r.post_id
        LEFT JOIN page_comments c ON c.id=r.comment_id AND r.comment_id>0 LEFT JOIN page_post_author a ON a.post_id=r.post_id WHERE r.resolved=0 ORDER BY r.id DESC LIMIT 300`).all();
      const subs = [...new Set(r.results.map(x => x.target_sub).filter(Boolean))]; const m = new Map();
      if (subs.length) for (const u of (await env.DB.prepare("SELECT * FROM page_users WHERE sub IN ("+subs.map(()=>"?").join(",")+")").bind(...subs).all()).results) m.set(u.sub, u);
      return json({ok:true, reports: r.results.map(x => ({ id:x.id, post_id:x.post_id, comment_id:x.comment_id||null, kind: x.comment_id ? "comment" : "post", reason:x.reason, at: iso(x.created_at),
        text: String((x.comment_id ? x.comment_body : x.post_body)||"").slice(0,300), target: x.target_official ? { official:true } : x.target_sub && m.get(x.target_sub) ? {...ugcUserOut(m.get(x.target_sub), url.origin), blocked: !!m.get(x.target_sub).blocked} : { official:true } }))});
    }
    if (p === "/ugc/reports/resolve" && req.method === "POST") {
      if (b.id) await env.DB.prepare("UPDATE page_reports SET resolved=1 WHERE id=?").bind(parseInt(b.id,10)||0).run();
      else if (b.post_id) await env.DB.prepare("UPDATE page_reports SET resolved=1 WHERE post_id=? AND comment_id=?").bind(parseInt(b.post_id,10)||0, parseInt(b.comment_id,10)||0).run();
      return json({ok:true});
    }
    if (p === "/ugc/message" && req.method === "POST") {   // owner starts / continues a private conversation with a user
      const u = await userBy(b.uid); if (!u) return json({ok:false,error:"not_found"},404);
      const body = clip(b.body, 4000); if (!body) return json({ok:false,error:"empty"},400);
      const r = await ugcMessage(env, u, body, now); if (!r) return json({ok:false,error:"no_device"},409);
      return json({ok:true, ...r});
    }
    // ---- b36: publishing terms, verification tiers, verification requests ----
    if (p === "/ugc/terms" && req.method === "GET") { const t = await getTerms(env); const ti = ((await getSettings(env)).pub_terms||{}).i18n || {}; const i18n = {}; for (const L of TERMS_LANGS.slice(2)) i18n[L] = ti[L] ? String(ti[L]) : DEFAULT_TERMS_I18N[L]; return json({ok:true, ...t, i18n}); }
    if (p === "/ugc/terms" && req.method === "POST") {
      if (b.reset === true) { await setSetting(env, "pub_terms", {}); return json({ok:true, ...(await getTerms(env))}); }
      const cur = (await getSettings(env)).pub_terms || {};
      const o = { text: cur.text, text_en: cur.text_en, i18n: (cur.i18n && typeof cur.i18n==="object") ? {...cur.i18n} : undefined, updated_at: now };
      if (b.i18n && typeof b.i18n === "object") { o.i18n = o.i18n || {}; for (const L of TERMS_LANGS.slice(2)) if (b.i18n[L] !== undefined) { const v = String(b.i18n[L]==null?"":b.i18n[L]).replace(/\u0000/g,"").trim().slice(0,8000); if (v) o.i18n[L] = v; else delete o.i18n[L]; } }
      if (b.terms !== undefined) o.text = String(b.terms==null?"":b.terms).replace(/\u0000/g,"").trim().slice(0,8000);
      if (b.terms_en !== undefined) o.text_en = String(b.terms_en==null?"":b.terms_en).replace(/\u0000/g,"").trim().slice(0,8000);
      await setSetting(env, "pub_terms", o);
      return json({ok:true, ...(await getTerms(env))});
    }
    if (p === "/ugc/tiers" && req.method === "GET") return json({ok:true, tiers: await getTiers(env), defaults: TIER_DEFAULTS.slice(1).map((d,i) => ({tier:i+1, ...d}))});
    if (p === "/ugc/tiers" && req.method === "POST") {
      if (b.reset === true) { await setSetting(env, "verify_tiers", []); return json({ok:true, tiers: await getTiers(env)}); }
      const inT = Array.isArray(b.tiers) ? b.tiers : []; const cur = await getTiers(env); const nxt = [];
      for (const c of cur) {
        const o = inT.find(x => x && parseInt(x.tier,10) === c.tier) || {}; const n = (v, d) => { const x = parseInt(v,10); return Number.isFinite(x) && x>=0 && x<=1000000 ? x : d; };
        nxt.push({ tier:c.tier, days:n(o.days,c.days), posts:n(o.posts,c.posts), likes:n(o.likes,c.likes), comments:n(o.comments,c.comments), no_reports: o.no_reports===undefined ? c.no_reports : !!o.no_reports });
      }
      await setSetting(env, "verify_tiers", nxt);
      return json({ok:true, tiers: await getTiers(env)});
    }
    if (p === "/ugc/verify_requests" && req.method === "GET") {
      const st = url.searchParams.get("status") || "pending";
      const r = st === "all" ? await env.DB.prepare("SELECT * FROM page_verify_requests ORDER BY id DESC LIMIT 200").all()
                             : await env.DB.prepare("SELECT * FROM page_verify_requests WHERE status=? ORDER BY id DESC LIMIT 200").bind(st === "pending" ? "pending" : st).all();
      const tiers = await getTiers(env); const out = [];
      for (const x of r.results) {
        const u = await env.DB.prepare("SELECT * FROM page_users WHERE sub=?").bind(x.sub).first();
        if (!u) continue;
        const stats = await userStats(env, u, now); const ev = tiersEval(stats, tiers);
        out.push({ ...vreqOut(x), user: { ...ugcUserOut(u, url.origin), blocked: !!u.blocked, can_message: !!u.device_id }, stats, meets: ev.meets, suggested_tier: ev.suggested_tier });
      }
      const pc = await env.DB.prepare("SELECT COUNT(*) n FROM page_verify_requests WHERE status='pending'").first();
      return json({ok:true, pending_count: (pc && pc.n) || 0, tiers, requests: out});
    }
    if (p === "/ugc/verify_decide" && req.method === "POST") {
      const id = parseInt(b.id,10)||0;
      const vr = await env.DB.prepare("SELECT * FROM page_verify_requests WHERE id=?").bind(id).first();
      if (!vr) return json({ok:false,error:"not_found"},404);
      if (vr.status !== "pending") return json({ok:false,error:"already_decided", request: vreqOut(vr)},409);
      const u = await env.DB.prepare("SELECT * FROM page_users WHERE sub=?").bind(vr.sub).first();
      const reject = b.reject === true || parseInt(b.tier,10) === 0;
      const tier = reject ? 0 : parseInt(b.tier,10);
      if (!reject && !(tier>=1 && tier<=4)) return json({ok:false,error:"bad_tier"},400);
      const msg = clip(b.message, 4000);
      const row = await env.DB.prepare("UPDATE page_verify_requests SET status=?, tier=?, message=?, decided_at=? WHERE id=? RETURNING *").bind(reject ? "rejected" : "approved", reject ? null : tier, msg || null, now, id).first();
      if (!reject && u) await env.DB.prepare("UPDATE page_users SET tier=?, verified=1, updated_at=? WHERE sub=?").bind(tier, now, u.sub).run();
      let sent = false;
      if (msg && u) { const m = await ugcMessage(env, u, msg, now); sent = !!m; }
      return json({ok:true, request: vreqOut(row), tier: reject ? (u ? tierOf(u) : 0) : tier, message_sent: sent, message_requested: !!msg});
    }
    // v6.3: removal log (read-only for the panel; only rows of "test-" accounts can be purged, by the e2e test)
    if (p === "/ugc/modlog" && req.method === "GET") {
      const lim = Math.min(500, Math.max(1, parseInt(url.searchParams.get("limit")||"200",10)||200));
      const before = parseInt(url.searchParams.get("before")||"0",10)||0;
      const r = before ? await env.DB.prepare("SELECT * FROM moderation_log WHERE id<? ORDER BY id DESC LIMIT ?").bind(before, lim).all() : await env.DB.prepare("SELECT * FROM moderation_log ORDER BY id DESC LIMIT ?").bind(lim).all();
      const tot = await env.DB.prepare("SELECT COUNT(*) AS n FROM moderation_log").first();
      return json({ok:true, total: tot ? tot.n : 0, entries: r.results.map(x => { let rs = []; try { rs = x.reasons ? JSON.parse(x.reasons) : []; } catch {}
        return { id:x.id, at: iso(x.at), actor:x.actor, action:x.action, kind:x.kind, target:x.target_id, author:x.author, report_ids: x.report_ids ? x.report_ids.split(",") : [], report_count:x.report_count, reasons: rs, excerpt:x.excerpt, note:x.note, test: !!x.is_test }; })});
    }
    if (p === "/ugc/modlog/purge_test" && req.method === "POST") {
      const r = await env.DB.prepare("DELETE FROM moderation_log WHERE is_test=1 RETURNING id").all();
      return json({ok:true, purged: r.results.length});
    }
    if (p === "/ugc/test_session" && req.method === "POST") {   // test-only: a user session for a sub that starts with "test-" (never a real Google account)
      const sub = String(b.sub||""); if (!/^test-[a-z0-9-]{4,40}$/.test(sub)) return json({ok:false,error:"bad_sub"},400);
      const token = randToken(); const th = await sha256hex(enc.encode(token));
      await env.DB.batch([ env.DB.prepare("INSERT INTO users(sub,email,created_at) VALUES(?,NULL,?) ON CONFLICT(sub) DO NOTHING").bind(sub, now),
        env.DB.prepare("INSERT INTO user_sessions(token_hash,sub,expires) VALUES(?,?,?)").bind(th, sub, now+3600000) ]);
      return json({ok:true, session_token: token});
    }
    if (p === "/ugc/test_cleanup" && req.method === "POST") {
      const sub = String(b.sub||""); if (!/^test-[a-z0-9-]{4,40}$/.test(sub)) return json({ok:false,error:"bad_sub"},400);
      await env.DB.batch([ env.DB.prepare("DELETE FROM user_sessions WHERE sub=?").bind(sub), env.DB.prepare("DELETE FROM users WHERE sub=?").bind(sub), env.DB.prepare("DELETE FROM user_settings WHERE sub=?").bind(sub), env.DB.prepare("DELETE FROM page_post_log WHERE sub=?").bind(sub),
        env.DB.prepare("DELETE FROM page_terms WHERE sub=?").bind(sub), env.DB.prepare("DELETE FROM page_verify_requests WHERE sub=?").bind(sub), env.DB.prepare("DELETE FROM page_strikes WHERE sub=?").bind(sub) ]);
      if (b.pages === true) await pagesDeleteAccount(env, sub);
      return json({ok:true});
    }
    return json({ok:false,error:"not_found"},404);
  }
  return null;
}

async function state(env, now){
  const s = await getSettings(env);
  const msgs = (await env.DB.prepare("SELECT * FROM messages ORDER BY id DESC LIMIT 100").all()).results.map(m => { let t={}; try{t=JSON.parse(m.texts);}catch{} 
    const live = m.active && (m.starts_at==null||m.starts_at<=now) && (m.ends_at==null||m.ends_at>now);
    return { id:m.id, type:m.type, texts:t, starts_at:iso(m.starts_at), ends_at:iso(m.ends_at), max_version:m.max_version, active:!!m.active, live, created_at:iso(m.created_at) }; });
  const flags = (await env.DB.prepare("SELECT * FROM flags ORDER BY key").all()).results.map(f => ({ key:f.key, enabled:!!f.enabled, description:f.description||"", updated_at:iso(f.updated_at) }));
  const packs = (await env.DB.prepare("SELECT id,version,titles,sha256,size,published,updated_at FROM packs ORDER BY id").all()).results.map(p => { let t={}; try{t=JSON.parse(p.titles);}catch{} return { id:p.id, version:p.version, titles:t, sha256:p.sha256, size:p.size, published:!!p.published, updated_at:iso(p.updated_at) }; });
  const lv = s.latest_version || null;
  return { ok:true, now: iso(now), show_counter: !!s.show_counter, latest_version: lv ? {...lv, updated_at: iso(lv.updated_at)} : null, stats: await stats(env, now), messages: msgs, flags, packs, themes: cleanThemes(s.themes), home_order: Array.isArray(s.home_order) ? normHomeOrder(s.home_order) : null, home_order_default: HOME_TILE_IDS, nav: cleanNav(s.app_nav), nav_tabs: NAV_TABS, nav_default: NAV_DEFAULT, iqama: cleanIqama(s.iqama), iqama_defaults: IQAMA_DEFAULTS, catalog: CATALOG };
}

async function admin(req, env, now, url){
  const p = url.pathname.replace(/^\/admin\/api/, "");
  if (req.method !== "GET" && !sameOrigin(req, url)) return json({ok:false,error:"bad_origin"},403);
  if (p === "/login" && req.method === "POST") {
    const fails = await bump(env, "loginfail:"+Math.floor(now/600000), 600000, now) ; // counts attempts
    if (fails > 20) return json({ok:false,error:"too_many_attempts"},429);
    let b={}; try{ b = await req.json(); }catch{}
    const salt = env.ADMIN_PW_SALT || PW_SALT, expectedHash = env.ADMIN_PW_HASH || PW_HASH;
    if (salt.startsWith("CHANGE_ME") || expectedHash.startsWith("CHANGE_ME")) return json({ok:false,error:"admin_secret_not_configured"},500);
    const h = await pbkdf2(String(b.password||""), unb64(salt));
    if (!timingEq(h, expectedHash)) return json({ok:false,error:"wrong_password"},401);
    const tok = b64(crypto.getRandomValues(new Uint8Array(32))).replace(/[+/=]/g, c => ({"+":"-","/":"_","=":""}[c]));
    await env.DB.batch([
      env.DB.prepare("DELETE FROM sessions WHERE expires<?").bind(now),
      env.DB.prepare("INSERT INTO sessions(token_hash,expires) VALUES(?,?)").bind(await sha256hex(enc.encode(tok)), now+SESSION_DAYS*86400000),
    ]);
    return json({ok:true}, 200, {"Set-Cookie":`tf_admin=${tok}; Path=/admin; Max-Age=${SESSION_DAYS*86400}; HttpOnly; Secure; SameSite=Strict`});
  }
  if (!(await authed(req, env, now))) return json({ok:false,error:"unauthorized"},401);
  if (p === "/logout" && req.method === "POST") {
    const t = cookie(req,"tf_admin"); if (t) await env.DB.prepare("DELETE FROM sessions WHERE token_hash=?").bind(await sha256hex(enc.encode(t))).run();
    return json({ok:true},200,{"Set-Cookie":"tf_admin=; Path=/admin; Max-Age=0; HttpOnly; Secure; SameSite=Strict"});
  }
  if (p === "/state" && req.method === "GET") return json(await state(env, now));
  if (p === "/refs" && req.method === "GET") {   // panel 5.1 (Nov 3 2026): «الدال على الخير» totals — codes and counters only, nothing personal
    await refSchema(env);
    const [t, w, via, top] = await env.DB.batch([
      env.DB.prepare("SELECT COUNT(*) AS codes, COALESCE(SUM(opens),0) AS opens, COALESCE(SUM(installs),0) AS installs, COALESCE(SUM(CASE WHEN installs>0 THEN 1 ELSE 0 END),0) AS sharers FROM refs"),
      env.DB.prepare("SELECT COUNT(*) AS n FROM ref_claims WHERE at>?").bind(now - 7*86400000),
      env.DB.prepare("SELECT COALESCE(via,'other') AS k, COUNT(*) AS n FROM ref_claims GROUP BY k ORDER BY n DESC"),
      env.DB.prepare("SELECT code, opens, installs FROM refs WHERE opens>0 OR installs>0 ORDER BY installs DESC, opens DESC LIMIT 10"),
    ]);
    return json({ok:true, enabled: await refOn(env), ...t.results[0], installs_7d: w.results[0].n, by_via: via.results, top: top.results});
  }
  if (p === "/nodata/census" && req.method === "GET") return json({ok:true, no_user_data: NO_USER_DATA, ...(await ndCensus(env))});   // v7.0
  if (p === "/nodata/official_export" && req.method === "GET") {   // v7.0: the OFFICIAL «تفاؤل» posts only (no author, no comments/likes) — kept by the owner before the wipe
    const posts = (await env.DB.prepare("SELECT p.* FROM page_posts p LEFT JOIN page_post_author a ON a.post_id=p.id WHERE a.sub IS NULL ORDER BY p.id").all()).results;
    return json({ok:true, posts});
  }
  let b = {}; if (req.method === "POST") { try { b = await req.json(); } catch { return json({ok:false,error:"bad_json"},400); } }
  if (p === "/nodata/wipe" && req.method === "POST") {   // v7.0: deletes every row of every user-data table (no backup is kept)
    if (b.confirm !== "WIPE-ALL-USER-DATA") return json({ok:false,error:"confirm_required"},400);
    return json({ok:true, ...(await ndWipe(env))});
  }
  if (p === "/nav" && req.method === "POST") {   // v4.8.1 bottom bar / hide «صفحات» / «تواصل معنا» title. {reset:true} clears everything.
    if (b.reset) { await env.DB.prepare("DELETE FROM settings WHERE key='app_nav'").run(); return json({ok:true, nav:{}}); }
    const cur = cleanNav((await getSettings(env)).app_nav);
    if ("tabs" in b) { if (b.tabs === null) delete cur.tabs; else { const t = cleanNav({tabs:b.tabs}).tabs; if (!t) return json({ok:false,error:"tabs_1_to_6"},400); cur.tabs = t; } }
    if ("hide_pages" in b) { if (b.hide_pages === true) cur.hide_pages = true; else delete cur.hide_pages; }
    if ("contact_title" in b) { const ct = cleanNav({contact_title:b.contact_title}).contact_title; if (ct) cur.contact_title = ct; else delete cur.contact_title; }
    await setSetting(env, "app_nav", cur);
    return json({ok:true, nav: cleanNav(cur)});
  }
  { const r = await adminStories(req, env, now, url, p, b); if (r) return r; }   // v5.4 «ذكرني»
  { const r = await adminBeta(req, env, now, url, p, b); if (r) return r; }
  if (p === "/counter" && req.method === "POST") { await setSetting(env, "show_counter", !!b.show_counter); return json({ok:true, show_counter: !!b.show_counter}); }
  if (p === "/version" && req.method === "POST") {
    if (b.clear) { await env.DB.prepare("DELETE FROM settings WHERE key='latest_version'").run(); return json({ok:true, latest_version:null}); }
    const version = clean(b.version, 20), min_version = clean(b.min_version, 20);
    if (!VER_RE.test(version)) return json({ok:false,error:"bad_version"},400);
    if (min_version && !VER_RE.test(min_version)) return json({ok:false,error:"bad_min_version"},400);
    if (min_version && cmpVer(min_version, version) > 0) return json({ok:false,error:"min_above_latest"},400);
    const download_url = clean(b.download_url, 500) || DEFAULT_DOWNLOAD;
    if (!/^https:\/\/[^\s]+$/.test(download_url)) return json({ok:false,error:"bad_download_url"},400);
    const notes = cleanTexts(b.notes);
    const lv = { version, min_version: min_version||null, notes, download_url, updated_at: now };
    await setSetting(env, "latest_version", lv);
    return json({ok:true, latest_version: {...lv, updated_at: iso(now)}});
  }
  if (p === "/messages" && req.method === "POST") {
    const type = ["info","alert","update"].includes(b.type) ? b.type : null;
    if (!type) return json({ok:false,error:"bad_type"},400);
    const texts = cleanTexts(b.texts, ["title","body"]);
    if (!texts.ar || !texts.ar.body) return json({ok:false,error:"arabic_body_required"},400);
    const st = parseTime(b.starts_at), en = parseTime(b.ends_at);
    if (Number.isNaN(st) || Number.isNaN(en)) return json({ok:false,error:"bad_time"},400);
    if (st!=null && en!=null && en<=st) return json({ok:false,error:"ends_before_starts"},400);
    const mv = clean(b.max_version, 20); if (mv && !VER_RE.test(mv)) return json({ok:false,error:"bad_max_version"},400);
    const r = await env.DB.prepare("INSERT INTO messages(type,texts,starts_at,ends_at,max_version,active,created_at) VALUES(?,?,?,?,?,1,?) RETURNING id").bind(type, JSON.stringify(texts), st, en, mv||null, now).first();
    return json({ok:true, id:r.id});
  }
  let m;
  if ((m = p.match(/^\/messages\/(\d+)\/(deactivate|activate|delete)$/)) && req.method === "POST") {
    if (m[2]==="delete") await env.DB.prepare("DELETE FROM messages WHERE id=?").bind(+m[1]).run();
    else await env.DB.prepare("UPDATE messages SET active=? WHERE id=?").bind(m[2]==="activate"?1:0, +m[1]).run();
    return json({ok:true});
  }
  if (p === "/installs/delete" && req.method === "POST") { // maintenance: remove specific test installs by id
    const list = Array.isArray(b.install_ids) ? b.install_ids.filter(x => UUID_RE.test(String(x))).slice(0,100).map(x => String(x).toLowerCase()) : [];
    if (!list.length) return json({ok:false,error:"no_ids"},400);
    const res = await env.DB.batch(list.map(id => env.DB.prepare("DELETE FROM installs WHERE install_id=?").bind(id)));
    return json({ok:true, deleted: res.reduce((a,r)=>a+(r.meta&&r.meta.changes||0),0)});
  }
  if (p === "/flags" && req.method === "POST") {
    const key = clean(b.key, 64);
    if (!/^[a-z][a-z0-9_]{0,63}$/.test(key)) return json({ok:false,error:"bad_key"},400);
    if (b.delete) { await env.DB.prepare("DELETE FROM flags WHERE key=?").bind(key).run(); return json({ok:true}); }
    await env.DB.prepare("INSERT INTO flags(key,enabled,description,updated_at) VALUES(?,?,?,?) ON CONFLICT(key) DO UPDATE SET enabled=excluded.enabled, description=COALESCE(NULLIF(excluded.description,''),flags.description), updated_at=excluded.updated_at").bind(key, b.enabled?1:0, clean(b.description,200), now).run();
    return json({ok:true});
  }
  // v5.3: «مدن مواقيت الصلاة» — GET the list in force; POST {"cities":[...]} saves the panel's copy; {"reset":true} = back to the default file
  if (p === "/prayer_cities" && req.method === "GET") {
    const row = await env.DB.prepare("SELECT value FROM settings WHERE key='prayer_cities'").first();
    if (row && row.value) { let o = {}; try { o = JSON.parse(row.value); } catch {} return json({ok:true, source:"panel", ...o}); }
    let o = {}; try { const r = await env.ASSETS.fetch(new Request(url.origin + "/prayer/cities_default.json")); o = await r.json(); } catch {}
    return json({ok:true, source:"default", ...o});
  }
  if (p === "/prayer_cities" && req.method === "POST") {
    if (b.reset) { await env.DB.prepare("DELETE FROM settings WHERE key='prayer_cities'").run(); return json({ok:true, source:"default"}); }
    const list = Array.isArray(b.cities) ? b.cities : (Array.isArray(b) ? b : null);
    if (!list || list.length > 2000) return json({ok:false, error:"bad_cities"}, 400);
    const out = [];
    for (let i = 0; i < list.length; i++) {
      const c = list[i] || {}; const lat = Number(c.lat), lon = Number(c.lon);
      const ar = String(c.name_ar || "").trim().slice(0, 80), tz = String(c.tz || "").trim().slice(0, 64);
      if (!ar || !isFinite(lat) || !isFinite(lon) || lat < -90 || lat > 90 || lon < -180 || lon > 180 || !/^[A-Za-z_]+(\/[A-Za-z0-9_+\-]+)*$/.test(tz))
        return json({ok:false, error:"bad_city", index:i, name:ar}, 400);
      const e = {name_ar:ar, name_en:String(c.name_en||"").trim().slice(0,80), country_ar:String(c.country_ar||"").trim().slice(0,60), country_en:String(c.country_en||"").trim().slice(0,60), lat:Math.round(lat*1e5)/1e5, lon:Math.round(lon*1e5)/1e5, tz};
      if (c.names && typeof c.names === "object") { const n = {}; for (const k of Object.keys(c.names).slice(0, 20)) { const v = String(c.names[k]||"").trim().slice(0,80); if (v && /^[a-zA-Z-]{2,8}$/.test(k)) n[k] = v; } if (Object.keys(n).length) e.names = n; }
      if (c.disabled === true) e.disabled = true;
      out.push(e);
    }
    const doc = {version:1, updated:new Date(now).toISOString().slice(0,10), cities:out};
    await setSetting(env, "prayer_cities", doc);
    return json({ok:true, source:"panel", count:out.length});
  }
  if (p === "/iqama" && req.method === "POST") {   // v4.5: {"iqama":{"fajr":25,...}} (a missing/empty prayer = app default) or {"reset":true}
    if (b.reset) { await env.DB.prepare("DELETE FROM settings WHERE key='iqama'").run(); return json({ok:true, iqama:{}}); }
    const src = (b.iqama && typeof b.iqama === "object") ? b.iqama : b;
    for (const k of IQAMA_KEYS) { const v = src[k] ?? src["iqama_"+k]; if (v === null || v === undefined || v === "") continue; const n = Number(v); if (!Number.isInteger(n) || n < 0 || n > 120) return json({ok:false,error:"bad_minutes", prayer:k},400); }
    const iq = cleanIqama(src);
    if (!Object.keys(iq).length) { await env.DB.prepare("DELETE FROM settings WHERE key='iqama'").run(); return json({ok:true, iqama:{}}); }
    await setSetting(env, "iqama", iq);
    return json({ok:true, iqama:iq});
  }
  if (p === "/new_badges" && req.method === "GET") {   // v5.2 «علامة جديد»: the panel's list (missing setting = the 8 default tiles)
    const s = await getSettings(env);
    return json({ok:true, new_badges: nbClean(s.new_badges), ids: NB_IDS, defaults: NB.defaults, native_min: NB.native_min, days_default: NB.days_default, days_max: NB.days_max, now: iso(now)});
  }
  if (p === "/new_badges" && req.method === "POST") {   // {"items":[{"id":"zad","until":"2026-11-30"|null}], "days":14, "interim":false} or {"reset":true}
    if (b.reset) { await env.DB.prepare("DELETE FROM settings WHERE key='new_badges'").run(); return json({ok:true, new_badges: nbClean(null)}); }
    if (!Array.isArray(b.items) || b.items.length > 60) return json({ok:false,error:"bad_items"},400);
    const prev = nbClean((await getSettings(env)).new_badges), items = [];
    for (const x of b.items) {
      const id = String(x && x.id || ""); if (!NB_IDS.includes(id)) return json({ok:false,error:"bad_id", id},400);
      if (items.some(i => i.id === id)) continue;
      let until = null;
      if (x.until != null && x.until !== "") { const t = Date.parse(String(x.until).length === 10 ? String(x.until) + "T23:59:59+03:00" : String(x.until)); if (!Number.isFinite(t)) return json({ok:false,error:"bad_until", id},400); until = t; }
      const old = prev.items.find(i => i.id === id);
      items.push({ id, at: x.renew ? now : (old ? old.at : now), until });   // a default tile saved as-is keeps its "v5.2" stamp (null), so phones that opened it don't see it again   // keeps the stamp: saving again does not re-show it
    }
    const v = { days: Math.min(NB.days_max, Math.max(1, parseInt(b.days, 10) || NB.days_default)), interim: !!b.interim, items, updated: now };
    await setSetting(env, "new_badges", v);
    return json({ok:true, new_badges: nbClean(v)});
  }
  if (p === "/home_order" && req.method === "POST") {   // v4.2: {"order":["fasting","prayer",...]} or {"reset":true} (back to the app's default order)
    if (b.reset) { await env.DB.prepare("DELETE FROM settings WHERE key='home_order'").run(); return json({ok:true, home_order:null, home_order_default:HOME_TILE_IDS}); }
    if (!Array.isArray(b.order) || b.order.length > 200) return json({ok:false,error:"bad_order"},400);
    const order = normHomeOrder(b.order);
    await setSetting(env, "home_order", order);
    return json({ok:true, home_order:order});
  }
  if (p === "/themes" && req.method === "POST") {   // v3.9: {"id":"ramadan","mode":"forced"} or {"themes":{...}} (replace all)
    const s = await getSettings(env); let t = cleanThemes(s.themes);
    if (b.themes && typeof b.themes === "object") {
      for (const [k,v] of Object.entries(b.themes)) if (!THEME_ID_RE.test(k) || !THEME_MODES.includes(v)) return json({ok:false,error:"bad_theme", id:k},400);
      t = cleanThemes(b.themes);
    } else {
      const id = clean(b.id, 64), mode = clean(b.mode, 16);
      if (!THEME_ID_RE.test(id)) return json({ok:false,error:"bad_id"},400);
      if (!THEME_MODES.includes(mode)) return json({ok:false,error:"bad_mode"},400);
      if (mode === "hidden") delete t[id]; else t[id] = mode;
    }
    await setSetting(env, "themes", t);
    return json({ok:true, themes:t});
  }
  if (p === "/packs" && req.method === "POST") {
    const id = clean(b.id, 64);
    if (!/^[a-z0-9][a-z0-9_-]{0,63}$/.test(id)) return json({ok:false,error:"bad_id"},400);
    const raw = String(b.json==null?"":b.json);
    let parsed; try { parsed = JSON.parse(raw); } catch(e) { return json({ok:false,error:"pack_not_json", detail:String(e.message||e)},400); }
    if (!parsed || typeof parsed !== "object") return json({ok:false,error:"pack_must_be_object_or_array"},400);
    const body = JSON.stringify(parsed); // normalised: data only, no comments, minified
    const bytes = enc.encode(body);
    if (bytes.length > MAX_PACK_BYTES) return json({ok:false,error:"pack_too_large", max:MAX_PACK_BYTES},413);
    const sha = await sha256hex(bytes);
    const titles = cleanTexts(b.titles); if (!titles.ar) titles.ar = clean(b.title, 200) || id;
    const ex = await env.DB.prepare("SELECT version, sha256 FROM packs WHERE id=?").bind(id).first();
    const version = ex ? (ex.sha256===sha ? ex.version : ex.version+1) : 1;
    await env.DB.prepare("INSERT INTO packs(id,version,titles,body,sha256,size,published,updated_at) VALUES(?,?,?,?,?,?,?,?) ON CONFLICT(id) DO UPDATE SET version=excluded.version,titles=excluded.titles,body=excluded.body,sha256=excluded.sha256,size=excluded.size,published=excluded.published,updated_at=excluded.updated_at").bind(id, version, JSON.stringify(titles), body, sha, bytes.length, b.published===false?0:1, now).run();
    return json({ok:true, id, version, sha256: sha, size: bytes.length});
  }
  if ((m = p.match(/^\/packs\/([a-z0-9_-]+)\/(publish|unpublish|delete)$/)) && req.method === "POST") {
    if (m[2]==="delete") await env.DB.prepare("DELETE FROM packs WHERE id=?").bind(m[1]).run();
    else await env.DB.prepare("UPDATE packs SET published=? WHERE id=?").bind(m[2]==="publish"?1:0, m[1]).run();
    return json({ok:true});
  }
  return json({ok:false,error:"not_found"},404);
}

// ---------- Google sign-in + per-user settings (v3.8) ----------
// Stored per signed-in user: Google sub, email, created_at, the app-settings blob. Nothing else.
const GOOGLE_AUDS = ["CHANGE_ME_IOS_CLIENT_ID.apps.googleusercontent.com", "CHANGE_ME_ANDROID_CLIENT_ID.apps.googleusercontent.com"];
const GOOGLE_ISS = ["accounts.google.com","https://accounts.google.com"];
const USER_SESSION_DAYS = 180;
const MAX_USER_SETTINGS = 262144;
const MAX_USER_NOTES = 524288;   // v3.9
let jwksCache = { keys: null, exp: 0 };
function b64urlBytes(s){ s=String(s).replace(/-/g,"+").replace(/_/g,"/"); while (s.length%4) s+="="; return unb64(s); }
function b64urlJSON(s){ return JSON.parse(new TextDecoder().decode(b64urlBytes(s))); }
async function googleKeys(now, force){
  if (!force && jwksCache.keys && jwksCache.exp > now) return jwksCache.keys;
  const r = await fetch("https://www.googleapis.com/oauth2/v3/certs", {cf:{cacheTtl:3600}});
  if (!r.ok) throw new Error("jwks_fetch_"+r.status);
  const j = await r.json();
  let ttl = 3600000; const cc = r.headers.get("Cache-Control")||""; const m = cc.match(/max-age=(\d+)/); if (m) ttl = Math.min(parseInt(m[1],10)*1000, 6*3600000);
  jwksCache = { keys: j.keys||[], exp: now + ttl };
  return jwksCache.keys;
}
async function verifyGoogleIdToken(tok, now){
  if (typeof tok !== "string" || tok.length > 8192) return null;
  const parts = tok.split("."); if (parts.length !== 3) return null;
  let header, payload; try { header = b64urlJSON(parts[0]); payload = b64urlJSON(parts[1]); } catch { return null; }
  if (!header || header.alg !== "RS256" || !header.kid) return null;
  let keys = await googleKeys(now, false); let jwk = keys.find(k => k.kid === header.kid);
  if (!jwk) { keys = await googleKeys(now, true); jwk = keys.find(k => k.kid === header.kid); }
  if (!jwk) return null;
  const key = await crypto.subtle.importKey("jwk", {kty:jwk.kty, n:jwk.n, e:jwk.e, alg:"RS256", ext:true}, {name:"RSASSA-PKCS1-v1_5", hash:"SHA-256"}, false, ["verify"]);
  let sig; try { sig = b64urlBytes(parts[2]); } catch { return null; }
  const ok = await crypto.subtle.verify("RSASSA-PKCS1-v1_5", key, sig, enc.encode(parts[0]+"."+parts[1]));
  if (!ok) return null;
  if (!GOOGLE_ISS.includes(payload.iss)) return null;
  const aud = Array.isArray(payload.aud) ? payload.aud : [payload.aud];
  if (!aud.some(a => GOOGLE_AUDS.includes(a))) return null;
  if (typeof payload.exp !== "number" || payload.exp*1000 < now - 60000) return null;
  if (typeof payload.sub !== "string" || !payload.sub || payload.sub.length > 255) return null;
  return payload;
}
function randToken(){ const a = new Uint8Array(32); crypto.getRandomValues(a); return [...a].map(x=>x.toString(16).padStart(2,"0")).join(""); }
async function userFromBearer(req, env, now){
  const h = req.headers.get("Authorization")||""; const m = h.match(/^Bearer\s+([0-9a-f]{64})$/i);
  if (!m) return null;
  const th = await sha256hex(enc.encode(m[1].toLowerCase()));
  const r = await env.DB.prepare("SELECT sub, expires FROM user_sessions WHERE token_hash=?").bind(th).first();
  if (!r || r.expires < now) return null;
  return r.sub;
}
async function authGoogle(req, env, now){
  if (!memLimit("auth:"+(req.headers.get("CF-Connecting-IP")||"x"), 30, 600000, now)) return api({ok:false,error:"rate_limited"},429);
  let body; try { body = await req.json(); } catch { return api({ok:false,error:"bad_json"},400); }
  const p = await verifyGoogleIdToken(body && body.id_token, now);
  if (!p) return api({ok:false,error:"invalid_token"},401);
  const email = typeof p.email === "string" ? p.email.slice(0,320) : null;
  const token = randToken(); const th = await sha256hex(enc.encode(token)); const exp = now + USER_SESSION_DAYS*86400000;
  await env.DB.batch([
    env.DB.prepare("INSERT INTO users(sub,email,created_at) VALUES(?,?,?) ON CONFLICT(sub) DO UPDATE SET email=excluded.email").bind(p.sub, email, now),
    env.DB.prepare("INSERT INTO user_sessions(token_hash,sub,expires) VALUES(?,?,?)").bind(th, p.sub, exp),
    env.DB.prepare("DELETE FROM user_sessions WHERE expires<?").bind(now),
  ]);
  const s = await env.DB.prepare("SELECT updated_at FROM user_settings WHERE sub=?").bind(p.sub).first();
  return api({ok:true, session_token: token, expires_at: iso(exp), email, has_settings: !!s, settings_updated_at: s ? iso(s.updated_at) : null});
}
async function me(req, env, now, path){
  const sub = await userFromBearer(req, env, now);
  if (!sub) return api({ok:false,error:"unauthorized"},401);
  if (path === "/v1/me/settings" && req.method === "GET") {
    const r = await env.DB.prepare("SELECT data, updated_at FROM user_settings WHERE sub=?").bind(sub).first();
    let data = null; if (r) { try { data = JSON.parse(r.data); } catch { data = null; } }
    return api({ok:true, settings: data, updated_at: r ? iso(r.updated_at) : null, updated_at_ms: r ? r.updated_at : null});
  }
  if (path === "/v1/me/settings" && req.method === "PUT") {
    const raw = await req.text();
    if (raw.length > MAX_USER_SETTINGS + 1024) return api({ok:false,error:"too_large"},413);
    let body; try { body = JSON.parse(raw); } catch { return api({ok:false,error:"bad_json"},400); }
    const data = body && body.settings;
    if (!data || typeof data !== "object" || Array.isArray(data)) return api({ok:false,error:"bad_settings"},400);
    const s = JSON.stringify(data);
    if (enc.encode(s).length > MAX_USER_SETTINGS) return api({ok:false,error:"too_large"},413);
    await env.DB.prepare("INSERT INTO user_settings(sub,data,updated_at) VALUES(?,?,?) ON CONFLICT(sub) DO UPDATE SET data=excluded.data, updated_at=excluded.updated_at").bind(sub, s, now).run();
    return api({ok:true, updated_at: iso(now), updated_at_ms: now});
  }
  if (path === "/v1/me/notes" && req.method === "GET") {   // v3.9 «ملاحظاتي»
    const r = await env.DB.prepare("SELECT data, updated_at FROM user_notes WHERE sub=?").bind(sub).first();
    let data = null; if (r) { try { data = JSON.parse(r.data); } catch { data = null; } }
    return api({ok:true, notes: data, updated_at: r ? iso(r.updated_at) : null, updated_at_ms: r ? r.updated_at : null});
  }
  if (path === "/v1/me/notes" && req.method === "PUT") {
    const raw = await req.text();
    if (raw.length > MAX_USER_NOTES + 1024) return api({ok:false,error:"too_large"},413);
    let body; try { body = JSON.parse(raw); } catch { return api({ok:false,error:"bad_json"},400); }
    const data = body && body.notes;
    if (!data || typeof data !== "object" || Array.isArray(data) || !Array.isArray(data.items)) return api({ok:false,error:"bad_notes"},400);
    const s = JSON.stringify(data);
    if (enc.encode(s).length > MAX_USER_NOTES) return api({ok:false,error:"too_large"},413);
    await env.DB.prepare("INSERT INTO user_notes(sub,data,updated_at) VALUES(?,?,?) ON CONFLICT(sub) DO UPDATE SET data=excluded.data, updated_at=excluded.updated_at").bind(sub, s, now).run();
    return api({ok:true, updated_at: iso(now), updated_at_ms: now});
  }
  if (path === "/v1/me" && req.method === "GET") {
    const u = await env.DB.prepare("SELECT email, created_at FROM users WHERE sub=?").bind(sub).first();
    return api({ok:true, email: u ? u.email : null, created_at: u ? iso(u.created_at) : null});
  }
  if (path === "/v1/me" && req.method === "DELETE") {
    // v6.3 (Nov 2 2026): «حذف حسابي» also deletes everything the account has in «صفحات» / «ذكرني» (see pagesDeleteAccount)
    let pages = null; try { await ensureSchema(env); pages = await pagesDeleteAccount(env, sub); } catch (e) { console.log("pages delete failed", e && e.message); return api({ok:false,error:"delete_failed"},500); }
    await env.DB.batch([
      env.DB.prepare("DELETE FROM user_settings WHERE sub=?").bind(sub),
      env.DB.prepare("DELETE FROM user_notes WHERE sub=?").bind(sub),
      env.DB.prepare("DELETE FROM user_sessions WHERE sub=?").bind(sub),
      env.DB.prepare("DELETE FROM users WHERE sub=?").bind(sub),
    ]);
    return api({ok:true, deleted:true, pages_deleted:true, removed: pages});
  }
  if (path === "/v1/me/logout" && req.method === "POST") {
    const h = (req.headers.get("Authorization")||"").replace(/^Bearer\s+/i,"").toLowerCase();
    await env.DB.prepare("DELETE FROM user_sessions WHERE token_hash=?").bind(await sha256hex(enc.encode(h))).run();
    return api({ok:true});
  }
  return api({ok:false,error:"not_found"},404);
}

// ---------- v5.4 «ذكرني» stories (app 4.9.4+: iOS b43 / Android vc54). ADDITIVE. ----------
// A story = a photo (JPEG/PNG ≤ 450 KB, stored base64 in D1 story_media like «صفحات» page_images) or a text on one of 6 backgrounds.
// Visible to everyone for exactly 24 h (every read filters expires_at > now); expired rows + media are deleted on read (throttled) and by scheduled().
// Reactions heart / like / love («عجبني»): one per account per story, changeable or removable. Replies are PRIVATE: only the poster reads them (GET /v1/stories/mine).
// ≥ 3 reports → auto-hidden until the owner reviews it in the panel. Flag "stories_enabled" (flags table) turns the feature off; no row = on.
const STORY_TTL = 86400000, STORY_MAX_PER_DAY = 2, STORY_REPLY_MAX = 300, STORY_TEXT_MAX = 500, STORY_CAPTION_MAX = 200;
const STORY_IMG_MAX = 1200000 /* v5.5: was 450 KB */, STORY_HIDE_REPORTS = 3, STORY_BGS = 6, STORY_REACTIONS = ["heart","like","love"];
const STORY_SCHEMA = [
 `CREATE TABLE IF NOT EXISTS stories (id INTEGER PRIMARY KEY AUTOINCREMENT, sub TEXT NOT NULL, kind TEXT NOT NULL, body TEXT NOT NULL DEFAULT '', bg INTEGER NOT NULL DEFAULT 0, media_id TEXT, w INTEGER, h INTEGER, created_at INTEGER NOT NULL, expires_at INTEGER NOT NULL, hidden INTEGER NOT NULL DEFAULT 0, removed INTEGER NOT NULL DEFAULT 0, reviewed INTEGER NOT NULL DEFAULT 0)`,
 `CREATE INDEX IF NOT EXISTS idx_stories_exp ON stories(expires_at)`,
 `CREATE INDEX IF NOT EXISTS idx_stories_sub ON stories(sub, created_at)`,
 `CREATE TABLE IF NOT EXISTS story_media (id TEXT PRIMARY KEY, story_id INTEGER, mime TEXT NOT NULL, data TEXT NOT NULL, size INTEGER NOT NULL, created_at INTEGER NOT NULL)`,
 `CREATE INDEX IF NOT EXISTS idx_story_media_story ON story_media(story_id)`,
 `CREATE TABLE IF NOT EXISTS story_views (story_id INTEGER NOT NULL, viewer TEXT NOT NULL, sub TEXT, created_at INTEGER NOT NULL, PRIMARY KEY(story_id, viewer))`,
 `CREATE TABLE IF NOT EXISTS story_reactions (story_id INTEGER NOT NULL, sub TEXT NOT NULL, kind TEXT NOT NULL, created_at INTEGER NOT NULL, PRIMARY KEY(story_id, sub))`,
 `CREATE TABLE IF NOT EXISTS story_replies (id INTEGER PRIMARY KEY AUTOINCREMENT, story_id INTEGER NOT NULL, sub TEXT NOT NULL, body TEXT NOT NULL, created_at INTEGER NOT NULL)`,
 `CREATE INDEX IF NOT EXISTS idx_story_replies ON story_replies(story_id, id)`,
 `CREATE TABLE IF NOT EXISTS story_reports (story_id INTEGER NOT NULL, reporter TEXT NOT NULL, reason TEXT, created_at INTEGER NOT NULL, PRIMARY KEY(story_id, reporter))`,
];
let storySchemaReady = false;
async function storiesSchema(env){ if (storySchemaReady) return; await env.DB.batch(STORY_SCHEMA.map(s => env.DB.prepare(s))); storySchemaReady = true; }
async function storiesOn(env){ const r = await env.DB.prepare("SELECT enabled FROM flags WHERE key='stories_enabled'").first(); return r ? !!r.enabled : true; }
// Bad-word filter for stories and replies (the «صفحات» posts have none; this list is stories-only). Normalised Arabic (no tashkeel/tatweel, unified alef/ya/ta marbuta).
const STORY_BAD_SUB = ["شرموط","قحب","منيوك","منيوج","كسمك","كسختك","كس امك","كس اختك","انيكك","نيكك","ينيك","معرص","متناك","عاهره","fuck","porn","pussy","bitch","asshole","motherf","xxx"];
const STORY_BAD_TOK = new Set(["نيك","زب","زبي","كس","طيز","عرص","خول","لوطي","منيك","شاذ","sex","dick","cock","shit","slut","whore","nude","nudes","cunt"]);
function storyNorm(t){ return String(t||"").toLowerCase().replace(/[\u064B-\u065F\u0670\u0640]/g,"").replace(/[إأآٱ]/g,"ا").replace(/ى/g,"ي").replace(/ة/g,"ه").replace(/[ؤ]/g,"و").replace(/[ئ]/g,"ي"); }
function storyBad(t){
  const n = storyNorm(t); const flat = n.replace(/[^a-z\u0621-\u064A ]+/g," ").replace(/\s+/g," ");
  if (STORY_BAD_SUB.some(w => flat.includes(storyNorm(w)))) return true;
  return flat.split(" ").some(w => w && STORY_BAD_TOK.has(w));
}
const STORY_ERR_AR = { stories_disabled:"«ذكرني» متوقف حالياً", too_many_stories:"تقدر تنشر قصتين بس كل ٢٤ ساعة", bad_words:"النص فيه كلمات غير لائقة", too_long:"النص طويل", empty:"اكتب شي أول", own_story:"هذي قصتك", gone:"القصة انتهت أو انحذفت", profile_required:"أنشئ ملفك (اسم وصورة) أول", terms_required:"لازم توافق على شروط النشر أول", blocked:"تم إيقاف النشر لهذا الحساب", unauthorized:"سجّل دخولك أول", image_too_big:"الصورة كبيرة", bad_image:"صورة غير صالحة", too_many_replies:"رديت كثير، جرّب بعد شوي" };
const sErr = (e, code) => api({ok:false, error:e, message: STORY_ERR_AR[e] || null}, code);
let storyLastClean = 0;
async function storiesCleanup(env, now, force){
  if (!force && now - storyLastClean < 300000) return 0;
  storyLastClean = now;
  const ids = (await env.DB.prepare("SELECT id FROM stories WHERE expires_at<=? LIMIT 300").bind(now).all()).results.map(r => r.id);
  if (ids.length) {
    const qs = ids.map(()=>"?").join(",");
    await env.DB.batch([
      env.DB.prepare("DELETE FROM story_media WHERE story_id IN ("+qs+")").bind(...ids),
      env.DB.prepare("DELETE FROM story_views WHERE story_id IN ("+qs+")").bind(...ids),
      env.DB.prepare("DELETE FROM story_reactions WHERE story_id IN ("+qs+")").bind(...ids),
      env.DB.prepare("DELETE FROM story_replies WHERE story_id IN ("+qs+")").bind(...ids),
      env.DB.prepare("DELETE FROM story_reports WHERE story_id IN ("+qs+")").bind(...ids),
      env.DB.prepare("DELETE FROM stories WHERE id IN ("+qs+")").bind(...ids),
    ]);
  }
  await env.DB.prepare("DELETE FROM story_media WHERE story_id IS NULL AND created_at<?").bind(now - 3600000).run();
  return ids.length;
}
async function storyDelete(env, id){   // hard delete (panel, account deletion)
  await env.DB.batch([
    env.DB.prepare("DELETE FROM story_media WHERE story_id=?").bind(id), env.DB.prepare("DELETE FROM story_views WHERE story_id=?").bind(id),
    env.DB.prepare("DELETE FROM story_reactions WHERE story_id=?").bind(id), env.DB.prepare("DELETE FROM story_replies WHERE story_id=?").bind(id),
    env.DB.prepare("DELETE FROM story_reports WHERE story_id=?").bind(id), env.DB.prepare("DELETE FROM stories WHERE id=?").bind(id) ]);
}
async function storyTombstone(env, id){   // content gone at once; the row stays until expiry so the 10-a-day count holds
  await env.DB.batch([ env.DB.prepare("UPDATE stories SET removed=1, body='', media_id=NULL WHERE id=?").bind(id),
    env.DB.prepare("DELETE FROM story_media WHERE story_id=?").bind(id), env.DB.prepare("DELETE FROM story_views WHERE story_id=?").bind(id),
    env.DB.prepare("DELETE FROM story_reactions WHERE story_id=?").bind(id), env.DB.prepare("DELETE FROM story_replies WHERE story_id=?").bind(id), env.DB.prepare("DELETE FROM story_reports WHERE story_id=?").bind(id) ]);
}
async function storiesDeleteBySub(env, sub){
  await storiesSchema(env);
  for (const r of (await env.DB.prepare("SELECT id FROM stories WHERE sub=?").bind(sub).all()).results) await storyDelete(env, r.id);
  await env.DB.batch([ env.DB.prepare("DELETE FROM story_reactions WHERE sub=?").bind(sub), env.DB.prepare("DELETE FROM story_replies WHERE sub=?").bind(sub),
    env.DB.prepare("DELETE FROM story_views WHERE sub=?").bind(sub), env.DB.prepare("DELETE FROM story_reports WHERE reporter=?").bind("u:"+sub) ]);
}
function storyItemOut(s, origin){
  const o = { id:s.id, kind:s.kind, text:s.body||"", bg: s.bg||0, at: iso(s.created_at), expires_at: iso(s.expires_at) };
  if (s.media_id) { o.image = origin + "/v1/stories/img/" + s.media_id; o.w = s.w||null; o.h = s.h||null; }
  return o;
}
function storyAuthorOut(r, origin){ return ugcUserOut({uid:r.uid, name:r.name, photo:r.photo, verified:r.verified, tier:r.tier}, origin); }
async function storyViewerKey(req, env, now, url, b){
  const sub = await userFromBearer(req, env, now);
  if (sub) return { sub, key: "u:"+sub };
  const dev = String((b && b.device_id) || url.searchParams.get("device_id") || "");
  return { sub:null, key: DEV_RE.test(dev) ? "d:"+(await sha256hex(enc.encode(dev))).slice(0,24) : null };
}
async function storyActive(env, id, now){
  return await env.DB.prepare("SELECT s.*, u.blocked AS ublocked FROM stories s LEFT JOIN page_users u ON u.sub=s.sub WHERE s.id=? AND s.expires_at>? AND s.removed=0").bind(id, now).first();
}
async function storiesPublic(req, env, now, url, path){
  await storiesSchema(env);
  const addr = req.headers.get("CF-Connecting-IP") || "x";
  if (!memLimit("st:"+addr, 240, 60000, now)) return sErr("rate_limited", 429);
  const im = path.match(/^\/v1\/stories\/img\/([A-Za-z0-9_-]{8,40})$/);
  if (im && req.method === "GET") {
    const r = await env.DB.prepare("SELECT m.mime, m.data, s.expires_at, s.removed FROM story_media m JOIN stories s ON s.id=m.story_id WHERE m.id=?").bind(im[1]).first();
    if (!r || r.removed || r.expires_at <= now) return new Response("Not found", {status:404, headers:CORS});
    return new Response(unb64(r.data), {status:200, headers:{...CORS, "Content-Type": r.mime, "Cache-Control":"private, max-age="+Math.max(60, Math.floor((r.expires_at-now)/1000))}});
  }
  let b = {};
  if (req.method === "POST") { try { b = await req.json(); } catch { return sErr("bad_json", 400); } if (!b || typeof b !== "object") b = {}; }
  const on = await storiesOn(env);
  if (path === "/v1/stories" && req.method === "GET") {
    if (!on) return api({ok:true, enabled:false, groups:[]});
    await storiesCleanup(env, now, false);
    const vw = await storyViewerKey(req, env, now, url, null);
    const rows = (await env.DB.prepare(`SELECT s.*, u.uid, u.name, u.photo, u.verified, u.tier FROM stories s JOIN page_users u ON u.sub=s.sub
      WHERE s.expires_at>? AND s.removed=0 AND u.blocked=0 AND (s.hidden=0 OR s.sub=?) ORDER BY s.id ASC LIMIT 600`).bind(now, vw.sub || "-").all()).results;
    const ids = rows.map(r => r.id); const seen = new Set(), mine = new Map(), stats = new Map();
    if (ids.length && vw.key) {
      const qs = ids.map(()=>"?").join(",");
      for (const x of (await env.DB.prepare("SELECT story_id FROM story_views WHERE viewer=? AND story_id IN ("+qs+")").bind(vw.key, ...ids).all()).results) seen.add(x.story_id);
      if (vw.sub) for (const x of (await env.DB.prepare("SELECT story_id, kind FROM story_reactions WHERE sub=? AND story_id IN ("+qs+")").bind(vw.sub, ...ids).all()).results) mine.set(x.story_id, x.kind);
    }
    const myIds = vw.sub ? rows.filter(r => r.sub === vw.sub).map(r => r.id) : [];
    if (myIds.length) {
      const qs = myIds.map(()=>"?").join(",");
      for (const id of myIds) stats.set(id, {views:0, reactions:{heart:0, like:0, love:0}, replies:0});
      for (const x of (await env.DB.prepare("SELECT story_id, COUNT(*) n FROM story_views WHERE story_id IN ("+qs+") GROUP BY story_id").bind(...myIds).all()).results) stats.get(x.story_id).views = x.n;
      for (const x of (await env.DB.prepare("SELECT story_id, kind, COUNT(*) n FROM story_reactions WHERE story_id IN ("+qs+") GROUP BY story_id, kind").bind(...myIds).all()).results) { const st = stats.get(x.story_id); if (st.reactions[x.kind] != null) st.reactions[x.kind] = x.n; }
      for (const x of (await env.DB.prepare("SELECT story_id, COUNT(*) n FROM story_replies WHERE story_id IN ("+qs+") GROUP BY story_id").bind(...myIds).all()).results) stats.get(x.story_id).replies = x.n;
    }
    const groups = new Map();
    for (const r of rows) {
      let g = groups.get(r.sub);
      if (!g) { g = { author: storyAuthorOut(r, url.origin), mine: r.sub === vw.sub, items: [], latest: 0 }; groups.set(r.sub, g); }
      const it = storyItemOut(r, url.origin); it.seen = seen.has(r.id) || g.mine; it.my_reaction = mine.get(r.id) || null;
      if (g.mine) { it.stats = stats.get(r.id) || null; if (r.hidden) it.hidden = true; }
      g.items.push(it); g.latest = Math.max(g.latest, r.created_at);
    }
    const out = [...groups.values()].map(g => ({ author:g.author, mine:g.mine, all_seen: g.items.every(i => i.seen), latest_at: iso(g.latest), items:g.items, _l:g.latest }));
    out.sort((a,b) => (b.mine - a.mine) || (a.all_seen - b.all_seen) || (b._l - a._l));
    out.forEach(g => delete g._l);
    return api({ok:true, enabled:true, server_time: iso(now), ttl_hours:24, max_per_day: STORY_MAX_PER_DAY, reply_max: STORY_REPLY_MAX, bgs: STORY_BGS, groups: out});
  }
  // everything below needs the account (a viewing guest may only mark views)
  const sm = path.match(/^\/v1\/stories\/(\d+)\/(view|react|reply|report|delete)$/);
  if (sm && sm[2] === "view" && req.method === "POST") {
    if (!on) return sErr("stories_disabled", 403);
    const id = parseInt(sm[1],10); const s = await storyActive(env, id, now);
    const vw = await storyViewerKey(req, env, now, url, b);
    if (!s || s.ublocked || (s.hidden && !(vw.sub && vw.sub === s.sub))) return sErr("gone", 404);
    if (!vw.key) return sErr("bad_device", 400);
    if (vw.sub && vw.sub === s.sub) return api({ok:true, own:true});
    await env.DB.prepare("INSERT INTO story_views(story_id,viewer,sub,created_at) VALUES(?,?,?,?) ON CONFLICT DO NOTHING").bind(id, vw.key, vw.sub, now).run();
    return api({ok:true});
  }
  const sub = await userFromBearer(req, env, now);
  if (!sub) return sErr("unauthorized", 401);
  if (!memLimit("stw:"+sub, 90, 60000, now)) return sErr("rate_limited", 429);
  const u = await env.DB.prepare("SELECT * FROM page_users WHERE sub=?").bind(sub).first();
  if (path === "/v1/stories/mine" && req.method === "GET") {
    const rows = (await env.DB.prepare("SELECT * FROM stories WHERE sub=? AND expires_at>? AND removed=0 ORDER BY id ASC").bind(sub, now).all()).results;
    const ids = rows.map(r => r.id); const per = new Map(ids.map(i => [i, {views:[], guest_views:0, reactions:[], replies:[]}]));
    if (ids.length) {
      const qs = ids.map(()=>"?").join(","); const people = new Map();
      const vs = (await env.DB.prepare("SELECT story_id, viewer, sub, created_at FROM story_views WHERE story_id IN ("+qs+") ORDER BY created_at DESC").bind(...ids).all()).results;
      const rs = (await env.DB.prepare("SELECT story_id, sub, kind, created_at FROM story_reactions WHERE story_id IN ("+qs+") ORDER BY created_at DESC").bind(...ids).all()).results;
      const ps = (await env.DB.prepare("SELECT id, story_id, sub, body, created_at FROM story_replies WHERE story_id IN ("+qs+") ORDER BY id ASC").bind(...ids).all()).results;
      const subs = [...new Set([...vs.map(x=>x.sub), ...rs.map(x=>x.sub), ...ps.map(x=>x.sub)].filter(Boolean))];
      for (let i = 0; i < subs.length; i += 80) { const part = subs.slice(i, i+80); for (const pu of (await env.DB.prepare("SELECT * FROM page_users WHERE sub IN ("+part.map(()=>"?").join(",")+")").bind(...part).all()).results) people.set(pu.sub, pu); }
      const who = s => { const pu = people.get(s); return pu ? ugcUserOut(pu, url.origin) : { uid:null, name:"مستخدم", photo:null, verified:false, tier:0, tier_name:null, badge_color:null }; };
      for (const x of vs) { const e = per.get(x.story_id); if (x.sub) e.views.push({ user: who(x.sub), at: iso(x.created_at) }); else e.guest_views++; }
      for (const x of rs) per.get(x.story_id).reactions.push({ user: who(x.sub), kind: x.kind, at: iso(x.created_at) });
      for (const x of ps) per.get(x.story_id).replies.push({ id: x.id, user: who(x.sub), text: x.body, at: iso(x.created_at) });
    }
    return api({ok:true, stories: rows.map(r => { const e = per.get(r.id); const it = storyItemOut(r, url.origin); if (r.hidden) it.hidden = true;
      const rc = {heart:0, like:0, love:0}; for (const x of e.reactions) if (rc[x.kind] != null) rc[x.kind]++;
      return {...it, views_total: e.views.length + e.guest_views, guest_views: e.guest_views, views: e.views, reaction_counts: rc, reactions: e.reactions, replies: e.replies}; })});
  }
  if (path === "/v1/stories" && req.method === "POST") {
    if (!on) return sErr("stories_disabled", 403);
    if (u && u.blocked) return sErr("blocked", 403);
    if (!u || !u.name || !u.photo) return sErr("profile_required", 403);
    if (b.accept_terms === true) { const t = await getTerms(env); await env.DB.prepare("INSERT INTO page_terms(sub,accepted_at,version) VALUES(?,?,?) ON CONFLICT(sub) DO NOTHING").bind(sub, now, t.version).run(); }
    const tacc = await env.DB.prepare("SELECT accepted_at FROM page_terms WHERE sub=?").bind(sub).first();
    if (!tacc) return sErr("terms_required", 403);
    const n = await env.DB.prepare("SELECT COUNT(*) AS n FROM stories WHERE sub=? AND created_at>?").bind(sub, now - STORY_TTL).first();
    if ((n && n.n || 0) >= STORY_MAX_PER_DAY) { const o0 = await env.DB.prepare("SELECT MIN(created_at) AS t FROM stories WHERE sub=? AND created_at>?").bind(sub, now - STORY_TTL).first(); const ra = o0 && o0.t ? Math.max(60, Math.ceil((o0.t + STORY_TTL - now)/1000)) : 3600; return api({ok:false, error:"story_daily_limit" /* b43/vc54 hardcode «١٠» for too_many_stories; an unknown code makes them show this Arabic message; b44/vc55 read max_per_day */, message: STORY_ERR_AR.too_many_stories, max_per_day: STORY_MAX_PER_DAY, left_today: 0, retry_after: ra}, 429, {"Retry-After": String(ra)}); }
    const kind = b.kind === "image" ? "image" : b.kind === "text" ? "text" : null;
    if (!kind) return sErr("bad_kind", 400);
    const raw = String(b.text==null?"":b.text).replace(/\u0000/g,"").trim();
    const max = kind === "text" ? STORY_TEXT_MAX : STORY_CAPTION_MAX;
    if ([...raw].length > max) return sErr("too_long", 400);
    if (kind === "text" && !raw) return sErr("empty", 400);
    if (raw && storyBad(raw)) return sErr("bad_words", 400);
    const bg = Math.max(0, Math.min(STORY_BGS-1, parseInt(b.bg,10)||0));
    let media = null, w = null, h = null;
    if (kind === "image") {
      const img = b.image && typeof b.image === "object" ? b.image : {};
      let bytes; try { bytes = unb64(String(img.data||"").replace(/^data:[^,]*,/,"")); } catch { return sErr("bad_image", 400); }
      if (!bytes.length) return sErr("bad_image", 400);
      if (bytes.length > STORY_IMG_MAX) return sErr("image_too_big", 413);
      const jpg = bytes[0]===0xFF && bytes[1]===0xD8, png = bytes[0]===0x89 && bytes[1]===0x50;
      if (!jpg && !png) return sErr("bad_image", 400);
      media = b64(crypto.getRandomValues(new Uint8Array(12))).replace(/[+/=]/g, c => ({"+":"-","/":"_","=":""}[c]));
      w = Math.max(0, Math.min(10000, parseInt(img.w,10)||0)) || null; h = Math.max(0, Math.min(10000, parseInt(img.h,10)||0)) || null;
      await env.DB.prepare("INSERT INTO story_media(id,story_id,mime,data,size,created_at) VALUES(?,NULL,?,?,?,?)").bind(media, jpg ? "image/jpeg" : "image/png", b64(bytes), bytes.length, now).run();
    }
    const row = await env.DB.prepare("INSERT INTO stories(sub,kind,body,bg,media_id,w,h,created_at,expires_at) VALUES(?,?,?,?,?,?,?,?,?) RETURNING *").bind(sub, kind, raw, kind === "text" ? bg : 0, media, w, h, now, now + STORY_TTL).first();
    if (media) await env.DB.prepare("UPDATE story_media SET story_id=? WHERE id=?").bind(row.id, media).run();
    return api({ok:true, story: storyItemOut(row, url.origin), left_today: STORY_MAX_PER_DAY - (n && n.n || 0) - 1});
  }
  if (!sm || req.method !== "POST") return sErr("not_found", 404);
  const id = parseInt(sm[1],10); const s = await storyActive(env, id, now);
  if (sm[2] === "delete") {
    if (!s || s.sub !== sub) return sErr("gone", 404);
    await storyTombstone(env, id);
    return api({ok:true});
  }
  if (!on) return sErr("stories_disabled", 403);
  if (!s || s.ublocked || s.hidden) return sErr("gone", 404);
  if (s.sub === sub) return sErr("own_story", 400);
  if (sm[2] === "report") {
    const reason = clip(b.reason, 200) || null;
    await env.DB.prepare("INSERT INTO story_reports(story_id,reporter,reason,created_at) VALUES(?,?,?,?) ON CONFLICT DO NOTHING").bind(id, "u:"+sub, reason, now).run();
    const c = await env.DB.prepare("SELECT COUNT(*) AS n FROM story_reports WHERE story_id=?").bind(id).first();
    let hidden = false;
    if ((c && c.n || 0) >= STORY_HIDE_REPORTS && !s.reviewed) { await env.DB.prepare("UPDATE stories SET hidden=1 WHERE id=?").bind(id).run(); hidden = true;
      if (!s.hidden) { const ar = await storyReportsFor(env, id); await modLog(env, { actor:"auto", action:"auto_hide", kind:"story", target_id:id, sub:s.sub, report_ids: ar.ids, reasons: ar.reasons, note:`${STORY_HIDE_REPORTS} بلاغات → مخفية تلقائياً لين المراجعة` }, now); } }
    return api({ok:true, reports: c ? c.n : 1, hidden});
  }
  if (u && u.blocked) return sErr("blocked", 403);
  if (!u || !u.name) return sErr("profile_required", 403);
  if (sm[2] === "react") {
    const k = b.kind == null || b.kind === "" || b.kind === "none" ? null : String(b.kind);
    if (k && !STORY_REACTIONS.includes(k)) return sErr("bad_reaction", 400);
    if (!k) await env.DB.prepare("DELETE FROM story_reactions WHERE story_id=? AND sub=?").bind(id, sub).run();
    else await env.DB.prepare("INSERT INTO story_reactions(story_id,sub,kind,created_at) VALUES(?,?,?,?) ON CONFLICT(story_id,sub) DO UPDATE SET kind=excluded.kind, created_at=excluded.created_at").bind(id, sub, k, now).run();
    await env.DB.prepare("INSERT INTO story_views(story_id,viewer,sub,created_at) VALUES(?,?,?,?) ON CONFLICT DO NOTHING").bind(id, "u:"+sub, sub, now).run();
    return api({ok:true, my_reaction: k});
  }
  if (sm[2] === "reply") {
    const t = String(b.text==null?"":b.text).replace(/\u0000/g,"").trim();
    if (!t) return sErr("empty", 400);
    if ([...t].length > STORY_REPLY_MAX) return sErr("too_long", 400);
    if (storyBad(t)) return sErr("bad_words", 400);
    const rn = await bump(env, "sreply:"+sub+":"+Math.floor(now/3600000), 3600000, now);
    if (rn > 60) return sErr("too_many_replies", 429);
    const row = await env.DB.prepare("INSERT INTO story_replies(story_id,sub,body,created_at) VALUES(?,?,?,?) RETURNING id").bind(id, sub, t, now).first();
    await env.DB.prepare("INSERT INTO story_views(story_id,viewer,sub,created_at) VALUES(?,?,?,?) ON CONFLICT DO NOTHING").bind(id, "u:"+sub, sub, now).run();
    return api({ok:true, reply_id: row ? row.id : null});
  }
  return sErr("not_found", 404);
}
async function adminStories(req, env, now, url, p, b){
  if (!p.startsWith("/stories")) return null;
  await storiesSchema(env);
  if (p === "/stories" && req.method === "GET") {
    const removedOld = await storiesCleanup(env, now, true);
    const rows = (await env.DB.prepare(`SELECT s.*, u.uid, u.name, u.photo, u.verified, u.tier, u.blocked,
      (SELECT COUNT(*) FROM story_reports r WHERE r.story_id=s.id) AS reports, (SELECT COUNT(*) FROM story_views v WHERE v.story_id=s.id) AS views,
      (SELECT COUNT(*) FROM story_reactions x WHERE x.story_id=s.id) AS reactions, (SELECT COUNT(*) FROM story_replies y WHERE y.story_id=s.id) AS replies
      FROM stories s LEFT JOIN page_users u ON u.sub=s.sub WHERE s.expires_at>? AND s.removed=0 ORDER BY s.hidden DESC, reports DESC, s.id DESC LIMIT 500`).bind(now).all()).results;
    const reasons = new Map();
    if (rows.length) { const ids = rows.filter(r => r.reports).map(r => r.id); if (ids.length) for (const x of (await env.DB.prepare("SELECT story_id, reason FROM story_reports WHERE story_id IN ("+ids.map(()=>"?").join(",")+") AND reason IS NOT NULL").bind(...ids).all()).results) { const a = reasons.get(x.story_id) || []; a.push(x.reason); reasons.set(x.story_id, a); } }
    return json({ok:true, enabled: await storiesOn(env), cleaned: removedOld, stories: rows.map(r => ({...storyItemOut(r, url.origin), author: r.uid ? {...storyAuthorOut(r, url.origin), blocked: !!r.blocked} : null,
      hidden: !!r.hidden, reviewed: !!r.reviewed, reports: r.reports, report_reasons: reasons.get(r.id) || [], views: r.views, reactions: r.reactions, replies: r.replies}))});
  }
  if (p === "/stories/delete" && req.method === "POST") {
    const id = parseInt(b.id,10)||0; const s = await env.DB.prepare("SELECT sub, kind, body, hidden FROM stories WHERE id=?").bind(id).first();
    if (!s) return json({ok:false,error:"not_found"},404);
    const srep = await storyReportsFor(env, id);
    await storyTombstone(env, id); if (b.strike !== false) await strike(env, s.sub, "story", now);
    await modLog(env, { actor:"admin", action:"delete", kind:"story", target_id:id, sub:s.sub, report_ids: srep.ids, reasons: srep.reasons, excerpt: (s.kind === "image" ? "[صورة] " : "") + String(s.body||""), note: [clip(b.reason,200), s.hidden ? "كانت مخفية تلقائياً" : ""].filter(Boolean).join(" · ") || null }, now);
    return json({ok:true});
  }
  if (p === "/stories/restore" && req.method === "POST") {   // reviewed and fine: visible again, reports cleared, no more auto-hide for it
    const id = parseInt(b.id,10)||0;
    const r = await env.DB.prepare("UPDATE stories SET hidden=0, reviewed=1 WHERE id=? RETURNING id, sub").bind(id).first();
    if (!r) return json({ok:false,error:"not_found"},404);
    { const rr = await storyReportsFor(env, id); if (rr.ids.length) await modLog(env, { actor:"admin", action:"restore", kind:"story", target_id:id, sub:r.sub, report_ids: rr.ids, reasons: rr.reasons, note:"راجعتها الإدارة وأظهرتها (ما فيها مخالفة)" }, now); }
    await env.DB.prepare("DELETE FROM story_reports WHERE story_id=?").bind(id).run();
    return json({ok:true});
  }
  if (p === "/stories/flag" && req.method === "POST") {
    await env.DB.prepare("INSERT INTO flags(key,enabled,description,updated_at) VALUES('stories_enabled',?,?,?) ON CONFLICT(key) DO UPDATE SET enabled=excluded.enabled, updated_at=excluded.updated_at").bind(b.enabled ? 1 : 0, "«ذكرني» (القصص ٢٤ ساعة) في صفحات", now).run();
    return json({ok:true, enabled: !!b.enabled});
  }
  if (p === "/stories/cleanup" && req.method === "POST") return json({ok:true, removed: await storiesCleanup(env, now, true)});
  return json({ok:false,error:"not_found"},404);
}

// ───────────────────────── v6.2 (app 5.0) «الدال على الخير»: personal share links ─────────────────────────
// Stores only: a 6-char code, two counters, and one-way hashes (SHA-256 with a fixed salt) of app install ids — no names, numbers,
// IPs or locations. "opens" = the link page counted by its own script (link-preview bots don't run scripts), once per browser;
// "installs" = first app launches that arrived carrying the code (deep link / copied code / typed), once per install.
const REF_ALPHA = "23456789ABCDEFGHJKMNPQRSTUVWXYZ";
let refReady = false;
async function refSchema(env){
  if (refReady) return;
  await env.DB.batch([
    env.DB.prepare("CREATE TABLE IF NOT EXISTS refs (code TEXT PRIMARY KEY, owner TEXT UNIQUE NOT NULL, created_at INTEGER NOT NULL, opens INTEGER NOT NULL DEFAULT 0, installs INTEGER NOT NULL DEFAULT 0)"),
    env.DB.prepare("CREATE TABLE IF NOT EXISTS ref_claims (h TEXT PRIMARY KEY, code TEXT NOT NULL, via TEXT, at INTEGER NOT NULL)"),
  ]);
  refReady = true;
}
async function refOn(env){ try { const r = await env.DB.prepare("SELECT enabled FROM flags WHERE key='dal_enabled'").first(); return r ? !!r.enabled : true; } catch { return true; } }
const refHash = async (kind, id) => (await sha256hex(enc.encode("tafaul-ref|" + kind + "|" + String(id)))).slice(0, 32);
const refValid = c => typeof c === "string" && /^[23456789ABCDEFGHJKMNPQRSTUVWXYZ]{6}$/.test(c);
function refNewCode(){ const b = new Uint8Array(6); crypto.getRandomValues(b); return [...b].map(x => REF_ALPHA[x % REF_ALPHA.length]).join(""); }
async function refPublic(req, env, now, url, path){
  await refSchema(env);
  if (!(await refOn(env))) return api({ok:false, error:"disabled"}, 403);
  let b = {}; if (req.method === "POST") { try { b = await req.json(); } catch {} }
  const dev = String(b.device_id || url.searchParams.get("device_id") || "");
  if (path === "/v1/ref/new" && req.method === "POST") {
    if (!/^[0-9a-f-]{16,64}$/i.test(dev)) return api({ok:false, error:"bad_device"}, 400);
    const owner = await refHash("owner", dev.toLowerCase());
    let row = await env.DB.prepare("SELECT code, opens, installs FROM refs WHERE owner=?").bind(owner).first();
    for (let i = 0; !row && i < 6; i++) {
      const code = refNewCode();
      try { await env.DB.prepare("INSERT INTO refs(code, owner, created_at) VALUES(?,?,?)").bind(code, owner, now).run(); row = {code, opens:0, installs:0}; } catch (e) {}
      if (!row) row = await env.DB.prepare("SELECT code, opens, installs FROM refs WHERE owner=?").bind(owner).first();
    }
    if (!row) return api({ok:false, error:"busy"}, 503);
    return api({ok:true, code:row.code, opens:row.opens, installs:row.installs, link: url.origin + "/r/" + row.code});
  }
  if (path === "/v1/ref/open" && req.method === "POST") {
    const code = String(b.code || "").toUpperCase();
    if (!refValid(code)) return api({ok:false, error:"bad_code"}, 400);
    const r = await env.DB.prepare("UPDATE refs SET opens = opens + 1 WHERE code=?").bind(code).run();
    return api({ok:true, counted: !!(r.meta && r.meta.changes)});
  }
  if (path === "/v1/ref/install" && req.method === "POST") {
    const code = String(b.code || "").toUpperCase();
    if (!refValid(code) || !/^[0-9a-f-]{16,64}$/i.test(dev)) return api({ok:false, error:"bad_request"}, 400);
    const row = await env.DB.prepare("SELECT owner FROM refs WHERE code=?").bind(code).first();
    if (!row) return api({ok:false, error:"unknown_code"}, 404);
    if (row.owner === await refHash("owner", dev.toLowerCase())) return api({ok:false, error:"own_code"}, 400);
    const h = await refHash("claim", dev.toLowerCase());
    const via = ["link","clipboard","typed"].includes(b.via) ? b.via : "other";
    const ins = await env.DB.prepare("INSERT OR IGNORE INTO ref_claims(h, code, via, at) VALUES(?,?,?,?)").bind(h, code, via, now).run();
    if (ins.meta && ins.meta.changes) await env.DB.prepare("UPDATE refs SET installs = installs + 1 WHERE code=?").bind(code).run();
    return api({ok:true, counted: !!(ins.meta && ins.meta.changes)});
  }
  return api({ok:false, error:"not_found"}, 404);
}
const REF_DL = { ios: "https://tafaul.sites.tab.bot/", android: "https://tafaul-android.sites.tab.bot/" };
function refPage(code, origin){
  const c = refValid(code) ? code : "";
  return `<!doctype html><html lang="ar" dir="rtl"><head><meta charset="utf-8"><meta name="viewport" content="width=device-width,initial-scale=1">
<title>تفاؤل — صديقك يدعوك</title><meta property="og:title" content="تطبيق تفاؤل — أذكار ومصحف ومسبحة"><meta property="og:description" content="صديقك يدعوك لتحميل تطبيق «تفاؤل» المجاني بدون إعلانات"><meta property="og:image" content="${origin}/ref/icon.png"><meta name="robots" content="noindex">
<style>body{margin:0;font-family:-apple-system,system-ui,"Segoe UI",Tahoma,sans-serif;background:linear-gradient(160deg,#0e6b5c,#14917a 55%,#f2c46d);min-height:100vh;color:#fff;display:flex;align-items:center;justify-content:center}
.c{max-width:420px;width:88%;text-align:center;padding:28px 22px;background:rgba(255,255,255,.12);border:1px solid rgba(255,255,255,.35);border-radius:28px;backdrop-filter:blur(8px)}
img{width:96px;height:96px;border-radius:22px;box-shadow:0 6px 24px rgba(0,0,0,.25)}h1{font-size:28px;margin:14px 0 6px}p{opacity:.92;line-height:1.7;margin:6px 0 18px}
a.b{display:block;margin:10px 0;padding:15px;border-radius:16px;background:#fff;color:#0e6b5c;font-weight:800;font-size:18px;text-decoration:none}a.o{background:transparent;color:#fff;border:1.5px solid rgba(255,255,255,.7);font-size:15px}
small{display:block;opacity:.8;margin-top:12px;font-size:12px;line-height:1.6}</style></head><body><div class="c">
<img src="/ref/icon.png" alt="تفاؤل"><h1>تفاؤل</h1><p>صديقك يدعوك لتحميل تطبيق «تفاؤل»: أذكار، مصحف بصوت العفاسي، مسبحة، ومواقيت الصلاة — مجاني وبدون إعلانات</p>
<a class="b" id="i" href="${REF_DL.ios}">تحميل للآيفون</a><a class="b" id="a" href="${REF_DL.android}">تحميل للأندرويد</a>
${c ? `<a class="b o" href="tafaul://dal/${c}">عندي التطبيق — افتحه</a>` : ""}
<small>${c ? `رمز صديقك: <b>${c}</b> — إذا ما انحسب تلقائيًا، اكتبه في التطبيق: «الدال على الخير».` : ""}</small></div>
<script>(function(){var c=${JSON.stringify(c)};if(!c)return;try{var k="tafaul_ref_"+c;if(!localStorage.getItem(k)){localStorage.setItem(k,"1");fetch("/v1/ref/open",{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({code:c}),keepalive:true});}}catch(e){}
function cp(){try{navigator.clipboard&&navigator.clipboard.writeText(location.origin+"/r/"+c+"#tafaul-ref:"+c)}catch(e){}}document.getElementById("i").addEventListener("click",cp);document.getElementById("a").addEventListener("click",cp);
var u=navigator.userAgent||"";if(/iPhone|iPad|iPod/.test(u))document.getElementById("a").style.display="none";else if(/Android/.test(u))document.getElementById("i").style.display="none";})();</script></body></html>`;
}


// ---------- v7.0 (Nov 2 2026, السالمي «احذف صفحات وتسجيل الدخول واحذف كل بيانات المستخدمين … وخلي كل شي في الجوال») ----------
// NO ACCOUNTS / NO USER DATA. «صفحات», «ذكرني», comments, Google sign-in, settings/notes sync and the in-app chat are CLOSED for every
// app version. Nothing a user writes is stored any more. What still reaches the server: the anonymous install ping (random install id,
// version, language, platform, country), usage seconds, and the «الدال على الخير» counters (hashed ids). Live 4.8 behaviour:
//   sign-in → refused (the app says it couldn't sign in and carries on as a guest); /v1/me* → 401 (the app signs out LOCALLY and keeps every
//   setting and note on the phone); «حذف حسابي» → 200 (nothing left to delete); «صفحات» feed → 200 with no posts + a closing note in the bio;
//   every write → 410 with an Arabic message; stories → enabled:false; chat → one fixed reply pointing to the Telegram channel, sends refused.
const NO_USER_DATA = true;
const ND_TG = "https://t.me/tafaulapp";
const ND_MSG_PAGES = "توقفت «صفحات» نهائيًا 🤍 التطبيق صار بدون حسابات، وكل بياناتك محفوظة على جوالك فقط.";
// Nov 3 2026 (السالمي 9:03 AM «اي سويه كذا»): 4.8 clients opening «صفحات» see ONE official post (no author = official) with the closing announcement.
const ND_PAGES_POST_TEXT = "السلام عليكم ورحمة الله وبركاته 🌿\n\nأحبابنا مستخدمي تطبيق تفاؤل، نبغى نبلغكم إننا ألغينا قسم «صفحات» وتسجيل الدخول بالحسابات، حرصاً على خصوصيتكم وراحتكم.\n\n• تم حذف جميع الحسابات والمنشورات والتعليقات والصور نهائياً من الخادم، وما احتفظنا بأي نسخة منها\n• التطبيق الحين يشتغل بدون حساب، وكل بياناتك (ختمتك، أذكارك، ملاحظاتك) محفوظة في جوالك فقط\n• كل الميزات باقية وتشتغل بدون إنترنت\n\nوبدال «صفحات» أضفنا «الإقلاع» لمساعدتك تترك العادات السيئة 💪\n\nلأي استفسار أو اقتراح تواصل معنا على قناة تفاؤل:\nhttps://t.me/tafaulapp\n\nجزاكم الله خير على ثقتكم 🤍\nفريق تفاؤل";
const ND_PAGES_POST_AT = Date.UTC(2026, 10, 3, 6, 0, 0);
function ndPagesPost(){ return { id:999999, text: ND_PAGES_POST_TEXT, images:[], published:true, at: iso(ND_PAGES_POST_AT), updated_at: iso(ND_PAGES_POST_AT), video:null, likes:0, liked:false, comments:0, lang:"ar" }; }
const ND_MSG_LOGIN = "تسجيل الدخول توقف نهائيًا. التطبيق صار بدون حسابات، وكل إعداداتك وملاحظاتك محفوظة على جوالك فقط.";
const ND_MSG_CHAT = "للتواصل معنا راسلنا على قناة تفاؤل في تيليجرام: " + ND_TG;
const ND_CHAT_AT = Date.UTC(2026, 10, 2, 19, 30);
// Every table that ever held something a person typed, uploaded or signed in with. Wiped by POST /admin/api/nodata/wipe.
const ND_TABLES = ["users","user_settings","user_notes","user_sessions",
  "page_users","page_posts","page_post_author","page_post_log","page_comments","page_likes","page_reports","page_strikes","page_terms",
  "page_translations","page_user_uploads","page_verify_requests","page_images","page_attempts","moderation_log",
  "stories","story_media","story_reactions","story_replies","story_reports","story_views",
  "chat_threads","chat_msgs","rl"];
const ND_KEEP = ["installs","act_day","act_hour","refs","ref_claims","flags","settings","messages","packs","sessions"];
function ndClosed(error, message){ return api({ok:false, error, message, closed:true}, 410); }
async function noDataRoute(req, env, now, url, path){
  if (path === "/v1/auth/google") return ndClosed("accounts_closed", ND_MSG_LOGIN);
  if (path === "/v1/me" || path.startsWith("/v1/me/")) {
    if (path === "/v1/me" && req.method === "DELETE") return api({ok:true, deleted:true, pages_deleted:true, closed:true});
    if (path === "/v1/me/logout") return api({ok:true, closed:true});
    return api({ok:false, error:"unauthorized", message: ND_MSG_LOGIN, closed:true}, 401);
  }
  if (path === "/v1/pages" && req.method === "GET") {
    let prof = { name:"تفاؤل", bio: ND_MSG_PAGES, verified:true };
    try { const p = await pagesProfile(env); prof = { ...p, bio: ND_MSG_PAGES }; } catch {}
    return api({ok:true, closed:true, profile: prof, posts: [ndPagesPost()]}, 200, {"Cache-Control":"no-store"});
  }
  if (path.startsWith("/v1/pages/img/") || path.startsWith("/v1/stories/img/")) return new Response("Not found", {status:404, headers:CORS});
  if (path.startsWith("/v1/pages/")) return ndClosed("pages_closed", ND_MSG_PAGES);
  if (path === "/v1/stories" && req.method === "GET") return api({ok:true, enabled:false, closed:true, groups:[]});
  if (path === "/v1/stories/mine" && req.method === "GET") return api({ok:true, enabled:false, closed:true, stories:[]});
  if (path === "/v1/stories" || path.startsWith("/v1/stories/")) return ndClosed("stories_closed", ND_MSG_PAGES);
  if (path === "/v1/chat" && req.method === "GET") {
    if (url.searchParams.get("peek") === "1") return api({ok:true, exists:true, unread:0, updated_at: iso(ND_CHAT_AT), closed:true});
    return api({ok:true, exists:true, name:null, unread:0, closed:true, telegram: ND_TG,
      messages:[{ id:1, from:"admin", type:null, body: ND_MSG_CHAT, at: iso(ND_CHAT_AT) }]});
  }
  if (path === "/v1/chat" || path.startsWith("/v1/chat/")) return ndClosed("chat_closed", ND_MSG_CHAT);
  return null;
}
async function ndCensus(env){
  const out = {}; for (const t of [...ND_TABLES, ...ND_KEEP]) { try { const r = await env.DB.prepare("SELECT COUNT(*) AS n FROM "+t).first(); out[t] = r ? r.n : 0; } catch (e) { out[t] = "missing"; } }
  let keys = []; try { keys = (await env.DB.prepare("SELECT key, length(value) AS len FROM settings ORDER BY key").all()).results; } catch {}
  return { tables: out, settings_keys: keys };
}
async function ndWipe(env){
  try { await storiesSchema(env); } catch {}
  const before = await ndCensus(env); const done = {};
  for (const t of ND_TABLES) { try { const r = await env.DB.prepare("DELETE FROM "+t).run(); done[t] = (r && r.meta && r.meta.changes) || 0; } catch (e) { done[t] = "missing"; } }
  const after = await ndCensus(env);
  return { before: before.tables, deleted: done, after: after.tables };
}

export default {
  async fetch(req, env) {
    const url = new URL(req.url);
    const now = Date.now();
    const path = url.pathname;
    try {
      if (path.startsWith("/v1/")) {
        if (req.method === "OPTIONS") return new Response(null, {status:204, headers:CORS});
        await ensureSchema(env);
        if (path === "/v1/ping" && req.method === "POST") return await ping(req, env, now);
        if (path === "/v1/session" && req.method === "POST") return await sessionReport(req, env, now);
        if (path === "/v1/config" && req.method === "GET") return await config(req, env, now, url);
        if (path === "/v1/countries" && req.method === "GET") return await countries(req, env, now);
        const m = path.match(/^\/v1\/pack\/([a-z0-9_-]+)$/);
        if (m && req.method === "GET") return await pack(env, m[1]);
        if (NO_USER_DATA) { const nd = await noDataRoute(req, env, now, url, path); if (nd) return nd; }   // v7.0 no accounts / no user data
        if (path === "/v1/auth/google" && req.method === "POST") return await authGoogle(req, env, now);
        if (path === "/v1/me" || path.startsWith("/v1/me/")) return await me(req, env, now, path);
        if (path === "/v1/chat" || path.startsWith("/v1/chat/")) return await chatPublic(req, env, now, url, path);
        if (path === "/v1/stories" || path.startsWith("/v1/stories/")) return await storiesPublic(req, env, now, url, path);   // v5.4 «ذكرني»
        if (path.startsWith("/v1/ref/")) return await refPublic(req, env, now, url, path);   // v6.2 «الدال على الخير»
        if (path === "/v1/pages" || path.startsWith("/v1/pages/")) {
          // v4.8.1 diagnostic (additive): log «صفحات» write attempts (likes, comments, reports…) — last 500 kept
          const logIt = req.method === "POST" || req.method === "DELETE" || /comments/.test(path);
          if (!logIt) return await pagesPublic(req, env, now, url, path);
          let peek = {}; try { const t = await req.clone().text(); if (t && t.length < 20000) peek = JSON.parse(t) || {}; } catch {}
          let res = null, err = null;
          try { res = await pagesPublic(req, env, now, url, path); } catch (e) { err = String(e && e.message || e).slice(0,200); throw e; }
          finally {
            try {
              let body = null; if (res) { try { body = await res.clone().json(); } catch {} }
              const h8 = async s => s ? (await sha256hex(enc.encode(String(s)))).slice(0,8) : null;
              const authH = (req.headers.get("Authorization")||"").replace(/^Bearer\s+/i,"");
              const pid = parseInt(peek.post_id || url.searchParams.get("post_id") || ((path.match(/\/(\d+)(?:\/|$)/)||[])[1]) || 0, 10) || null;
              await env.DB.prepare("INSERT INTO page_attempts(at,path,method,post_id,comment_id,who,auth,ua,code,err,ms) VALUES(?,?,?,?,?,?,?,?,?,?,?)").bind(
                now, path.slice(0,80), req.method, pid, parseInt(peek.comment_id||peek.parent_id||0,10)||null, await h8(peek.device_id || url.searchParams.get("device_id")), authH ? await h8(authH) : null,
                clip(req.headers.get("User-Agent"),160), res ? res.status : 500, err || (body && body.ok === false ? clip(body.error,60) : (path === "/v1/pages/like" && body ? `like=${peek.like===false?0:1} liked=${body.liked?1:0} n=${body.likes}` : null)), Date.now()-now).run();
              if (Math.random() < 0.1) await env.DB.prepare("DELETE FROM page_attempts WHERE id <= (SELECT MAX(id) FROM page_attempts) - 500").run();
            } catch {}
          }
          return res;
        }
        return api({ok:false,error:"not_found"},404);
      }
      if (path.startsWith("/admin/api/")) { await ensureSchema(env); return await admin(req, env, now, url); }
      if (path === "/") return api({ok:true, service:"tafaul-api", endpoints:["POST /v1/ping","GET /v1/config","GET /v1/countries","GET /v1/pack/<id>","POST /v1/auth/google","GET|PUT /v1/me/settings","GET|PUT /v1/me/notes","DELETE /v1/me","GET|POST /v1/stories"]});
      if (path === "/admin") return Response.redirect(url.origin + "/admin/", 301);
      { const rm = path.match(/^\/r\/([A-Za-z0-9]{6})\/?$/); if (rm && (req.method === "GET" || req.method === "HEAD"))   // v6.2 «الدال على الخير» link page
          return new Response(refPage(rm[1].toUpperCase(), url.origin), {status:200, headers:{"Content-Type":"text/html; charset=utf-8", "Cache-Control":"no-store", "Referrer-Policy":"no-referrer"}}); }
      if (/^\/_?worker/.test(path) || path === "/tab-site.json") return new Response("Not found", {status:404});
      // v5.3 (app 4.9.3+): prayer cities — the panel's copy (settings "prayer_cities") or the default static file
      if (path === "/prayer/cities.json" && (req.method === "GET" || req.method === "HEAD")) {
        try { await ensureSchema(env); const row = await env.DB.prepare("SELECT value FROM settings WHERE key='prayer_cities'").first();
          if (row && row.value) return new Response(row.value, {status:200, headers:{...CORS, "Content-Type":"application/json; charset=utf-8", "Cache-Control":"public, max-age=300"}}); } catch {}
        const dr = await env.ASSETS.fetch(new Request(url.origin + "/prayer/cities_default.json"));
        return new Response(dr.body, {status:dr.status, headers:{...CORS, "Content-Type":"application/json; charset=utf-8", "Cache-Control":"public, max-age=300"}});
      }
      const res = await env.ASSETS.fetch(req);
      if (path.startsWith("/admin")) { const h = new Headers(res.headers); h.set("X-Robots-Tag","noindex"); h.set("X-Frame-Options","DENY"); h.set("Referrer-Policy","no-referrer"); return new Response(res.body, {status:res.status, headers:h}); }
      return res;
    } catch (e) {
      return json({ok:false, error:"server_error", detail:String(e && e.message || e).slice(0,300)}, 500, path.startsWith("/v1/")?CORS:{});
    }
  },
  // v5.4: cron path for «ذكرني» expiry (runs only if the platform has a schedule configured; reads also clean up, throttled)
  async scheduled(event, env, ctx) {
    try { await ensureSchema(env); await storiesSchema(env); await storiesCleanup(env, Date.now(), true); } catch (e) {}
  }
};

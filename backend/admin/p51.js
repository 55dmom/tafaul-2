"use strict";
/* لوحة تفاؤل 5.1 — نسخة الجوال. تقرأ وتكتب نفس /admin/api القديمة (ما تغيّر شي في التطبيقات). */
const $=s=>document.querySelector(s), $$=s=>[...document.querySelectorAll(s)];
const esc=s=>String(s==null?"":s).replace(/[&<>"']/g,c=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const nf=new Intl.NumberFormat("ar-u-nu-latn");
const N=x=>nf.format(x||0);
const ic=(n,c)=>`<svg class="i${c?" "+c:""}"><use href="#i-${n}"/></svg>`;
let regionNames=null;try{regionNames=new Intl.DisplayNames(["ar"],{type:"region"});}catch(e){}
const flagOf=cc=>/^[A-Z]{2}$/.test(cc)?String.fromCodePoint(...[...cc].map(c=>0x1F1E6+c.charCodeAt(0)-65)):"🌐";
const fmtTime=s=>s?new Date(s).toLocaleString("ar-u-nu-latn-ca-gregory",{day:"numeric",month:"short",hour:"numeric",minute:"2-digit"}):"";
const LANGS=[["en","English"],["id","Indonesia"],["ur","اردو"],["fr","Français"],["es","Español"],["pt","Português"],["ru","Русский"],["hi","हिन्दी"],["bn","বাংলা"],["zh-Hans","中文"]];
const LANG_AR={ar:"العربية",en:"الإنجليزية","zh-Hans":"الصينية",zh:"الصينية",hi:"الهندية",es:"الإسبانية",fr:"الفرنسية",bn:"البنغالية",pt:"البرتغالية",ru:"الروسية",id:"الإندونيسية",ur:"الأردية",tr:"التركية",de:"الألمانية"};
const TITLES={stats:"الإحصائيات",msgs:"التنبيهات",update:"التحديث",app:"التطبيق",more:"الإعدادات"};
const ERR={offline:"لا يوجد اتصال بالإنترنت",wrong_password:"كلمة المرور غير صحيحة",too_many_attempts:"محاولات كثيرة، جرّب بعد ١٠ دقائق",arabic_body_required:"النص العربي مطلوب",bad_version:"رقم الإصدار غير صحيح (مثال 5.1)",bad_min_version:"أقل إصدار غير صحيح",min_above_latest:"أقل إصدار أكبر من أحدث إصدار",bad_download_url:"الرابط لازم يبدأ بـ https://",bad_time:"الوقت غير صحيح",ends_before_starts:"الانتهاء قبل البداية",bad_key:"المفتاح غير صحيح",bad_id:"المعرّف: حروف إنجليزية صغيرة وأرقام و - فقط",bad_max_version:"رقم الإصدار غير صحيح",bad_minutes:"اكتب رقم من 0 إلى 120",bad_city:"بيانات المدينة ناقصة",tabs_1_to_6:"الشريط من ١ إلى ٦ أزرار",pack_too_large:"المحتوى كبير"};
function toast(t){const e=$("#toast");e.textContent=t;e.classList.add("show");clearTimeout(e._t);e._t=setTimeout(()=>e.classList.remove("show"),2600);}
async function call(path,body,quiet){
  const r=await fetch("/admin/api"+path,{method:body?"POST":"GET",headers:body?{"Content-Type":"application/json"}:{},body:body?JSON.stringify(body):undefined,credentials:"same-origin"});
  let j={};try{j=await r.json();}catch(e){}
  if(r.status===401&&path!=="/login"){showLogin();throw new Error("unauthorized");}
  if(!r.ok||j.ok===false){const m=ERR[j.error]||("خطأ: "+(j.error||r.status));if(!quiet)toast(m);throw new Error(m);}
  return j;
}
function tc(c){const m=document.querySelector('meta[name="theme-color"]');if(m)m.setAttribute("content",c);}
function showLogin(){$("#app").classList.add("hidden");$("#login").classList.remove("hidden");;tc("#0D4FB8");}
function showApp(){$("#login").classList.add("hidden");$("#app").classList.remove("hidden");;tc("#F4F7FC");}

/* ---------------- data ---------------- */
let S=null,A=null,R=null,C=null;
async function load(){
  S=await call("/state");
  const [a,r,c]=await Promise.allSettled([call("/activity",null,true),call("/refs",null,true),call("/prayer_cities",null,true)]);
  A=a.status==="fulfilled"?a.value:null;R=r.status==="fulfilled"?r.value:null;C=c.status==="fulfilled"?c.value:null;
  renderAll();
}
const frow=k=>(S.flags||[]).find(f=>f.key===k);
const fl=(k,d)=>{const f=frow(k);return f?!!f.enabled:d;};
async function setFlag(k,on,desc){await call("/flags",{key:k,enabled:!!on,description:desc||""});const f=frow(k);if(f)f.enabled=!!on;else S.flags.push({key:k,enabled:!!on,description:desc||""});}

/* ---------------- tiles / features (5.1 apps: Android vc65+ / iOS b52) ---------------- */
// [id, name, icon, colour, flagKey, default]  — order = the app's own Home list
const TILES=[["contact","تواصل معنا (تيليجرام)","tg","blue","show_contact_tg",true],["report","التقرير الشهري","chart","teal"],["prayer","مواقيت الصلاة","clock","indigo"],["adhkar","الأذكار","book","green"],["mushaf","المصحف","book","mint"],["story","بطاقة ستوري","sun","purple"],["khatma","ختمتي","bookmark","teal"],["countries","الدول","globe","blue",null,false],["tasbeeh","المسبحة والاستغفار","beads","orange"],["zad","زاد اليوم","sun","orange"],["asma","أسماء الله الحسنى","dial","red"],["wird","الورد اليومي","bookmark","green"],["hifz","وضع الحفظ","head","teal"],["kids","وضع الأطفال","balloon","pink"],["dal","الدال على الخير","share","blue"],["qibla","القبلة","compass","brown"],["quit","الإقلاع","leaf","mint"],["duas","دعائي","heart","cyan"],["habits","عاداتي","list","pink"],["daily_goals","هدف اليوم","target","green"],["gratitude","نِعم اليوم","gift","orange"],["calendar","التقويم","cal","teal"],["occasions","المناسبات","cal","orange"],["challenge","تحدي الأسبوع","flag","red"],["fasting","الصيام التطوعي","cal","purple"],["progress","تقدّمي","gauge","blue"],["poems","أبيات الشعر","quote","yellow"],["favorites","المفضلة","bookmark","yellow"],["widget_design","تصميم الويدجت","widget","purple"],["settings","الإعدادات","gear","gray"],["notes","ملاحظاتي","note","orange",null,false]]
  .map(([id,name,icon,col,key,def])=>({id,name,icon,col,key:key||"show_"+id,def:def!==false}));
const NEW51=["contact","zad","asma","wird","hifz","kids","dal","quit"];
const TILE={};TILES.forEach(t=>TILE[t.id]=t);
// every Home tile of the 5.1 apps, in the apps' own default order (iOS HomeLayout.swift BuiltinTile.all = Android core/Home.kt builtins)
const APP_HOME=["contact","report","prayer","adhkar","mushaf","story","khatma","countries","tasbeeh","zad","asma","wird","hifz","kids","dal","qibla","quit","duas","habits","daily_goals","gratitude","calendar","occasions","challenge","fasting","progress","poems","favorites","widget_design","settings","notes"];
function hoMerge(mine,base){const out=mine.slice();base.forEach((id,i)=>{if(out.includes(id))return;let at=-1;for(let j=i-1;j>=0&&at<0;j--)at=out.indexOf(base[j]);if(at>=0)out.splice(at+1,0,id);else out.push(id);});return out;}
const FEATURES=[
  ["recite_enabled","تلاوة القارئ (العفاسي)","headph","green","صوت القارئ داخل المصحف"],
  ["recite_download_enabled","تحميل التلاوة للاستماع بدون نت","down","teal","زر «تحميل الكل» والتحميل لكل سورة"],
  ["wird_enabled","الورد اليومي","bookmark","green","زر الورد وبطاقته"],
  ["hifz_enabled","وضع الحفظ","head","teal",""],
  ["hifz_speech_enabled","التحقق بالصوت في وضع الحفظ","mic","indigo","إذا انطفى: يبقى «قلتها صح / اكشفها»"],
  ["kids_enabled","وضع الأطفال","balloon","pink",""],
  ["dal_enabled","الدال على الخير","share","blue","روابط المشاركة وعدّاداتها"],
  ["asma_day_enabled","اسم اليوم","dial","red","داخل «زاد اليوم» والويدجت"],
  ["asma_quiz_enabled","اختبار الأسماء الحسنى","dial","orange",""],
  ["asma_share_enabled","مشاركة بطاقة الاسم","share","purple",""],
  ["hadith_day_enabled","حديث اليوم","quote","yellow","داخل «زاد اليوم»"],
  ["friday_mode_enabled","وضع الجمعة","mosque","green","بطاقة وتذكيرات يوم الجمعة"],
  ["widget_tasbeeh_enabled","ويدجت المسبحة","widget","purple",""],
  ["qibla_style_enabled","شكل القبلة الجديد","compass","brown","آيفون فقط"],
].map(([key,name,icon,col,hint])=>({key,name,icon,col,hint,def:true}));
const CARDS=[["suggest","شريط الاقتراح","bulb"],["prayer_card","بطاقة الصلاة القادمة","clock"],["friday_card","بطاقة يوم الجمعة","mosque"],["wird_card","بطاقة الورد اليومي (أندرويد)","bookmark"],["verse_card","بطاقة العبارة","quote"],["chips","أزرار التصنيفات","grid"],["counter_card","شارة عدد المستخدمين","users"],["moon","حالة القمر أعلى الرئيسية","moon"]]
  .map(([id,name,icon])=>({key:"show_"+id,name,icon,def:true}));
// b89: the six Home categories (show_cat_<id> hides the whole category for everyone; no row = shown)
const CATS=[["quran","القرآن والتلاوة","book","green"],["prayer_time","الصلاة والوقت","clock","indigo"],["adhkar_dua","الأذكار والدعاء","heart","green"],["habits_progress","عاداتي وتقدّمي","target","orange"],["content","محتوى وفائدة","bulb","teal"],["more","الإعدادات والمزيد","gear","gray"]]
  .map(([id,name,icon,col])=>({id,key:"show_cat_"+id,name,icon,col,def:true,hint:"إخفاؤه يخفي التصنيف كاملاً عن كل المستخدمين"}));
// b89: Home additions (no row = shown/on, so nothing breaks before the server is republished)
const EXTRAS=[
  {key:"show_search",name:"شريط بحث الرئيسية",icon:"eye",col:"teal",def:true,hint:"شريط «ابحث عن زر…» أعلى الرئيسية"},
  {key:"show_recent",name:"قسم آخر أزرار فُتحت",icon:"clock",col:"gray",def:true,hint:"آخر الأزرار التي فتحها المستخدم أعلى الرئيسية"},
  {key:"show_favorites_section",name:"قسم المفضلة أعلى الرئيسية",icon:"bookmark",col:"yellow",def:true,hint:"الأزرار المثبتة بنجمة (زر «المفضلة» نفسه له مفتاحه فوق)"},
  {key:"ramadan_mode_enabled",name:"وضع رمضان",icon:"moon",col:"purple",def:true,hint:"إطفاؤه يوقف وضع رمضان وبطاقته عند الكل"},
  {key:"suhur_enabled",name:"تنبيه السحور",icon:"bell",col:"orange",def:true,hint:"إطفاؤه يوقف تنبيه السحور عند الكل"},
];
const LOOK=[{key:"glass_default",name:"الزجاج الشفاف (افتراضي)",icon:"layers",def:false},{key:"app_icon_follows_theme",name:"أيقونة التطبيق تتبع الثيم",icon:"palette",def:true},{key:"ramadan_theme",name:"ثيم رمضان (المفتاح القديم)",icon:"moon",def:false}];
const LINKS=[{p:"telegram_channel_",name:"تيليجرام",icon:"tg",col:"blue",url:h=>"https://t.me/"+h,ph:"tafaulapp"},{p:"instagram_",name:"إنستقرام",icon:"ig",col:"pink",url:h=>"https://www.instagram.com/"+h.replace(/_dot_/g,".")+"/",ph:"tafaulapp"},{p:"youtube_",name:"يوتيوب",icon:"yt",col:"red",url:h=>"https://www.youtube.com/@"+h.replace(/_dot_/g,"."),ph:"tafaulapp"}];
// flags that belonged to features removed in 5.1 — never shown
const DEAD=new Set(["stories_enabled"]);
const KNOWN=()=>new Set([...TILES.map(t=>t.key),...CATS.map(c=>c.key),...EXTRAS.map(c=>c.key),...FEATURES.map(f=>f.key),...CARDS.map(c=>c.key),...LOOK.map(l=>l.key),"show_contact"]);

function swRow(o,cur,extra){return `<div class="row"><span class="ic c-${o.col||"blue"}">${ic(o.icon||"grid")}</span><div class="tx"><b>${esc(o.name)}</b>${o.hint||extra?`<small>${esc(o.hint||"")}${extra||""}</small>`:""}</div><input type="checkbox" class="sw" data-flag="${esc(o.key)}" data-name="${esc(o.name)}" ${cur?"checked":""}></div>`;}

/* ---------------- render: stats ---------------- */
function bars(list,el,limit){if(!list||!list.length)return `<p class="empty">لا توجد بيانات بعد</p>`;
  const max=Math.max(1,...list.map(x=>x.n)),tot=list.reduce((a,x)=>a+x.n,0);
  return list.map((x,i)=>{const e=el(x);return `<div class="it"${limit&&i>=limit?' data-more hidden':''}><span class="fl">${e.icon}</span><div class="nm">${esc(e.name)}<div class="bar" style="width:${Math.max(3,Math.round(x.n/max*100))}%"></div></div><span class="n">${N(x.n)}</span><span class="pc">${Math.round(x.n/tot*100)}%</span></div>`;}).join("")
   +(limit&&list.length>limit?`<button class="more" data-showmore>عرض الكل (${N(list.length)})</button>`:"");}
const dur=s=>{if(s==null)return "—";s=Math.round(s);if(s<60)return N(s)+" ث";const m=Math.round(s/60);if(m<60)return N(m)+" د";const h=Math.floor(m/60);return N(h)+" س "+(m%60?N(m%60)+" د":"");};
const hrs=s=>(s||0)<3600?dur(s||0):N(Math.round((s||0)/360)/10)+" س";
function renderStats(){const st=S.stats,lv=S.latest_version;
  const plat={};(st.by_platform||[]).forEach(x=>plat[x.k]=x.n);
  const ios=plat.ios||0,and=plat.android||0,unk=Math.max(0,st.total-ios-and);
  let h=`<div class="hero"><div class="lbl">إجمالي التثبيتات</div><div class="big">${N(st.total)}</div>
    <div class="row"><span class="chip">${ic("phone","s")} آيفون ${N(ios)}</span><span class="chip">${ic("phone","s")} أندرويد ${N(and)}</span>${lv?`<span class="chip">${ic("upd","s")} الإصدار ${esc(lv.version)}</span>`:""}</div></div>
  <div class="kpis">
    <div class="kpi"><span class="ic c-green">${ic("pulse")}</span><div><b>${N(st.active_24h)}</b><span>نشط آخر ٢٤ ساعة</span></div></div>
    <div class="kpi"><span class="ic c-blue">${ic("users")}</span><div><b>${N(st.active_7d)}</b><span>نشط ٧ أيام</span></div></div>
    <div class="kpi"><span class="ic c-purple">${ic("cal")}</span><div><b>${N(st.active_30d)}</b><span>نشط ٣٠ يوم</span></div></div>
    <div class="kpi"><span class="ic c-orange">${ic("new")}</span><div><b>${N(st.new_7d)}</b><span>جديد ٧ أيام</span></div></div>
  </div>`;
  if(A&&A.today){const t=A.today,w=A.week;const days=A.days||[];const mx=Math.max(1,...days.map(d=>d.active));
    const hT=A.hours_7d||[];const hm=Math.max(1,...hT);
    h+=`<div class="sec-t"><h2>الاستخدام اليوم</h2><span class="muted">بتوقيت الرياض</span></div>
    <div class="card"><div class="stat3"><div><b>${N(t.active)}</b><span>جهاز فتح التطبيق</span></div><div><b>${N(t.opens)}</b><span>مرة فتح</span></div><div><b>${dur(t.avg_secs)}</b><span>متوسط الجلسة</span></div></div>
      <div class="stat3"><div><b>${N(t.new)}</b><span>جديد اليوم</span></div><div><b>${N(t.returning)}</b><span>رجعوا</span></div><div><b>${hrs(t.secs)}</b><span>وقت الاستخدام</span></div></div></div>
    <div class="card"><h3>${ic("chart","s")} النشطين يومياً</h3><span class="muted small">آخر ١٤ يوم · الأسبوع: ${N(w.active)} جهاز، ${hrs(w.secs)} استخدام</span>
      <div class="chart">${days.map((d,i)=>`<div class="${i===days.length-1?"today":""}" title="${d.day}: ${d.active}" style="height:${Math.max(3,d.active/mx*100)}%"></div>`).join("")}</div>
      <div class="axis"><span>${days[0]?days[0].day.slice(5):""}</span><span>اليوم</span></div></div>
    <div class="card"><h3>${ic("clock","s")} أوقات الذروة</h3><span class="muted small">مرات الفتح حسب الساعة، آخر ٧ أيام</span>
      <div class="chart hours">${hT.map((v,i)=>`<div title="${i}:00 — ${v}" style="height:${Math.max(4,v/hm*100)}%"></div>`).join("")}</div>
      <div class="axis"><span dir="rtl">12 ص</span><span dir="rtl">6 ص</span><span dir="rtl">12 ظ</span><span dir="rtl">6 م</span><span dir="rtl">11 م</span></div></div>`;}
  h+=`<div class="sec-t"><h2>الدال على الخير</h2>${R?`<span class="pill ${R.enabled?"ok":""}">${R.enabled?"شغّال":"موقوف"}</span>`:""}</div>`;
  if(R){const via={};(R.by_via||[]).forEach(x=>via[x.k]=x.n);
    h+=`<div class="card"><div class="stat3"><div><b>${N(R.installs)}</b><span>تثبيت عن طريق رابط</span></div><div><b>${N(R.opens)}</b><span>فتح للرابط</span></div><div><b>${N(R.codes)}</b><span>رابط مُنشأ</span></div></div>
      <div class="stat3"><div><b>${N(R.installs_7d)}</b><span>تثبيت آخر ٧ أيام</span></div><div><b>${N(R.sharers)}</b><span>شخص جاب مثبّتين</span></div><div><b>${R.opens?Math.round(R.installs/R.opens*100):0}%</b><span>من الفتح للتثبيت</span></div></div>
      <p class="muted small" style="margin:10px 0 0">طريقة الوصول: رابط ${N(via.link)} · نسخ ${N(via.clipboard)} · كتابة الرمز ${N(via.typed)}${via.other?" · أخرى "+N(via.other):""}. عدّادات فقط — بدون أي بيانات شخصية.</p></div>`;}
  else h+=`<div class="card"><p class="muted small" style="margin:0">العدّادات تظهر هنا بعد نشر اللوحة الجديدة.</p></div>`;
  h+=`<div class="sec-t"><h2>آيفون / أندرويد</h2></div><div class="card"><div class="split"><i style="width:${st.total?ios/st.total*100:0}%;background:#1565D8"></i><i style="width:${st.total?and/st.total*100:0}%;background:#34C38F"></i><i style="width:${st.total?unk/st.total*100:0}%;background:#C9D3E0"></i></div>
    <div class="legend"><span><i style="background:#1565D8"></i>آيفون ${N(ios)}</span><span><i style="background:#34C38F"></i>أندرويد ${N(and)}</span>${unk?`<span><i style="background:#C9D3E0"></i>غير معروف (نسخ قديمة) ${N(unk)}</span>`:""}</div></div>`;
  h+=`<div class="sec-t"><h2>الدول</h2><span class="muted">${N((st.by_country||[]).length)} دولة</span></div><div class="card bars">${bars(st.by_country,x=>({icon:flagOf(x.k),name:x.k==="??"?"غير معروف":((regionNames&&regionNames.of(x.k))||x.k)}),6)}</div>`;
  h+=`<div class="sec-t"><h2>الإصدارات</h2></div><div class="card bars">${bars(st.by_version,x=>({icon:ic("phone","s"),name:x.k==="?"?"غير معروف":"الإصدار "+x.k}),6)}</div>`;
  h+=`<div class="sec-t"><h2>اللغات</h2></div><div class="card bars">${bars(st.by_lang,x=>({icon:ic("globe","s"),name:LANG_AR[x.k]||LANG_AR[String(x.k).split(/[-_]/)[0]]||x.k}),6)}</div>`;
  h+=`<p class="muted small" style="text-align:center;margin:18px 8px 0">${ic("shield","s")} الأرقام مجهولة الهوية: رقم جهاز عشوائي + الإصدار واللغة والدولة فقط.</p>`;
  $("#s-stats").innerHTML=h;}

/* ---------------- render: messages ---------------- */
let mType="info";
const TYPE_AR={info:["معلومة","blue"],alert:["تنبيه","warn"],update:["تحديث","ok"]};
function msgState(m){if(m.live)return `<span class="pill ok">${ic("eye","s")} ظاهرة الآن</span>`;if(!m.active)return `<span class="pill">موقوفة</span>`;if(m.starts_at&&new Date(m.starts_at)>new Date())return `<span class="pill blue">مجدولة</span>`;return `<span class="pill">منتهية</span>`;}
function renderMsgs(){const ms=S.messages||[];const live=ms.filter(m=>m.live).length;
  let h=`<div class="note">${ic("bell")} <div>الرسالة تطلع للمستخدمين داخل التطبيق أول ما يفتحونه (خلال دقيقة). ${live?`الحين فيه <b>${N(live)}</b> رسالة ظاهرة.`:"ما فيه رسالة ظاهرة الحين."}</div></div>
  <button class="btn p w" id="mNewBtn" style="margin:14px 0 4px">${ic("plus")} رسالة جديدة</button>
  <form class="card hidden" id="mForm">
    <h3>${ic("send","s")} رسالة جديدة</h3>
    <div class="seg" id="mType">${Object.entries(TYPE_AR).map(([k,v])=>`<button type="button" data-v="${k}" class="${k===mType?"on":""}">${v[0]}</button>`).join("")}</div>
    <label class="f">العنوان<input class="in" id="mTitle" maxlength="120" dir="auto"></label>
    <label class="f">النص بالعربي<textarea class="in" id="mBody" rows="5" dir="auto" required></textarea></label>
    <div class="g2"><label class="f">تبدأ <small>(اختياري)</small><input class="in" type="datetime-local" id="mStart"></label><label class="f">تنتهي <small>(اختياري)</small><input class="in" type="datetime-local" id="mEnd"></label></div>
    <label class="f">تظهر فقط للإصدارات الأقدم من <small>(اختياري، مثال 5.1)</small><input class="in ltr" id="mMaxV" inputmode="decimal" placeholder="5.1"></label>
    <details class="sub"><summary>لغات أخرى (اختياري)</summary>${LANGS.map(([c,n])=>`<label class="f">${n}<input class="in" data-ml="${c}" data-f="title" placeholder="Title" dir="auto"><textarea class="in" data-ml="${c}" data-f="body" rows="2" dir="auto" style="min-height:60px"></textarea></label>`).join("")}</details>
    <div class="acts"><button class="btn p" type="submit">${ic("send","s")} نشر الرسالة</button><button class="btn" type="button" id="mCancel">إلغاء</button></div>
  </form>
  <div class="sec-t"><h2>الرسائل</h2><span class="muted">${N(ms.length)}</span></div>`;
  h+=ms.length?ms.map(m=>{const ar=m.texts.ar||{};const other=Object.keys(m.texts).filter(k=>k!=="ar");const ty=TYPE_AR[m.type]||[m.type,""];
    return `<div class="card msg"><div class="hd"><span class="pill ${ty[1]}">${ty[0]}</span>${msgState(m)}<span class="id">#${m.id}</span></div>
    ${ar.title?`<h4>${esc(ar.title)}</h4>`:""}<p class="body" data-exp>${esc(ar.body)}</p>
    <div class="meta">${m.starts_at?`<span class="pill">من ${esc(fmtTime(m.starts_at))}</span>`:""}${m.ends_at?`<span class="pill">إلى ${esc(fmtTime(m.ends_at))}</span>`:""}${m.max_version?`<span class="pill">أقدم من ${esc(m.max_version)}</span>`:""}${other.length?`<span class="pill">+${other.length} لغات</span>`:""}</div>
    <div class="acts">${m.active?`<button class="btn" data-ma="deactivate" data-id="${m.id}">${ic("pause","s")} إيقاف</button>`:`<button class="btn" data-ma="activate" data-id="${m.id}">${ic("play","s")} تشغيل</button>`}<button class="btn d" data-ma="delete" data-id="${m.id}">${ic("trash","s")} حذف</button></div></div>`;}).join("")
   :`<div class="card empty">ما فيه رسائل</div>`;
  $("#s-msgs").innerHTML=h;}
const toIso=v=>v?new Date(v).toISOString():null;

/* ---------------- render: update ---------------- */
function renderUpdate(){const lv=S.latest_version;
  let h=lv?`<div class="hero"><div class="lbl">أحدث إصدار منشور</div><div class="big">${esc(lv.version)}</div>
     <div class="row">${lv.min_version?`<span class="chip">${ic("shield","s")} إجباري تحت ${esc(lv.min_version)}</span>`:`<span class="chip">التحديث اختياري للكل</span>`}<span class="chip">${ic("clock","s")} ${esc(fmtTime(lv.updated_at))}</span></div></div>
     <div class="card" style="margin-top:12px"><h3>${ic("note","s")} وصف التحديث الحالي</h3><p class="small" style="white-space:pre-wrap;margin:6px 0 0">${esc((lv.notes||{}).ar||"—")}</p>
     <p class="small muted ltr" style="margin:10px 0 0;word-break:break-all">${esc(lv.download_url||"")}</p></div>`
    :`<div class="card empty">ما فيه تحديث منشور</div>`;
  h+=`<div class="sec-t"><h2>نشر تحديث جديد</h2></div>
  <form class="card" id="vForm">
    <div class="note">${ic("upd")} <div>المستخدم اللي نسخته أقدم من «أحدث إصدار» يشوف إشعار التحديث، واللي أقدم من «أقل إصدار» ما يقدر يكمل بدون تحديث.</div></div>
    <div class="g2"><label class="f">أحدث إصدار<input class="in ltr" id="vLatest" required inputmode="decimal" placeholder="5.1"></label><label class="f">أقل إصدار <small>(إجباري)</small><input class="in ltr" id="vMin" inputmode="decimal" placeholder="—"></label></div>
    <label class="f">رابط التحميل<input class="in ltr" id="vUrl" type="url" placeholder="https://t.me/tafaulapp/…"></label>
    <label class="f">وصف التحديث بالعربي<textarea class="in" id="vNote" rows="6" dir="auto"></textarea></label>
    <details class="sub"><summary>الوصف بلغات أخرى (اختياري)</summary>${LANGS.map(([c,n])=>`<label class="f">${n}<textarea class="in" data-vl="${c}" rows="2" dir="auto" style="min-height:60px"></textarea></label>`).join("")}</details>
    <div class="acts"><button class="btn p" type="submit">${ic("upd","s")} نشر التحديث</button>${lv?`<button class="btn d" type="button" id="vClear">إلغاء الإشعار</button>`:""}</div>
  </form>`;
  $("#s-update").innerHTML=h;
  if(lv){$("#vLatest").value=lv.version||"";$("#vMin").value=lv.min_version||"";$("#vUrl").value=lv.download_url||"";$("#vNote").value=(lv.notes||{}).ar||"";$$("[data-vl]").forEach(t=>t.value=(lv.notes||{})[t.dataset.vl]||"");}
}

/* ---------------- render: app (features, tiles, order, bar, prayer, occasions) ---------------- */
const PAL={midnight:["#1a2450","#03050f"],emerald:["#0a5c4d","#03191f"],desert:["#8c6129","#1f120a"],ocean:["#0a6b9e","#03142e"],violet:["#663db8","#140a33"],steel:["#2b3d57","#080d14"],rose:["#9e335c","#24081a"],blossom:["#9e5c94","#2b1733"],graphite:["#3d4047","#080809"],yemen:["#9e1220","#050505"],saudi:["#006c35","#00150a"]};
const ACC={gold:"#facc66",orange:"#ffb866",coral:"#ffad99",rose:"#ffa8c7",pink:"#ffb3d9",purple:"#d99ef2",violet:"#ccadff",indigo:"#9ea8ff",blue:"#8cb3ff",sky:"#99d1ff",ocean:"#73dbff",teal:"#66e0e0",mint:"#8cf2d1",emerald:"#73ebb3",green:"#8ce68c",sand:"#f2d9a6",brown:"#e6b885",gray:"#d1d6e0"};
const TPL_IC={"moon.stars.fill":"moon","gift.fill":"gift","flag.fill":"flag","star.fill":"flag","calendar":"cal"};
let HO=null,HOdirty=false,TABS=null,TABSdirty=false,NT=null;
function box(id,icon,col,title,sub,body,open){return `<details class="box" id="${id}"${open?" open":""}><summary><span class="ic c-${col}">${ic(icon)}</span><span class="tx">${title}<small>${sub}</small></span><span class="chev">${ic("chev","s")}</span></summary><div class="bd">${body}</div></details>`;}
function renderApp(){const keep=new Set($$("#s-app details.box[open]").map(d=>d.id));const first=!$("#s-app").innerHTML;
  const tilesOn=TILES.filter(t=>fl(t.key,t.def)).length;
  const catsOn=CATS.filter(c=>fl(c.key,c.def)).length;
  const extrasOn=EXTRAS.filter(c=>fl(c.key,c.def)).length;
  const bulk=`<div class="acts" style="margin:0 0 10px"><button class="btn p" data-bulk="1">إظهار الكل</button><button class="btn" data-bulk="0">إخفاء الكل</button></div><p class="muted small" style="margin:0 0 10px">«الكل» = أزرار الرئيسية والتصنيفات الستة والإضافات تحت، عند كل المستخدمين. إظهار الكل يشمل «الدول» و«ملاحظاتي».</p>`;
  const tiles=bulk+`<div class="list">${TILES.map(t=>swRow({...t,col:t.col},fl(t.key,t.def),NEW51.includes(t.id)?`<span class="pill blue" style="margin-top:3px">جديد في 5.1</span>`:"")).join("")}</div>`;
  const cats=`<div class="list">${CATS.map(c=>swRow(c,fl(c.key,c.def))).join("")}</div>`;
  const extras=`<div class="list">${EXTRAS.map(c=>swRow(c,fl(c.key,c.def))).join("")}</div>`;
  const feats=`<div class="list">${FEATURES.map(f=>swRow(f,fl(f.key,f.def))).join("")}</div>`;
  const cards=`<div class="list">${CARDS.map(c=>swRow({...c,col:"blue"},fl(c.key,c.def))).join("")}${LOOK.map(c=>swRow({...c,col:"purple"},fl(c.key,c.def))).join("")}</div>`;
  // home order: the server orders the tiles it knows (catalog); the 5.1-only tiles keep their place in the app
  const cat=S.catalog||{tiles:[]};const known=APP_HOME.concat(cat.tiles.map(t=>t.id).filter(id=>!APP_HOME.includes(id)));
  // same placement the 5.1 apps use: the saved list first, every tile it lacks right after its nearest predecessor in the app's default order
  if(!HOdirty||!HO)HO=hoMerge((S.home_order||[]).filter(id=>known.includes(id)),known);
  const order=`<p class="muted small" style="margin:0 0 6px">اسحب من ${ic("drag","s")} لتغيير الترتيب، بعدين «حفظ». المستخدم اللي رتّب بنفسه يبقى ترتيبه.</p>
    <div class="list ord" id="hoList">${HO.map((id,i)=>{const t=TILE[id]||{name:(cat.tiles.find(x=>x.id===id)||{}).name||id,icon:"grid",col:"gray",key:"show_"+id,def:true};const on=fl(t.key,t.def);
      return `<div class="row${on?"":" off"}" data-id="${esc(id)}"><span class="n">${i+1}</span><span class="ic c-${t.col}">${ic(t.icon)}</span><div class="tx"><b>${esc(t.name.replace(" (تيليجرام)",""))}</b>${on?"":`<small>مخفي</small>`}</div><span class="h">${ic("drag")}</span></div>`;}).join("")}</div>
    <p class="muted small">${HOdirty?"عندك تغييرات ما انحفظت.":(S.home_order?"الترتيب الحالي من اختيارك.":"الترتيب الحالي هو الافتراضي.")} الترتيب يطبق على آيفون وأندرويد 5.1. «تواصل معنا» في أندرويد يبقى أول زر.</p>
    <div class="acts"><button class="btn p" id="hoSave" ${HOdirty?"":"disabled"}>حفظ الترتيب</button><button class="btn" id="hoReset">الترتيب الافتراضي</button></div>`;
  // bottom bar (in 5.1 the old «صفحات» slot shows «الإقلاع»)
  const nv=S.nav||{},all=S.nav_tabs||[];const def=S.nav_default||["pages","adhkar","home","duas","settings"];
  if(!TABSdirty||!TABS)TABS=(nv.tabs||def).slice();
  const tabName=id=>id==="pages"?"الإقلاع":((all.find(x=>x.id===id)||{}).name||id);
  const rest=all.filter(t=>!TABS.includes(t.id));
  const bar=`<p class="muted small" style="margin:0 0 6px">أول زر = يمين الشاشة. من ١ إلى ٦ أزرار.</p>
   <div class="list">${TABS.map((id,i)=>`<div class="row"><span class="n" style="width:22px;text-align:center;color:var(--mu);font-weight:700">${i+1}</span><div class="tx"><b>${esc(tabName(id))}</b>${id==="pages"?`<small>${nv.hide_pages?"مخفي حالياً عند المستخدمين — اضغط «حفظ الشريط» ويظهر":"كان «صفحات» في النسخ القديمة"}</small>`:""}</div>
     <button class="mini" data-tu="${i}" ${i===0?"disabled":""}>${ic("up","s")}</button><button class="mini" data-td="${i}" ${i===TABS.length-1?"disabled":""}>${ic("dn","s")}</button><button class="mini" data-tx="${i}" ${TABS.length<=1?"disabled":""} style="color:var(--bad)">${ic("x","s")}</button></div>`).join("")}</div>
   ${TABS.length<6&&rest.length?`<div class="g2" style="margin-top:8px"><select class="in" id="tabAdd">${rest.map(t=>`<option value="${esc(t.id)}">${esc(tabName(t.id))}</option>`).join("")}</select><button class="btn" id="tabAddBtn" style="margin-top:6px">${ic("plus","s")} إضافة</button></div>`:""}
   <p class="muted small">${nv.tabs?"الشريط الحالي من اختيارك.":"الشريط الحالي هو الافتراضي (الإقلاع، أذكاري، الرئيسية، دعائي، الإعدادات)."}${TABSdirty?" — عندك تغييرات ما انحفظت.":""}</p>
   <div class="acts"><button class="btn p" id="tabSave" ${(TABSdirty||nv.hide_pages)?"":"disabled"}>حفظ الشريط</button><button class="btn" id="tabReset">الشريط الافتراضي</button></div>`;
  // iqama + cities
  const iq=S.iqama||{},idf=S.iqama_defaults||{fajr:25,dhuhr:20,asr:20,maghrib:10,isha:20};const IQN={fajr:"الفجر",dhuhr:"الظهر",asr:"العصر",maghrib:"المغرب",isha:"العشاء"};
  const cities=(C&&C.cities)||[];
  const prayer=`<h3 style="margin-top:2px">وقت الإقامة <small class="muted" style="font-weight:400">(دقائق بعد الأذان)</small></h3>
   <form id="iqForm"><div class="g2">${Object.keys(IQN).map(k=>`<label class="f">${IQN[k]}<input class="in ltr" data-iq="${k}" inputmode="numeric" placeholder="${idf[k]}" value="${iq[k]!=null?iq[k]:""}"></label>`).join("")}</div>
   <p class="muted small">الفاضي = الافتراضي (${Object.keys(IQN).map(k=>IQN[k]+" "+idf[k]).join("، ")}).</p>
   <div class="acts"><button class="btn p" type="submit">حفظ الإقامة</button><button class="btn" type="button" id="iqReset">الافتراضي</button></div></form>
   <h3 style="margin-top:20px">مدن المواقيت</h3><p class="muted small" style="margin:2px 0 6px">${N(cities.length)} مدينة ${C?(C.source==="panel"?"· القائمة من اللوحة":"· القائمة الافتراضية"):""}. تنضاف لقائمة التطبيق بدون تحديث وتنحفظ للاستخدام بدون نت.</p>
   <form id="cityForm"><div class="g2"><input class="in" name="name_ar" placeholder="المدينة بالعربي" required><input class="in ltr" name="name_en" placeholder="City"></div>
   <div class="g2"><input class="in" name="country_ar" placeholder="الدولة بالعربي"><input class="in ltr" name="tz" placeholder="Asia/Riyadh" value="Asia/Riyadh" required></div>
   <div class="g2"><input class="in ltr" name="lat" placeholder="lat 21.27" inputmode="decimal" required><input class="in ltr" name="lon" placeholder="lon 40.41" inputmode="decimal" required></div>
   <div class="acts"><button class="btn" type="submit">${ic("plus","s")} إضافة مدينة</button></div></form>
   <details class="sub"><summary>القائمة كاملة</summary><div class="list">${cities.map((c,i)=>`<div class="row"><span class="ic c-indigo">${ic("pin","s")}</span><div class="tx"><b>${esc(c.name_ar)}</b><small>${esc(c.country_ar||"")} · ${esc(c.tz)}</small></div><button class="mini" data-cdel="${i}" style="color:var(--bad)">${ic("trash","s")}</button></div>`).join("")||`<p class="empty">لا توجد مدن</p>`}</div></details>`;
  // occasions & themes
  const modes=S.themes||{};const themes=(cat.themes||[]);
  const tpls=(cat.templates||[]).filter(t=>PAL[t.palette]);
  if(!NT&&tpls[0])NT={tpl:tpls[0].id};
  const t0=tpls.find(t=>NT&&t.id===NT.tpl)||tpls[0];
  const occ=`<p class="muted small" style="margin:0 0 6px">إجباري = يتغيّر شكل التطبيق عند الكل · اختياري = يظهر كخيار في «الثيم والألوان».</p>
   <div class="list">${themes.map(t=>{const m=modes[t.id]||"hidden";const p=PAL[t.palette]||PAL.ocean;return `<div class="row"><span class="th-sw" style="background:linear-gradient(135deg,${p[0]},${p[1]})"></span><div class="tx"><b>${esc(t.name)}</b>${m==="forced"?`<small style="color:var(--ok)">مفعّل للكل</small>`:m==="optional"?`<small>خيار للمستخدم</small>`:""}</div>
     <div class="seg sm">${[["hidden","مخفي"],["optional","اختياري"],["forced","إجباري"]].map(([k,n])=>`<button data-th="${esc(t.id)}" data-m="${k}" class="${m===k?"on":""}">${n}</button>`).join("")}</div></div>`;}).join("")}</div>
   ${t0?`<h3 style="margin-top:18px">نشر مناسبة جديدة</h3><p class="muted small" style="margin:2px 0 6px">اختر قالب: يغيّر الألوان + بطاقة في أعلى الرئيسية + رسالة (بدون تحديث).</p>
   <div class="tpls">${tpls.map(t=>{const p=PAL[t.palette];return `<button type="button" class="tpl ${t.id===t0.id?"on":""}" data-tpl="${esc(t.id)}"><i style="background:linear-gradient(135deg,${p[0]},${p[1]})">${ic(TPL_IC[t.icon]||"cal")}</i>${esc(t.name)}</button>`;}).join("")}</div>
   <form id="occForm"><label class="f">عنوان البطاقة<input class="in" id="oTitle" value="${esc(t0.ct)}" dir="auto"></label><label class="f">نص البطاقة<input class="in" id="oBody" value="${esc(t0.cb)}" dir="auto"></label>
   <div class="list" style="margin-top:8px"><div class="row"><div class="tx"><b>تغيير الألوان عند الكل</b><small>إذا انطفى يظهر كخيار فقط</small></div><input type="checkbox" class="sw" id="oForce" checked></div><div class="row"><div class="tx"><b>إرسال رسالة تهنئة بنفس النص</b></div><input type="checkbox" class="sw" id="oMsg"></div></div>
   <div class="pv" style="background:linear-gradient(135deg,${PAL[t0.palette][0]},${PAL[t0.palette][1]})"><span class="pi" style="background:${ACC[t0.cc]||ACC.gold}">${ic(TPL_IC[t0.ci]||"cal")}</span><div><b id="oPvT">${esc(t0.ct)}</b><p id="oPvB">${esc(t0.cb)}</p></div></div>
   <div class="acts"><button class="btn p" type="submit">${ic("send","s")} نشر المناسبة</button></div></form>`:""}
   <h3 style="margin-top:18px">المحتوى المنشور</h3><div class="list">${(S.packs||[]).map(p=>`<div class="row"><span class="ic c-${p.published?"green":"gray"}">${ic("layers","s")}</span><div class="tx"><b>${esc((p.titles||{}).ar||p.id)}</b><small>${esc(p.id)} · نسخة ${N(p.version)} · ${p.published?"منشور":"موقوف"}</small></div>
     <button class="mini" data-pa="${p.published?"unpublish":"publish"}" data-id="${esc(p.id)}">${ic(p.published?"pause":"play","s")}</button><button class="mini" data-pa="delete" data-id="${esc(p.id)}" style="color:var(--bad)">${ic("trash","s")}</button></div>`).join("")||`<p class="empty" style="padding:10px">ما فيه محتوى منشور</p>`}</div>`;
  let h=`<div class="note ok" style="margin-bottom:14px">${ic("check")} <div>كل تغيير هنا يوصل للتطبيقات خلال دقيقة تقريباً، بدون تحديث.</div></div>`;
  h+=box("bx-tiles","grid","blue","أزرار الرئيسية",`${N(tilesOn)} من ${N(TILES.length)} ظاهر · ${N(TILES.length-tilesOn)} مخفي`,tiles,first);
  h+=box("bx-cats","list","teal","تصنيفات الرئيسية",`${N(catsOn)} من ${N(CATS.length)} ظاهر · ${N(CATS.length-catsOn)} مخفي`,cats);
  h+=box("bx-extras","layers","orange","إضافات الرئيسية ورمضان",`${N(extrasOn)} من ${N(EXTRAS.length)} ظاهر · ${N(EXTRAS.length-extrasOn)} مخفي`,extras);
  h+=box("bx-feat","layers","green","ميزات التطبيق","التلاوة، الحفظ، الأطفال، الورد، زاد اليوم…",feats);
  h+=box("bx-cards","card","purple","البطاقات والشكل","بطاقات الرئيسية والزجاج والأيقونة",cards);
  h+=box("bx-order","list","orange","ترتيب الرئيسية",S.home_order?"ترتيب مخصص":"الترتيب الافتراضي",order);
  h+=box("bx-bar","bar","teal","الشريط السفلي",nv.tabs?"شريط مخصص":"الشريط الافتراضي",bar);
  h+=box("bx-prayer","mosque","indigo","الصلاة",`الإقامة · ${N(cities.length)} مدينة`,prayer);
  h+=box("bx-occ","moon","yellow","المناسبات والثيمات",Object.keys(modes).length?Object.keys(modes).length+" مفعّل":"لا يوجد ثيم مفعّل",occ);
  $("#s-app").innerHTML=h;
  keep.forEach(id=>{const d=document.getElementById(id);if(d)d.open=true;});
  wireDrag();}

/* ---------------- render: settings ---------------- */
function linkCur(L){const f=(S.flags||[]).find(x=>x.key.startsWith(L.p)&&x.key.length>L.p.length&&x.enabled&&x.key!=="youtube_url");return f?f.key.slice(L.p.length):"";}
function renderMore(){const ct=(S.nav||{}).contact_title||{};
  const extra=(S.flags||[]).filter(f=>!KNOWN().has(f.key)&&!DEAD.has(f.key)&&!LINKS.some(L=>f.key.startsWith(L.p)));
  let h=`<div class="sec-t" style="margin-top:8px"><h2>روابط التطبيق</h2></div><div class="card"><p class="muted small" style="margin:0 0 4px">زر «تواصل معنا» يفتح رابط تيليجرام هذا.</p>
   ${LINKS.map(L=>{const c=linkCur(L);return `<form class="lnk" data-lp="${L.p}"><div class="row" style="display:flex;align-items:center;gap:12px;padding:10px 0;border-top:1px solid var(--line)"><span class="ic c-${L.col}" style="width:38px;height:38px;border-radius:12px;display:flex;align-items:center;justify-content:center">${ic(L.icon)}</span><div class="tx" style="flex:1;min-width:0"><b style="font-weight:500">${L.name}</b><small class="ltr muted" style="display:block;font-size:12.5px;word-break:break-all">${c?esc(L.url(c)):"غير محدد"}</small></div></div>
     <div class="g2" style="grid-template-columns:1fr auto"><input class="in ltr" name="h" value="${esc(c.replace(/_dot_/g,"."))}" placeholder="${L.ph}" autocapitalize="off" autocorrect="off"><button class="btn" type="submit" style="margin-top:6px">حفظ</button></div></form>`;}).join("")}</div>
  <div class="sec-t"><h2>الظهور للمستخدمين</h2></div><div class="card list">
   <div class="row"><span class="ic c-blue">${ic("users")}</span><div class="tx"><b>عدد المستخدمين داخل التطبيق</b><small>${S.show_counter?"ظاهر للمستخدمين":"مخفي — تشوفه أنت فقط"}</small></div><input type="checkbox" class="sw" id="swCounter" ${S.show_counter?"checked":""}></div>
   <div class="row"><span class="ic c-teal">${ic("pulse")}</span><div class="tx"><b>نشاط التطبيق للمستخدمين</b><small>أرقام الاستخدام العامة (النسخ اللي تدعمها)</small></div><input type="checkbox" class="sw" id="swAct" ${A&&A.show_activity?"checked":""}></div>
   ${swRow({key:"show_countries",name:"زر «الدول» (نسبة المستخدمين)",icon:"globe",col:"blue"},fl("show_countries",false))}
  </div>
  <div class="sec-t"><h2>اسم «تواصل معنا»</h2></div><form class="card" id="ctForm"><p class="muted small" style="margin:0">الفاضي = «تواصل معنا».</p>
   <label class="f">العربية<input class="in" data-ct="ar" maxlength="40" dir="auto" value="${esc(ct.ar||"")}" placeholder="تواصل معنا"></label>
   <details class="sub"><summary>لغات أخرى</summary>${[...LANGS.filter(l=>l[0]!=="zh-Hans"),["zh","中文"]].map(([l,n])=>`<label class="f">${n}<input class="in" data-ct="${l}" maxlength="40" dir="auto" value="${esc(ct[l]||"")}"></label>`).join("")}</details>
   <div class="acts"><button class="btn p" type="submit">حفظ الاسم</button></div></form>
  <div class="sec-t"><h2>للنسخ القديمة (4.8)</h2></div><div class="card list">${swRow({key:"show_contact",name:"زر «تواصل معنا» القديم (المحادثة)",icon:"send",col:"gray",hint:"في 4.8 يرد تلقائياً برابط قناة تيليجرام"},fl("show_contact",true))}
   ${extra.map(f=>swRow({key:f.key,name:f.description||f.key,icon:"grid",col:"gray",hint:f.description?f.key:""},f.enabled)).join("")}</div>
  <div class="note" style="margin-top:14px">${ic("shield")} <div>تفاؤل 5.1 بدون حسابات: «صفحات» و«ذكرني» والمحادثات وتسجيل الدخول انشالت من التطبيق، وما ينحفظ على الخادم أي شي يكتبه المستخدم. اللوحة تعرض أرقام مجهولة فقط.</div></div>
  <button class="btn d w" id="logout" style="margin-top:16px">${ic("logout","s")} تسجيل الخروج</button>
  <p class="muted small" style="text-align:center">لوحة تفاؤل 5.1</p>`;
  $("#s-more").innerHTML=h;}

function renderAll(){const lv=S.latest_version;$("#sub").textContent=lv?("تفاؤل · الإصدار "+lv.version):"تفاؤل";renderStats();renderMsgs();renderUpdate();renderApp();renderMore();}

/* ---------------- events ---------------- */
$("#loginForm").onsubmit=async e=>{e.preventDefault();$("#loginErr").textContent="";
  try{await call("/login",{password:$("#pw").value},true);$("#pw").value="";await load();showApp();}catch(err){$("#loginErr").textContent=err.message;}};
$("#refresh").onclick=()=>load().then(()=>toast("تم التحديث"));
function go(s){$$(".tabbar button").forEach(x=>x.classList.toggle("on",x.dataset.s===s));$$(".screen").forEach(x=>x.classList.toggle("hidden",x.id!=="s-"+s));$("#title").textContent=TITLES[s];window.scrollTo(0,0);try{history.replaceState(null,"","#"+s);}catch(e){}}
$$(".tabbar button").forEach(b=>b.onclick=()=>go(b.dataset.s));

document.addEventListener("change",async e=>{const t=e.target;
  if(t.matches("input.sw[data-flag]")){const on=t.checked;t.disabled=true;try{await setFlag(t.dataset.flag,on,t.dataset.name);toast(`«${t.dataset.name}» ${on?"ظاهر":"مخفي"}`);}catch(err){t.checked=!on;}t.disabled=false;
    if($("#s-app").contains(t))renderApp();return;}
  if(t.id==="swCounter"){const v=t.checked;try{await call("/counter",{show_counter:v});S.show_counter=v;toast(v?"العداد ظاهر للمستخدمين":"العداد مخفي");renderMore();}catch(err){t.checked=!v;}return;}
  if(t.id==="swAct"){const v=t.checked;try{await call("/activity/visibility",{show:v});if(A)A.show_activity=v;toast(v?"النشاط ظاهر للمستخدمين":"النشاط مخفي");}catch(err){t.checked=!v;}return;}
});
document.addEventListener("input",e=>{if(e.target.id==="oTitle")$("#oPvT").textContent=e.target.value;if(e.target.id==="oBody")$("#oPvB").textContent=e.target.value;});
document.addEventListener("click",async e=>{const b=e.target.closest("button,[data-exp]");if(!b)return;
  if(b.matches("[data-exp]")){b.classList.toggle("open");return;}
  if(b.matches("[data-showmore]")){b.parentNode.querySelectorAll("[data-more]").forEach(x=>x.hidden=false);b.remove();return;}
  if(b.id==="mNewBtn"){$("#mForm").classList.remove("hidden");b.classList.add("hidden");$("#mBody").focus();return;}
  if(b.id==="mCancel"){$("#mForm").reset();$("#mForm").classList.add("hidden");$("#mNewBtn").classList.remove("hidden");return;}
  if(b.closest("#mType")){mType=b.dataset.v;$$("#mType button").forEach(x=>x.classList.toggle("on",x===b));return;}
  if(b.dataset.ma){const id=b.dataset.id,a=b.dataset.ma;if(a==="delete"&&!confirm(`حذف الرسالة #${id} نهائياً؟`))return;if(a==="deactivate"&&!confirm(`إيقاف الرسالة #${id}؟ تختفي من التطبيق.`))return;
    try{await call(`/messages/${id}/${a}`,{});toast(a==="delete"?"انحذفت":a==="activate"?"اشتغلت ✅":"توقفت");await load();}catch(err){}return;}
  if(b.id==="vClear"){if(!confirm("إلغاء إشعار التحديث عند الكل؟"))return;try{await call("/version",{clear:true});toast("انلغى الإشعار");await load();}catch(err){}return;}
  if(b.id==="logout"){try{await call("/logout",{});}catch(err){}showLogin();return;}
  if(b.dataset.bulk!=null){const on=b.dataset.bulk==="1";const all=[...TILES,...CATS,...EXTRAS];
    if(!confirm(on?"إظهار كل أزرار الرئيسية والتصنيفات والإضافات عند كل المستخدمين؟ (يشمل «الدول» و«ملاحظاتي»)":"إخفاء كل أزرار الرئيسية والتصنيفات والإضافات عن كل المستخدمين؟"))return;
    b.disabled=true;try{for(const o of all){if(fl(o.key,o.def)!==on)await setFlag(o.key,on,o.name);}toast(on?"الكل ظاهر ✅":"الكل مخفي");await load();}catch(err){toast("ما اكتمل، جرّب مرة ثانية");renderApp();}return;}
  if(b.id==="hoSave"){try{await call("/home_order",{order:HO});HOdirty=false;toast("انحفظ الترتيب ✅");await load();}catch(err){}return;}
  if(b.id==="hoReset"){if(!confirm("ترجع الرئيسية للترتيب الافتراضي؟"))return;try{await call("/home_order",{reset:true});HOdirty=false;HO=null;toast("رجع الترتيب الافتراضي");await load();}catch(err){}return;}
  if(b.dataset.tu){const i=+b.dataset.tu;[TABS[i-1],TABS[i]]=[TABS[i],TABS[i-1]];TABSdirty=true;renderApp();return;}
  if(b.dataset.td){const i=+b.dataset.td;[TABS[i+1],TABS[i]]=[TABS[i],TABS[i+1]];TABSdirty=true;renderApp();return;}
  if(b.dataset.tx){if(TABS.length>1){TABS.splice(+b.dataset.tx,1);TABSdirty=true;renderApp();}return;}
  if(b.id==="tabAddBtn"){const v=$("#tabAdd").value;if(v&&TABS.length<6&&!TABS.includes(v)){TABS.push(v);TABSdirty=true;renderApp();}return;}
  if(b.id==="tabSave"){if(!TABS.includes("home")&&!confirm("«الرئيسية» مو في الشريط. تكمل؟"))return;try{await call("/nav",{tabs:TABS,hide_pages:false});TABSdirty=false;toast("انحفظ الشريط ✅");await load();}catch(err){}return;}
  if(b.id==="tabReset"){if(!confirm("إرجاع الشريط الافتراضي؟"))return;try{await call("/nav",{tabs:null,hide_pages:false});TABSdirty=false;TABS=null;toast("رجع الشريط الافتراضي");await load();}catch(err){}return;}
  if(b.id==="iqReset"){if(!confirm("إرجاع أوقات الإقامة الافتراضية؟"))return;try{await call("/iqama",{reset:true});toast("رجعت الافتراضية");await load();}catch(err){}return;}
  if(b.dataset.cdel){const list=((C&&C.cities)||[]).slice();const c=list[+b.dataset.cdel];if(!c||!confirm(`حذف «${c.name_ar}» من القائمة؟`))return;list.splice(+b.dataset.cdel,1);try{await call("/prayer_cities",{cities:list});toast("انحذفت المدينة");await load();}catch(err){}return;}
  if(b.dataset.th){const id=b.dataset.th,m=b.dataset.m,cat=S.catalog||{themes:[]};const t=cat.themes.find(x=>x.id===id);
    try{if(m==="forced"){for(const o of cat.themes){if(o.id!==id&&(S.themes||{})[o.id]==="forced")await call("/themes",{id:o.id,mode:"hidden"});}}
      await call("/themes",{id,mode:m});toast(`«${t?t.name:id}»: ${({forced:"إجباري",optional:"اختياري",hidden:"مخفي"})[m]}`);await load();}catch(err){}return;}
  if(b.dataset.tpl){NT={tpl:b.dataset.tpl};renderApp();return;}
  if(b.dataset.pa){if(b.dataset.pa==="delete"&&!confirm("حذف هذا المحتوى؟"))return;try{await call(`/packs/${b.dataset.id}/${b.dataset.pa}`,{});toast("تم");await load();}catch(err){}return;}
});
document.addEventListener("submit",async e=>{const f=e.target;e.preventDefault();
  if(f.id==="mForm"){const texts={ar:{title:$("#mTitle").value.trim(),body:$("#mBody").value.trim()}};
    $$("textarea[data-ml]").forEach(t=>{const l=t.dataset.ml,ti=document.querySelector(`input[data-ml="${l}"]`).value.trim();if(t.value.trim())texts[l]={title:ti,body:t.value.trim()};});
    if(!texts.ar.body){toast("اكتب النص بالعربي");return;}
    if(!confirm("تنشر الرسالة للمستخدمين الحين؟"))return;
    try{const r=await call("/messages",{type:mType,texts,starts_at:toIso($("#mStart").value),ends_at:toIso($("#mEnd").value),max_version:$("#mMaxV").value.trim()||null});toast(`انشرت الرسالة #${r.id} ✅`);await load();}catch(err){}return;}
  if(f.id==="vForm"){const notes={ar:$("#vNote").value.trim()};$$("[data-vl]").forEach(t=>{if(t.value.trim())notes[t.dataset.vl]=t.value.trim();});
    const v=$("#vLatest").value.trim();if(!confirm(`تنشر إشعار التحديث ${v} للكل؟`))return;
    try{await call("/version",{version:v,min_version:$("#vMin").value.trim()||null,notes,download_url:$("#vUrl").value.trim()});toast("انشر التحديث ✅");await load();}catch(err){}return;}
  if(f.id==="iqForm"){const o={};for(const i of f.querySelectorAll("[data-iq]")){const v=i.value.trim();if(v==="")continue;const n=Number(v);if(!Number.isInteger(n)||n<0||n>120){toast("اكتب رقم من 0 إلى 120");i.focus();return;}o[i.dataset.iq]=n;}
    try{await call("/iqama",{iqama:o});toast("انحفظت أوقات الإقامة ✅");await load();}catch(err){}return;}
  if(f.id==="cityForm"){const d=Object.fromEntries(new FormData(f).entries());const c={name_ar:d.name_ar.trim(),name_en:d.name_en.trim(),country_ar:d.country_ar.trim(),lat:Number(d.lat),lon:Number(d.lon),tz:d.tz.trim()};
    if(!isFinite(c.lat)||!isFinite(c.lon)){toast("الإحداثيات غير صحيحة");return;}
    try{await call("/prayer_cities",{cities:[...((C&&C.cities)||[]),c]});toast(`انضافت «${c.name_ar}» ✅`);await load();}catch(err){}return;}
  if(f.id==="occForm"){const cat=S.catalog||{templates:[]};const t=cat.templates.find(x=>x.id===(NT&&NT.tpl));if(!t)return;
    const title=$("#oTitle").value.trim(),body=$("#oBody").value.trim();if(!title){toast("اكتب عنوان البطاقة");return;}
    if(!confirm(`تنشر مناسبة «${t.name}» للكل؟`))return;
    const pack={schema:1,kind:"ui",title:{ar:t.name},theme:{id:t.id,palette:t.palette,accent:t.accent,force:$("#oForce").checked},home:{cards:[{id:t.id,title:{ar:title},icon:t.ci,color:t.cc,position:"top"}]}};
    if(t.decor)pack.theme.decor={set:t.decor};if(body)pack.home.cards[0].body={ar:body};
    try{await call("/packs",{id:t.id,title:t.name,titles:{ar:t.name},json:JSON.stringify(pack),published:true});
      if($("#oMsg").checked)await call("/messages",{type:"info",texts:{ar:{title,body:body||title}}});
      toast(`انشرت «${t.name}» ✅`);await load();}catch(err){}return;}
  if(f.id==="ctForm"){const ct={};f.querySelectorAll("[data-ct]").forEach(i=>{const v=i.value.trim();if(v)ct[i.dataset.ct]=v;});try{await call("/nav",{contact_title:ct});toast("انحفظ الاسم ✅");await load();}catch(err){}return;}
  if(f.matches("form.lnk")){const L=LINKS.find(x=>x.p===f.dataset.lp);let h=(f.h.value||"").trim().replace(/^https?:\/\/[^/]+\/@?/i,"").replace(/[/?#].*$/,"").replace(/^@/,"");
    const key=L.p+h.toLowerCase().replace(/\./g,"_dot_");
    if(!/^[a-z][a-z0-9_]{0,63}$/.test(key)||!h){toast("اكتب اسم الحساب (حروف إنجليزية وأرقام)");return;}
    if(!confirm(`رابط ${L.name} الجديد:\n${L.url(h.toLowerCase().replace(/\./g,"_dot_"))}\nتحفظه؟`))return;
    try{await setFlag(key,true,L.name);for(const o of (S.flags||[]).filter(x=>x.key.startsWith(L.p)&&x.key!==key&&x.enabled&&x.key!=="youtube_url"))await setFlag(o.key,false);toast(`انحفظ رابط ${L.name} ✅`);await load();}catch(err){}return;}
});

/* drag to reorder (touch + mouse) */
function wireDrag(){const box=$("#hoList");if(!box)return;let drag=null,pid=null,lastY=0,sc=0;
  const num=()=>[...box.children].forEach((el,i)=>el.querySelector(".n").textContent=i+1);
  function place(y){const items=[...box.children].filter(el=>el!==drag);let before=null;for(const el of items){const r=el.getBoundingClientRect();if(y<r.top+r.height/2){before=el;break;}}
    if(before){if(drag.nextSibling!==before)box.insertBefore(drag,before);}else if(box.lastElementChild!==drag)box.appendChild(drag);num();}
  function move(e){if(!drag||e.pointerId!==pid)return;e.preventDefault();lastY=e.clientY;place(lastY);clearInterval(sc);const dir=lastY<80?-1:(lastY>innerHeight-110?1:0);if(dir)sc=setInterval(()=>{scrollBy(0,dir*10);if(drag)place(lastY);},16);}
  function end(e){if(!drag||(e&&e.pointerId!==pid))return;clearInterval(sc);document.removeEventListener("pointermove",move);document.removeEventListener("pointerup",end);document.removeEventListener("pointercancel",end);
    drag.classList.remove("drag");drag=null;const now=[...box.children].map(el=>el.dataset.id);if(now.join()!==HO.join()){HO=now;HOdirty=true;renderApp();}}
  box.addEventListener("pointerdown",e=>{const h=e.target.closest(".h");if(!h||drag)return;e.preventDefault();drag=h.closest(".row");pid=e.pointerId;lastY=e.clientY;drag.classList.add("drag");
    document.addEventListener("pointermove",move,{passive:false});document.addEventListener("pointerup",end);document.addEventListener("pointercancel",end);if(navigator.vibrate)navigator.vibrate(8);});
  box.addEventListener("touchmove",e=>{if(drag)e.preventDefault();},{passive:false});}

if("serviceWorker" in navigator)navigator.serviceWorker.register("/admin/sw.js",{scope:"/admin/"}).catch(()=>{});
load().then(()=>{showApp();const h=(location.hash||"").slice(1);if(TITLES[h])go(h);}).catch(()=>showLogin());

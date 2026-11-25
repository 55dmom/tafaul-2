/* لوحة تفاؤل — «علامة جديد» (v5.2, prepared 2026-11-03, not published).
   Adds one box to «التطبيق»: which Home buttons show the «جديد» pill in the app, for how many days, optional end date per button.
   Talks to GET/POST /admin/api/new_badges only. Loaded after p51.js and uses its helpers (call, toast, box, ic, esc, N, TILES, $). */
(function(){
  let NBS=null,NBdirty=false,NBloading=false,NBopen=false,NBmore=false;
  const fmtD=ms=>{try{return new Date(ms).toLocaleDateString("ar-u-nu-latn",{day:"numeric",month:"long"});}catch(e){return "";}};
  const dateVal=ms=>{if(ms==null)return "";const d=new Date(ms+3*3600000);return d.toISOString().slice(0,10);};   // Riyadh day
  const DAYS=[3,7,14,30,60];
  function cur(){return NBS&&NBS.new_badges?NBS.new_badges:null;}
  function on(id){const c=cur();return !!(c&&c.items.some(i=>i.id===id));}
  function item(id){const c=cur();return c?c.items.find(i=>i.id===id):null;}
  function html(){
    const c=cur();
    if(!c)return `<p class="empty" style="padding:10px">${NBloading?"جاري التحميل…":"ما قدرت أقرأ القائمة، اسحب للتحديث"}</p>`;
    const all=TILES.filter(t=>t.id!=="settings"&&(NBS.ids||[]).includes(t.id));
    const row=t=>{const it=item(t.id),o=!!it;
      return `<div class="row nbrow${o?"":" off"}" data-id="${esc(t.id)}"><span class="ic c-${t.col}">${ic(t.icon)}</span>
        <div class="tx"><b>${esc(t.name.replace(" (تيليجرام)",""))} ${o?`<span class="nbpill">جديد</span>`:""}</b>
        ${o?`<small class="nbend">ينتهي (اختياري): <input type="date" class="nbd" data-nb="${esc(t.id)}" value="${dateVal(it.until)}" aria-label="تاريخ انتهاء العلامة"></small>`:""}</div>
        <input type="checkbox" class="sw nbsw" data-nb="${esc(t.id)}" ${o?"checked":""} aria-label="علامة جديد على ${esc(t.name)}"></div>`;};
    const onL=all.filter(t=>on(t.id)),offL=all.filter(t=>!on(t.id));
    const rows=(onL.length?onL.map(row).join(""):`<p class="empty" style="padding:10px">ما فيه زر عليه علامة الحين</p>`)
      +`</div><details class="nbmore"${NBmore?" open":""}><summary>${ic("plus","s")} أضف العلامة لزر ثاني (${N(offL.length)})</summary><div class="list">${offL.map(row).join("")}</div></details><div>`;
    return `<div class="note" style="margin-bottom:10px">${ic("new")} <div>تطلع علامة <span class="nbpill">جديد</span> صغيرة على الزر في الرئيسية. تختفي عند المستخدم <b>أول ما يفتح الزر</b>، أو بعد المدة اللي تختارها، أو في تاريخ الانتهاء. ما يُرسل شي من جوال المستخدم.</div></div>
      <label class="f">تختفي تلقائياً بعد
        <select class="in" id="nbDays">${DAYS.map(d=>`<option value="${d}" ${d===c.days?"selected":""}>${N(d)} يوم من أول ما يشوفها المستخدم</option>`).join("")}${DAYS.includes(c.days)?"":`<option value="${c.days}" selected>${N(c.days)} يوم</option>`}</select></label>
      <div class="list" style="margin-top:12px">${rows}</div>
      <div class="list" style="margin-top:12px"><div class="row"><span class="ic c-gray">${ic("upd")}</span><div class="tx"><b>علامة مؤقتة للنسخة الحالية 5.1</b><small>تضيف 🆕 بعد اسم الزر لين ينزل التحديث. تغيّر الاسم نفسه (حتى عنوان الصفحة)، وما تختفي لما يفتحه المستخدم.</small></div><input type="checkbox" class="sw" id="nbInterim" ${c.interim?"checked":""}></div></div>
      <p class="muted small">${c.is_default?"القائمة الحالية هي الافتراضية (الأزرار الجديدة في 5.1).":`آخر حفظ ${c.updated?fmtD(c.updated):""}.`} العلامة الكاملة تشتغل من تحديث 5.2 (آيفون وأندرويد).${NBdirty?" <b>عندك تغييرات ما انحفظت.</b>":""}</p>
      <div class="acts"><button class="btn p" id="nbSave" ${NBdirty?"":"disabled"}>حفظ</button><button class="btn" id="nbReset">الافتراضي</button></div>`;
  }
  function sub(){const c=cur();if(!c)return "…";const n=c.items.length;return n?`${N(n)} ${n>=3&&n<=10?"أزرار عليها":"زر عليه"} علامة · ${N(c.days)} يوم`:"ما فيه علامات";}
  function paint(){
    const old=document.getElementById("bx-new");if(old){NBopen=old.open;const m=old.querySelector("details.nbmore");if(m)NBmore=m.open;}
    const h=box("bx-new","new","red","علامة «جديد»",sub(),html(),NBopen);
    if(old){old.outerHTML=h;return;}
    const after=document.getElementById("bx-tiles");if(after)after.insertAdjacentHTML("afterend",h);
  }
  async function fetchNB(){NBloading=true;try{NBS=await call("/new_badges",null,true);}catch(e){NBS=null;}NBloading=false;NBdirty=false;paint();}
  const _renderApp=renderApp;
  renderApp=function(){_renderApp.apply(this,arguments);paint();if(!NBS&&!NBloading)fetchNB();};
  const _renderAll=renderAll;
  renderAll=function(){_renderAll.apply(this,arguments);if(!NBdirty)fetchNB();};
  function edit(f){const c=cur();if(!c)return;f(c);c.is_default=false;NBdirty=true;paint();}
  document.addEventListener("change",e=>{const t=e.target;
    if(t.matches("input.nbsw")){const id=t.dataset.nb,v=t.checked;edit(c=>{c.items=c.items.filter(i=>i.id!==id);if(v)c.items.push({id,at:null,until:null});});return;}
    if(t.matches("input.nbd")){const id=t.dataset.nb,v=t.value;edit(c=>{const it=c.items.find(i=>i.id===id);if(it)it.until=v?Date.parse(v+"T23:59:59+03:00"):null;});return;}
    if(t.id==="nbDays"){const v=parseInt(t.value,10);edit(c=>{c.days=v;});return;}
    if(t.id==="nbInterim"){const v=t.checked;edit(c=>{c.interim=v;});return;}
  });
  document.addEventListener("click",async e=>{const b=e.target.closest("button");if(!b)return;
    if(b.id==="nbSave"){const c=cur();if(!c)return;b.disabled=true;
      try{const r=await call("/new_badges",{items:c.items.map(i=>({id:i.id,until:i.until?dateVal(i.until):null})),days:c.days,interim:!!c.interim});NBS.new_badges=r.new_badges;NBdirty=false;toast("انحفظت علامات «جديد» ✅");paint();}catch(err){b.disabled=false;}return;}
    if(b.id==="nbReset"){if(!confirm("ترجع العلامة للأزرار الافتراضية (الجديدة في 5.1)؟"))return;
      try{const r=await call("/new_badges",{reset:true});NBS.new_badges=r.new_badges;NBdirty=false;toast("رجعت القائمة الافتراضية");paint();}catch(err){}return;}
  });
  const st=document.createElement("style");
  st.textContent=`.nbpill{display:inline-block;background:#1F6FE5;color:#fff;font-size:11px;font-weight:800;line-height:1;padding:4px 8px 3px;border-radius:999px;border:1.5px solid #fff;box-shadow:0 1px 4px rgba(31,111,229,.35);vertical-align:middle;margin-inline-start:4px}
  .nbrow.off .tx b{opacity:.75}details.nbmore{margin-top:10px}details.nbmore>summary{list-style:none;cursor:pointer;color:#1F6FE5;font-weight:700;font-size:14px;padding:10px 4px;display:flex;align-items:center;gap:6px}details.nbmore>summary::-webkit-details-marker{display:none}.nbend{display:flex;align-items:center;gap:6px;margin-top:4px;color:var(--mu)}.nbend input.nbd{font:inherit;font-size:13px;padding:4px 6px;border:1.5px solid var(--line);border-radius:9px;background:#fff;color:var(--ink);min-height:30px}`;
  document.head.appendChild(st);
  if(document.getElementById("s-app")&&document.getElementById("s-app").innerHTML)paint();
})();

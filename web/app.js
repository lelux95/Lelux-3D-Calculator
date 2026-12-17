// Allenamenti a casa: schede, allenamento guidato, diario e progressi. Dati in Firestore, anche offline.
import { initializeApp } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-app.js";
import { getAuth, GoogleAuthProvider, signInWithPopup, signInWithRedirect, getRedirectResult, onAuthStateChanged, signOut } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-auth.js";
import { initializeFirestore, persistentLocalCache, persistentMultipleTabManager, collection, onSnapshot, setDoc, deleteDoc, doc } from "https://www.gstatic.com/firebasejs/10.12.2/firebase-firestore.js";

// Configurazione pubblica: l'accesso ai dati e' protetto dalle regole di Firestore.
// Stesso progetto del Magazzino (ora in magazzino/), raccolte separate: utenti/<uid>/schede e utenti/<uid>/sessioni
const app = initializeApp({
  apiKey: "AIzaSyDq63s8LZBT9ESfvR6-bvPaWqQBQbW6yeA",
  authDomain: "lelux95.github.io/Lelux-3D-Calculator", // login dallo stesso dominio, vedi __/auth
  projectId: "magazzino-ds-lab",
  storageBucket: "magazzino-ds-lab.firebasestorage.app",
  messagingSenderId: "256512928793",
  appId: "1:256512928793:web:89b007d324394247a9ce88",
});
const auth = getAuth(app);
auth.languageCode = "it";
const provider = new GoogleAuthProvider();
provider.setCustomParameters({ prompt: "select_account" });
const fs0 = initializeFirestore(app, { localCache: persistentLocalCache({ tabManager: persistentMultipleTabManager() }) });

const $=i=>document.getElementById(i),esc=s=>String(s??'').replace(/[&<>"']/g,c=>'&#'+c.charCodeAt(0)+';');
const T={corpo:{n:'Corpo libero',a:'rip',w:'ripetizioni'},peso:{n:'Con pesi',a:'rip',b:'kg',w:'ripetizioni'},tempo:{n:'A tempo',a:'sec',w:'secondi'},bici:{n:'Cyclette',a:'min',b:'km',w:'minuti'}};
const CAT={bici:'Cyclette',corpo:'Corpo libero',peso:'Pesi'};
const ES={corpo:[['Piegamenti'],['Squat'],['Affondi'],['Plank','tempo'],['Crunch'],['Ponte glutei'],['Mountain climber'],['Burpees'],['Dip su sedia'],['Superman'],['Plank laterale','tempo']],
  peso:[['Curl bicipiti'],['Rematore con manubrio'],['Spinte sopra la testa'],['Alzate laterali'],['Squat con manubri'],['Affondi con manubri']]};
const catDi=t=>t==='tempo'?'corpo':t;
const id=()=>Date.now().toString(36)+Math.random().toString(36).slice(2,6);
const num=v=>{const n=parseFloat(String(v??'').replace(',','.'));return isFinite(n)&&n>=0?n:0};
const it=n=>String(Math.round(n*100)/100).replace('.',',');
const iso=d=>d.getFullYear()+'-'+String(d.getMonth()+1).padStart(2,'0')+'-'+String(d.getDate()).padStart(2,'0');
const dt=s=>{const[y,m,d]=String(s).split('-').map(Number);return new Date(y,m-1,d)};
const lun=d=>{const x=new Date(d.getFullYear(),d.getMonth(),d.getDate());x.setDate(x.getDate()-(x.getDay()+6)%7);return x};
const fd=(s,o={weekday:'short',day:'numeric',month:'short'})=>dt(s).toLocaleDateString('it-IT',o);
let db=null,utente,load='attesa',errAcc='',stop=[],schede=[],sess=[];
let S={tab:'oggi',draft:null,open:false,sch:null,ex:'',rest:0};
let arm='',armT=0,msgT=0,ac=null,busy=false;
const say=t=>{$('msg').textContent=t;$('msg').hidden=false;clearTimeout(msgT);msgT=setTimeout(()=>$('msg').hidden=true,4500)};
const keep=()=>{try{localStorage.setItem('allenamenti-bozza',JSON.stringify({draft:S.draft,sch:S.sch}))}catch{}};
const last=(nome,skip)=>{const k=nome.trim().toLowerCase();if(k)for(const s of sess)if(s.id!==skip)for(const e of s.items)if(e.nome.trim().toLowerCase()===k)return{s,e}};
// Cyclette: a = minuti, b = km, v = km/h, c = kcal; vm = velocita' scritta a mano
const MIS={b:['Distanza','km'],a:['Tempo','min'],v:['Velocità media','km/h'],c:['Calorie','kcal']};
const vel=x=>num(x.a)&&num(x.b)?Math.round(num(x.b)/num(x.a)*600)/10:0;
const fs=(e,x)=>e.tipo==='bici'?['a','b','v','c'].filter(k=>num(x[k])).map(k=>it(num(x[k]))+' '+MIS[k][1]).join(', '):it(num(x.a))+(T[e.tipo].b&&num(x.b)?' × '+it(num(x.b))+' '+T[e.tipo].b:e.tipo==='tempo'?' s':'');
const sum=e=>e.serie.map(x=>fs(e,x)).join(' · ');
const riga=e=>esc(e.nome)+': '+sum(e);
const blocco=p=>{const l=last(p.nome),k=l&&l.e.tipo===p.tipo?l.e:null,bc=p.tipo==='bici',n=bc?1:Math.max(1,Math.min(20,num(p.n)||k?.serie.length||3));
  return{nome:p.nome,tipo:p.tipo,target:num(p.target),serie:Array.from({length:n},(_,i)=>{const o=!bc&&k&&(k.serie[i]||k.serie.at(-1));return{a:o?it(num(o.a)):p.target?it(num(p.target)):'',b:o&&num(o.b)?it(num(o.b)):'',ok:false}})}};
const avvia=c=>({id:id(),modo:c==='bici'?'bici':'guida',cat:c,nome:CAT[c],data:iso(new Date()),start:Date.now(),last:0,min:'',rec:60,items:c==='bici'?[blocco({nome:'Cyclette',tipo:'bici'})]:[]});
// Una bozza conta solo se contiene qualcosa: aprire e richiudere una schermata non lascia tracce
const piena=d=>!!d&&(d.modo==='bici'?d.items.some(e=>e.serie.some(x=>num(x.a)||num(x.b)||num(x.c))):d.items.length>0);

const BELL='<svg viewBox="0 0 200 230" aria-hidden="true"><path d="M62 92C40 40 62 14 100 14s60 26 38 78" fill="none" stroke="#0f2a8c" stroke-width="24"/><path d="M60 88C42 40 64 14 100 14" fill="none" stroke="#3f66f0" stroke-width="7"/><path d="M100 72c50 0 82 34 82 78 0 32-16 54-36 66H54c-20-12-36-34-36-66 0-44 32-78 82-78z" fill="#ff6b57"/><path d="M128 77c32 10 54 38 54 73 0 32-16 54-36 66H96c44-24 62-84 32-139z" fill="#d94a39"/><circle cx="84" cy="148" r="33" fill="#fff"/></svg>';
const IC={bici:'<circle cx="15" cy="43" r="11"/><circle cx="49" cy="43" r="11"/><path d="M15 43l10-21h18l6 21M25 22l10 21H15M35 43l8-21-3-8h7M20 17h10"/>',corpo:'<circle cx="50" cy="25" r="5"/><path d="M6 49h52M8 46l34-14M42 32v15M25 39l-3 7"/>',peso:'<path d="M20 32h24M14 18v28M20 18v28M44 18v28M50 18v28M8 26v12M56 26v12"/>'};
const ico=c=>`<svg viewBox="0 0 64 60" aria-hidden="true">${IC[c]}</svg>`;
const ultimaDi=c=>sess.find(s=>s.items.some(e=>catDi(e.tipo)===c));
function oggi(){
  const w=lun(new Date()),f=new Date(w);f.setDate(f.getDate()+6);const n=sess.filter(s=>s.data>=iso(w)&&s.data<=iso(f)).length;
  return `<div class="top"><div class="in"><h1>Cosa fai oggi?</h1>${load==='ok'?`<p>${n?n+(n===1?' allenamento':' allenamenti')+' questa settimana':'Nessun allenamento questa settimana'}</p>`:''}</div></div><div class="in">${avviso()}
  ${piena(S.draft)?`<button class="go rip" data-do="riprendi">Riprendi: ${esc(S.draft.nome)}</button>`:''}
  <div class="tre">${Object.entries(CAT).map(([c,n])=>{const u=ultimaDi(c);return`<button data-do="start" data-v="${c}">${ico(c)}<span><b>${n}</b><small>${u?'Ultima volta: '+fd(u.data):'Mai registrato'}</small></span></button>`}).join('')}</div></div>`}
const avviso=()=>load==='attesa'?'<p class="mut" style="margin-top:16px">Carico i tuoi dati…</p>':load==='ko'?'<p class="ex">Non riesco a raggiungere i dati salvati. Controlla la connessione e riapri l’app. Quello che scrivi ora resta in bozza.</p>':'';

const campo=(p,v,u,w='',l='')=>`<div class="u ${w}"><input id="f-${p}" data-p="${p}" inputmode="decimal" autocomplete="off" aria-label="${l}" value="${esc(v)}"><i>${u}</i></div>`;
const tipi=v=>Object.entries(T).map(([k,t])=>`<option value="${k}"${k===v?' selected':''}>${t.n}</option>`).join('');
const bici=(e,i,gu)=>{const x=e.serie[0],c=(k,n)=>`<label>${n}${campo(`items.${i}.serie.0.${k}`,x[k],MIS[k][1],'',n)}</label>`;
  return`<div class="bici">${c('a','Tempo')}${c('b','Distanza')}${c('v','Velocità media')}${c('c','Calorie')}</div>${gu?`<div class="row" style="margin-top:10px"><span class="gr mut">Segna come fatta</span><button class="ok" style="width:52px" aria-pressed="${x.ok}" aria-label="Cyclette fatta" data-do="ok" data-i="${i}" data-j="0">✓</button></div>`:''}`};
const scelte=c=>{const v=new Map();for(const x of sess)for(const e of x.items)if(catDi(e.tipo)===c&&!v.has(e.nome.trim().toLowerCase()))v.set(e.nome.trim().toLowerCase(),[e.nome,e.tipo]);
  for(const[n,t]of ES[c]||[])if(!v.has(n.toLowerCase()))v.set(n.toLowerCase(),[n,t||c]);
  const su=new Set(S.draft.items.map(e=>e.nome.trim().toLowerCase()));return[...v].filter(([k])=>!su.has(k)).map(([,x])=>x).slice(0,12)};
function editor(){
  const d=S.draft,ed=d.modo==='diario',gu=d.modo==='guida',c=d.cat||catDi(d.items.find(e=>e.tipo!=='bici')?.tipo||(d.items.length?'bici':'corpo'));
  const sk=schede.filter(x=>x.items.some(e=>catDi(e.tipo)===c)),ul=ultimaDi(c);
  return `<div class="top"><div class="in"><button class="back" data-do="pausa">‹ Indietro</button><h1 style="overflow-wrap:anywhere">${esc(ed?'Modifica':d.nome)}</h1></div></div><div class="in">
  ${ed?`<section class="g3" style="grid-template-columns:2fr 1fr"><label>Nome<input id="f-nome" data-p="nome" value="${esc(d.nome)}"></label><label>Minuti<input id="f-min" data-p="min" inputmode="numeric" value="${esc(d.min)}"></label></section>`:''}
  ${gu&&!d.items.length&&(sk.length||ul)?`<section><h2>Parti da qui</h2><div class="acts">${ul?`<button class="go" data-do="ripeti" data-v="${esc(ul.id)}">Ripeti l’ultimo (${fd(ul.data,{day:'numeric',month:'short'})})</button>`:''}${sk.map(x=>`<button data-do="usaS" data-v="${esc(x.id)}">${esc(x.nome)}</button>`).join('')}</div></section>`:''}
  ${d.items.map((e,i)=>{const t=T[e.tipo],l=last(e.nome,d.id),same=l&&l.e.tipo===e.tipo;
    const su=same&&gu&&e.tipo!=='bici'&&e.target&&l.e.serie.length>=e.serie.length&&l.e.serie.every(x=>num(x.a)>=e.target);
    return`<div class="ex">${d.modo==='bici'?'':`<div class="row"><h3 class="gr">${esc(e.nome)}</h3><button class="txt" data-do="viaE" data-i="${i}">${arm==='viaE'+i?'Tocca ancora':'Togli'}</button></div>`}
    ${same&&!ed?`<p class="mut">Ultima volta: ${sum(l.e)}${su?'. Prova ad aumentare un po’.':''}</p>`:''}
    ${e.tipo==='bici'?bici(e,i,gu):e.serie.map((x,j)=>`<div class="set"${gu?'':' style="grid-template-columns:24px repeat(2,minmax(0,1fr))"'}><b>${j+1}</b>${campo(`items.${i}.serie.${j}.a`,x.a,t.a,t.b?'':'w2',t.w+' serie '+(j+1))}${t.b?campo(`items.${i}.serie.${j}.b`,x.b,t.b,'',t.b+' serie '+(j+1)):''}${gu?`<button class="ok" aria-pressed="${x.ok}" aria-label="Serie ${j+1} fatta" data-do="ok" data-i="${i}" data-j="${j}">✓</button>`:''}</div>`).join('')}
    ${e.tipo==='bici'?'':`<div class="row" style="margin-top:10px"><button data-do="piu" data-i="${i}">+ Serie</button>${e.serie.length>1?`<button data-do="meno" data-i="${i}">− Serie</button>`:''}</div>`}</div>`}).join('')}
  ${c==='bici'?'':`<section><h2>${d.items.length?'Aggiungi un altro esercizio':'Scegli un esercizio'}</h2><div class="chips">${scelte(c).map(([n,t])=>`<button data-do="scegli" data-v="${esc(n)}" data-t="${t}">${esc(n)}</button>`).join('')}</div>
  <div class="g3" style="grid-template-columns:minmax(0,1fr) auto"><label>Un altro<input id="nE" autocomplete="off" placeholder="Nome dell’esercizio"></label><button data-do="addE" data-t="${c}">Aggiungi</button></div></section>`}
  ${d.items.length?`<section><label style="max-width:200px">Data<input id="f-data" type="date" data-p="data" value="${esc(d.data)}"></label></section>
  <div class="acts"><button class="go" data-do="salva"${busy?' disabled':''}>Salva</button>${piena(d)||ed?`<button class="txt" data-do="annulla">${arm==='annulla'?'Tocca ancora per scartare':ed?'Annulla le modifiche':'Scarta'}</button>`:''}</div>`:`<div class="acts"><button class="txt" data-do="tab" data-v="schede">${schede.length?'Gestisci le schede':'Crea una scheda con i tuoi esercizi'}</button></div>`}</div>`}

function listaS(){return `<div class="top"><div class="in"><button class="back" data-do="tab" data-v="oggi">‹ Indietro</button><h1>Schede</h1><p>Gli esercizi che ripeti, pronti da richiamare.</p></div></div><div class="in">${avviso()}<div class="list">${schede.map(s=>`<div class="item row"><div class="gr"><h3>${esc(s.nome)}</h3><p>${s.items.map(e=>esc(e.nome)+(e.tipo==='bici'?(num(e.target)?' '+it(num(e.target))+' min':''):' '+num(e.n)+(num(e.target)?'×'+it(num(e.target))+(e.tipo==='tempo'?' s':''):' serie'))).join(', ')}</p></div><button data-do="modS" data-v="${esc(s.id)}">Modifica</button></div>`).join('')||'<p class="mut">Non hai ancora schede.</p>'}</div><div class="acts"><button class="go" data-do="nuovaS">Nuova scheda</button></div></div>`}
function edS(){const s=S.sch;return `<div class="top"><div class="in"><h1>${s.edit?'Modifica scheda':'Nuova scheda'}</h1></div></div><div class="in"><section class="g3" style="grid-template-columns:2fr 1.2fr"><label>Nome della scheda<input id="s-nome" data-p="nome" value="${esc(s.nome)}" placeholder="Es. Gambe e addome"></label><label>Recupero (secondi)<input id="s-rec" data-p="rec" inputmode="numeric" value="${esc(s.rec)}"></label></section>
  ${s.items.map((e,i)=>`<div class="ex"><div class="g3" style="grid-template-columns:1fr 1fr;margin-top:0"><label>Esercizio<input id="s-${i}-nome" data-p="items.${i}.nome" list="nomi" autocomplete="off" value="${esc(e.nome)}"></label><label>Tipo<select id="s-${i}-tipo" data-p="items.${i}.tipo" data-re="1">${tipi(e.tipo)}</select></label></div><div class="g3" style="grid-template-columns:1fr 1fr">${e.tipo==='bici'?'':`<label>Serie<input id="s-${i}-n" data-p="items.${i}.n" inputmode="numeric" value="${esc(e.n)}"></label>`}<label>${e.tipo==='bici'?'Minuti':T[e.tipo].w[0].toUpperCase()+T[e.tipo].w.slice(1)+' per serie'}<input id="s-${i}-t" data-p="items.${i}.target" inputmode="numeric" value="${esc(e.target)}"></label></div><div class="row" style="margin-top:10px">${i?`<button data-do="suS" data-i="${i}">Sposta su</button>`:''}<button class="txt" data-do="viaS" data-i="${i}">Togli</button></div></div>`).join('')}
  <div class="acts"><button data-do="addS">+ Esercizio</button><button class="go" data-do="salvaS"${busy?' disabled':''}>${busy?'Salvo…':'Salva scheda'}</button><button class="txt" data-do="chiudiS">Annulla</button>${s.edit?`<button class="txt" data-do="delS">${arm==='delS'?'Tocca ancora per eliminare':'Elimina scheda'}</button>`:''}</div></div>`}

function storico(){
  const w0=lun(new Date()),sett=Array.from({length:8},(_,i)=>{const a=new Date(w0);a.setDate(a.getDate()-7*(7-i));const b=new Date(a);b.setDate(b.getDate()+6);return{l:a.toLocaleDateString('it-IT',{day:'numeric',month:'short'}),n:sess.filter(s=>s.data>=iso(a)&&s.data<=iso(b)).length}});
  const mx=Math.max(1,...sett.map(s=>s.n)),nomi=[...new Map(sess.flatMap(s=>s.items).map(e=>[e.nome.trim().toLowerCase(),e.nome])).values()].sort((a,b)=>a.localeCompare(b,'it'));
  const sel=nomi.includes(S.ex)?S.ex:nomi[0],pts=[],mi=MIS[S.mis]?S.mis:'b';let tp='';
  if(sel)for(const s of sess){const e=s.items.find(e=>e.nome.trim().toLowerCase()===sel.trim().toLowerCase());if(!e)continue;tp=tp||e.tipo;if(e.tipo!==tp)continue;if(tp==='bici'){const x=e.serie[0]||{},v=mi==='v'?num(x.v)||vel(x):num(x[mi]);if(v)pts.push({s,v});if(pts.length===10)break;continue}const kg=tp==='peso'&&e.serie.some(x=>num(x.b));pts.push({s,v:e.serie.reduce((t,x)=>t+num(x.a)*(tp==='peso'?num(x.b):1),0)});if(pts.length===10)break}
  pts.reverse();const pm=Math.max(1,...pts.map(p=>p.v)),un=tp==='bici'?MIS[mi][1]:tp==='peso'?'kg':tp?T[tp].a:'';
  return `<div class="top"><div class="in"><h1>Storico</h1><p>${sess.length} ${sess.length===1?'allenamento registrato':'allenamenti registrati'}</p></div></div><div class="in">${avviso()}${sess.length?`
  <section><div class="list">${(S.tutti?sess:sess.slice(0,5)).map(s=>`<div class="item"><div class="row"><div class="gr"><h3>${esc(s.nome)}</h3><p>${fd(s.data,{weekday:'short',day:'numeric',month:'short',year:'numeric'})}${num(s.min)?', '+it(num(s.min))+' min':''}</p></div><button class="txt" data-do="modA" data-v="${esc(s.id)}">Modifica</button><button class="txt" data-do="delA" data-v="${esc(s.id)}">${arm==='delA'+s.id?'Tocca ancora':'Elimina'}</button></div><p>${s.items.map(riga).join('<br>')}</p></div>`).join('')}</div>${sess.length>5&&!S.tutti?`<div class="acts"><button data-do="tutti">Mostra tutti (${sess.length})</button></div>`:''}</section>  <section><h2>Progressi</h2><label style="margin-top:10px">Esercizio<select id="pEx">${nomi.map(n=>`<option${n===sel?' selected':''}>${esc(n)}</option>`).join('')}</select></label>${tp==='bici'?`<label style="margin-top:10px">Dato<select id="pMis">${Object.entries(MIS).map(([k,m])=>`<option value="${k}"${k===mi?' selected':''}>${m[0]}</option>`).join('')}</select></label>`:''}<p class="mut" style="margin-top:8px">${tp==='bici'?(pts.length?MIS[mi][0]+' per allenamento':'Nessun valore registrato per questo dato.'):tp==='peso'?'Peso totale sollevato (ripetizioni × kg)':'Totale '+(T[tp]?.w||'')} per allenamento</p><div class="bars">${pts.map(p=>`<div><span>${fd(p.s.data,{day:'numeric',month:'short'})}</span><i style="width:${p.v/pm*100}%"></i><b>${it(p.v)} ${un}</b></div>`).join('')}</div></section>
  <section><h2>Allenamenti per settimana</h2><div class="bars">${sett.map(s=>`<div><span>${s.l}</span><i style="width:${s.n/mx*100}%"></i><b>${s.n}</b></div>`).join('')}</div></section>
<div class="acts"><button data-do="csv">Scarica copia per Excel (CSV)</button></div>`:load==='ok'?'<section><h2>Qui vedrai i tuoi progressi</h2><p class="mut" style="margin-top:8px">Registra il primo allenamento e torna qui: troverai le settimane, i progressi per esercizio e l’elenco completo.</p></section>':''}<section><h2>Account</h2><p class="mut" style="margin-top:6px;overflow-wrap:anywhere">${esc(utente?.email)}</p><div class="acts"><button data-do="esci">Esci</button></div></section></div>`}

const inEd=()=>S.tab==='oggi'&&S.open&&S.draft||S.tab==='schede'&&S.sch;
const accedi=()=>`<div class="top" style="padding-block:60px">${BELL}<div class="in"><h1 style="max-width:8em">Allenamenti a casa</h1><p style="max-width:15em">Schede, recupero e progressi, sempre con te.</p></div></div><div class="in"><div class="acts"><button class="go" data-do="entra">Accedi con Google</button></div>${errAcc?`<p class="ex">${esc(errAcc)}</p>`:''}</div>`;
function render(){
  document.querySelector('nav').hidden=!utente;schermo();
  if(!utente){$('app').innerHTML=utente===null?accedi():'';return}
  $('app').innerHTML=S.tab==='oggi'?(S.open&&S.draft?editor():oggi()):S.tab==='schede'?(S.sch?edS():listaS()):storico();
  document.querySelectorAll('nav button').forEach(b=>b.dataset.v===(S.tab==='schede'?'oggi':S.tab)?b.setAttribute('aria-current','page'):b.removeAttribute('aria-current'));
  $('nomi').innerHTML=[...new Set([...schede.flatMap(s=>s.items),...sess.flatMap(s=>s.items)].map(e=>e.nome).concat(Object.values(ES).flat().map(x=>x[0])))].map(n=>`<option value="${esc(n)}">`).join('')}
const vai=()=>{arm='';render();scrollTo(0,0)};
const due=k=>{if(arm===k){arm='';return true}arm=k;clearTimeout(armT);armT=setTimeout(()=>{if(arm===k){arm='';if(!document.activeElement?.matches('input,select'))render()}},4000);render();return false};
const scrivi=async f=>{if(!db){say('Salvataggio non disponibile ora: la bozza resta qui, riprova tra poco.');return false}busy=true;render();try{await f();return true}catch(e){say(e?.code==='quota_exceeded'?'Spazio esaurito: elimina qualche vecchio allenamento.':'Non sono riuscito a salvare. La bozza è ancora qui: riprova.');return false}finally{busy=false;render()}};
const suona=()=>{try{navigator.vibrate?.([200,100,200])}catch{}try{[0,.25].forEach(t=>{const o=ac.createOscillator(),g=ac.createGain();o.frequency.value=880;g.gain.value=.25;o.connect(g).connect(ac.destination);o.start(ac.currentTime+t);o.stop(ac.currentTime+t+.15)})}catch{}};
const tick=()=>{if(!S.rest){$('rest').hidden=true;return}const r=Math.ceil((S.rest-Date.now())/1000);if(r<=0){S.rest=0;$('rest').hidden=true;suona();say('Recupero finito: prossima serie!');return}$('rest').hidden=false;$('sec').textContent=Math.floor(r/60)+':'+String(r%60).padStart(2,'0')};
setInterval(tick,250);

const A={
  tab:b=>{S.tab=b.dataset.v;if(S.tab!=='schede'||!piena(S.draft))S.open=false;if(!piena(S.draft)&&S.draft?.modo!=='diario')S.draft=null;vai()},
  riprendi:()=>{S.open=true;vai()},pausa:()=>{S.open=false;if(S.draft.modo==='diario'){S.draft=null;S.tab='storico'}else if(!piena(S.draft))S.draft=null;vai()},
  start:b=>{if(piena(S.draft)){S.open=true;vai();say('Hai già un allenamento aperto: salvalo o scartalo prima.');return}S.draft=avvia(b.dataset.v);S.open=true;vai()},
  usaS:b=>{const x=schede.find(x=>x.id===b.dataset.v),d=S.draft;d.nome=x.nome;d.rec=num(x.rec);d.items=x.items.map(blocco);vai()},
  ripeti:b=>{const x=sess.find(x=>x.id===b.dataset.v),d=S.draft;d.nome=x.nome;d.items=x.items.map(e=>blocco({nome:e.nome,tipo:e.tipo,n:e.serie.length}));vai()},
  scegli:b=>{S.draft.items.push(blocco({nome:b.dataset.v,tipo:b.dataset.t}));render();document.querySelectorAll('.ex')[S.draft.items.length-1].scrollIntoView({block:'center'})},
  ok:b=>{const d=S.draft,x=d.items[b.dataset.i].serie[b.dataset.j];if(!x.ok&&!num(x.a)){say('Scrivi prima quanto hai fatto.');$(`f-items.${b.dataset.i}.serie.${b.dataset.j}.a`).focus();return}x.ok=!x.ok;b.setAttribute('aria-pressed',x.ok);if(x.ok){d.last=Date.now();try{ac=ac||new(window.AudioContext||window.webkitAudioContext)();ac.resume()}catch{}if(d.rec>0&&d.items.some(e=>e.serie.some(y=>!y.ok)))S.rest=Date.now()+d.rec*1000}else S.rest=0;tick()},
  plus:()=>{S.rest+=15000;tick()},skip:()=>{S.rest=0;tick()},
  piu:b=>{const s=S.draft.items[b.dataset.i].serie,u=s.at(-1);s.push({a:u.a,b:u.b,ok:false});render()},
  meno:b=>{S.draft.items[b.dataset.i].serie.pop();render()},
  viaE:b=>{if(due('viaE'+b.dataset.i)){S.draft.items.splice(b.dataset.i,1);render()}},
  addE:b=>{const n=$('nE').value.trim();if(!n){say('Scrivi il nome dell’esercizio.');$('nE').focus();return}const c=b.dataset.t,l=last(n)?.e.tipo;A.scegli({dataset:{v:n,t:l&&catDi(l)===c?l:c}})},
  annulla:()=>{if(due('annulla')){const ed=S.draft.edit;S.draft=null;S.open=false;S.rest=0;if(ed)S.tab='storico';tick();vai()}},
  salva:async()=>{const d=S.draft,sp=d.modo==='guida'&&d.items.some(e=>e.serie.some(x=>x.ok));
    // Se hai spuntato delle serie si salvano quelle; senza spunte si salva tutto cio' che e' compilato
    const items=d.items.map(e=>({nome:e.nome,tipo:e.tipo,serie:e.serie.filter(x=>num(x.a)&&(!sp||x.ok)).map(x=>e.tipo==='bici'?{a:num(x.a),b:num(x.b),v:num(x.v),c:num(x.c)}:T[e.tipo].b?{a:num(x.a),b:num(x.b)}:{a:num(x.a)})})).filter(e=>e.serie.length);
    if(!items.length){say(d.modo==='bici'?'Scrivi almeno il tempo.':'Scrivi almeno una serie.');return}
    if(!/^\d{4}-\d\d-\d\d$/.test(d.data)){say('Scegli la data.');return}
    const min=d.modo==='bici'?items[0].serie[0].a:d.modo==='diario'?num(d.min):d.last&&d.data===iso(new Date(d.start))?Math.max(1,Math.round((d.last-d.start)/60000)):0;
    const ns=items.reduce((t,e)=>t+e.serie.length,0),tx=d.modo==='guida'?'Salvato: '+ns+(ns===1?' serie.':' serie.'):'Salvato.';
    if(await scrivi(()=>db.doc('sessioni/'+d.id).set({nome:d.nome.trim()||'Allenamento',data:d.data,min,creato:d.start,items}))){S.draft=null;S.open=false;S.rest=0;S.tab='storico';keep();tick();vai();say(tx)}},
  nuovaS:()=>{S.tab='schede';S.sch=S.sch||{id:id(),nome:'',rec:'60',items:[{nome:'',tipo:'corpo',n:'3',target:''}]};vai()},
  modS:b=>{const s=schede.find(s=>s.id===b.dataset.v);S.sch={...structuredClone(s),edit:true};vai()},
  addS:()=>{S.sch.items.push({nome:'',tipo:'corpo',n:'3',target:''});render();$(`s-${S.sch.items.length-1}-nome`).focus()},
  viaS:b=>{S.sch.items.splice(b.dataset.i,1);render()},
  suS:b=>{const l=S.sch.items,i=+b.dataset.i;[l[i-1],l[i]]=[l[i],l[i-1]];render()},
  chiudiS:()=>{S.sch=null;vai()},
  salvaS:async()=>{const s=S.sch,items=s.items.filter(e=>e.nome.trim()).map(e=>({nome:e.nome.trim(),tipo:e.tipo,n:e.tipo==='bici'?1:Math.max(1,Math.min(20,Math.round(num(e.n))||3)),target:num(e.target)}));
    if(!s.nome.trim()){say('Dai un nome alla scheda.');$('s-nome').focus();return}if(!items.length){say('Aggiungi almeno un esercizio.');return}
    if(await scrivi(()=>db.doc('schede/'+s.id).set({nome:s.nome.trim(),rec:num(s.rec),items}))){S.sch=null;keep();vai();say('Scheda salvata.')}},
  delS:async()=>{if(due('delS')){const k=S.sch.id;if(await scrivi(()=>db.doc('schede/'+k).delete())){S.sch=null;keep();vai();say('Scheda eliminata. Gli allenamenti fatti restano.')}}},
  modA:b=>{if(piena(S.draft)){S.tab='oggi';S.open=true;vai();say('Hai già un allenamento aperto: salvalo o scartalo prima.');return}const s=sess.find(s=>s.id===b.dataset.v);S.draft={id:s.id,modo:'diario',edit:true,nome:s.nome,data:s.data,min:num(s.min)?it(num(s.min)):'',start:s.creato||Date.now(),last:0,rec:0,items:s.items.map(e=>({nome:e.nome,tipo:e.tipo,target:0,serie:e.serie.map(x=>({a:it(num(x.a)),b:num(x.b)?it(num(x.b)):'',...(e.tipo==='bici'&&{v:num(x.v)||vel(x)?it(num(x.v)||vel(x)):'',c:num(x.c)?it(num(x.c)):'',vm:!!num(x.v)&&Math.abs(num(x.v)-vel(x))>.06}),ok:true}))}))};S.tab='oggi';S.open=true;vai()},
  delA:async b=>{const k=b.dataset.v;if(due('delA'+k)&&await scrivi(()=>db.doc('sessioni/'+k).delete()))say('Allenamento eliminato.')},
  csv:async()=>{const q=v=>'"'+String(v).replace(/"/g,'""')+'"',r=[['Data','Allenamento','Minuti','Esercizio','Tipo','Serie','Valore','Unità','Kg o km','Km/h','Kcal']];for(const s of sess)for(const e of s.items)e.serie.forEach((x,i)=>r.push([s.data,s.nome,it(num(s.min)),e.nome,T[e.tipo].n,i+1,it(num(x.a)),T[e.tipo].a,x.b?it(num(x.b)):'',x.v?it(num(x.v)):'',x.c?it(num(x.c)):'']));
    const u=URL.createObjectURL(new Blob(['\ufeff'+r.map(l=>l.map(q).join(';')).join('\r\n')],{type:'text/csv'})),l=document.createElement('a');l.href=u;l.download='allenamenti.csv';l.click();setTimeout(()=>URL.revokeObjectURL(u),5000)},
  entra:async()=>{errAcc='';try{await signInWithPopup(auth,provider)}catch(e){if(['auth/popup-blocked','auth/operation-not-supported-in-this-environment','auth/cancelled-popup-request'].includes(e.code))await signInWithRedirect(auth,provider);else if(e.code!=='auth/popup-closed-by-user'){errAcc='Accesso non riuscito: '+(e.code||e.message);render()}}},
  tutti:()=>{S.tutti=true;render()},
  esci:()=>signOut(auth)
};
document.addEventListener('click',e=>{const b=e.target.closest('[data-do]');if(b&&!b.disabled){A[b.dataset.do](b);keep()}});
const scritto=e=>{const el=e.target;if(el.id==='pMis'){if(e.type==='change'){S.mis=el.value;render()}return}if(el.id==='pEx'){if(e.type==='change'){S.ex=el.value;render()}return}const p=el.dataset?.p;if(!p)return;let o=S.tab==='schede'?S.sch:S.draft;if(!o)return;const k=p.split('.'),z=k.pop();for(const x of k)o=o[x];o[z]=el.value;const bv=/^items\.(\d+)\.serie\.0\.([abv])$/.exec(p);if(bv&&S.tab==='oggi'&&S.draft.items[bv[1]].tipo==='bici'){if(bv[2]==='v')o.vm=!!el.value.trim();else if(!o.vm){o.v=vel(o)?it(vel(o)):'';$(`f-items.${bv[1]}.serie.0.v`).value=o.v}}keep();if(el.dataset.re&&e.type==='change')render();const m=/^items\.(\d+)\.serie\.(\d+)\.b$/.exec(p);if(m&&e.type==='change'&&el.value){S.draft.items[m[1]].serie.forEach((x,j)=>{if(j>m[2]&&!x.b){x.b=el.value;$(`f-items.${m[1]}.serie.${j}.b`).value=el.value}});keep()}};
document.addEventListener('input',scritto);document.addEventListener('change',scritto);

const valida=(x,s)=>({...s,id:x.id,nome:String(s.nome??''),items:(Array.isArray(s.items)?s.items:[]).filter(e=>e&&T[e.tipo]).map(e=>({...e,nome:String(e.nome??''),serie:Array.isArray(e.serie)?e.serie:[]}))});
const aggiorna=()=>{if(!inEd()&&!document.activeElement?.matches('select'))render()};

// Offline la scrittura si conferma solo al ritorno della rete: non la si attende, resta salvata sul telefono.
const inviata = (p) => { p.catch((e) => say('Salvataggio rifiutato: ' + e.code)); };
const archivio = (uid) => ({
  doc: (p) => ({ set: (d) => inviata(setDoc(doc(fs0, 'utenti/' + uid + '/' + p), d)), delete: () => inviata(deleteDoc(doc(fs0, 'utenti/' + uid + '/' + p))) }),
  collection: (c) => ({ onSnapshot: (ok, ko) => onSnapshot(collection(fs0, 'utenti/' + uid + '/' + c), ok, ko) }),
});

// Schermo acceso durante l'allenamento guidato
let blocco0 = null;
async function schermo() {
  const serve = !!(utente && S.tab === 'oggi' && S.open && S.draft?.modo === 'guida');
  if (!serve) { blocco0?.release?.().catch(() => {}); blocco0 = null; return; }
  if (blocco0 || document.visibilityState !== 'visible' || !navigator.wakeLock) return;
  blocco0 = {};
  try { const w = await navigator.wakeLock.request('screen'); blocco0 = w; w.addEventListener('release', () => { if (blocco0 === w) blocco0 = null; }); } catch { blocco0 = null; }
}
document.addEventListener('visibilitychange', schermo);

try { const b = JSON.parse(localStorage.getItem('allenamenti-bozza') || '{}'); S.draft = b.draft || null; S.sch = b.sch || null; } catch {}
getRedirectResult(auth).catch((e) => { errAcc = 'Accesso non riuscito: ' + (e.code || e.message); if (utente === null) render(); });
onAuthStateChanged(auth, (u) => {
  stop.forEach((f) => f()); stop = []; db = null; schede = []; sess = []; load = 'attesa';
  utente = u || null;
  if (!u) { S.tab = 'oggi'; S.open = false; S.rest = 0; tick(); render(); return; }
  errAcc = '';
  db = archivio(u.uid);
  const ko = (e) => {
    if (e.code === 'permission-denied') { errAcc = 'L’account ' + u.email + ' non è autorizzato.'; const m = errAcc; signOut(auth).then(() => { errAcc = m; render(); }); return; }
    load = 'ko'; aggiorna();
  };
  stop.push(db.collection('schede').onSnapshot((q) => { schede = q.docs.map((x) => valida(x, x.data())).sort((a, b) => a.nome.localeCompare(b.nome, 'it')); aggiorna(); }, ko));
  stop.push(db.collection('sessioni').onSnapshot((q) => { sess = q.docs.map((x) => valida(x, x.data())).map((s) => ({ ...s, data: String(s.data) })).sort((a, b) => b.data.localeCompare(a.data) || num(b.creato) - num(a.creato)); load = 'ok'; aggiorna(); }, ko));
  render();
});
if ('serviceWorker' in navigator) navigator.serviceWorker.register('sw.js').catch(() => {});

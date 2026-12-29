/* OneBerlinMusic im Browser. Musik, Hörbücher und Alben kommen aus derselben Quelle wie in der App. */
(function(){
'use strict';
var root=document.getElementById('kb');if(!root)return;
var C=JSON.parse(root.getAttribute('data-cfg'));
var I={play_arrow:[24,'M8 6.82v10.36c0 .79.87 1.27 1.54.84l8.14-5.18a1 1 0 0 0 0-1.69L9.54 5.98A.998.998 0 0 0 8 6.82z'],pause:[24,'M8 19c1.1 0 2-.9 2-2V7c0-1.1-.9-2-2-2s-2 .9-2 2v10c0 1.1.9 2 2 2zm6-12v10c0 1.1.9 2 2 2s2-.9 2-2V7c0-1.1-.9-2-2-2s-2 .9-2 2z'],home:[24,'M10 19v-5h4v5c0 .55.45 1 1 1h3c.55 0 1-.45 1-1v-7h1.7c.46 0 .68-.57.33-.87L12.67 3.6c-.38-.34-.96-.34-1.34 0l-8.36 7.53c-.34.3-.13.87.33.87H5v7c0 .55.45 1 1 1h3c.55 0 1-.45 1-1z'],search:[24,'M15.5 14h-.79l-.28-.27a6.5 6.5 0 0 0 1.48-5.34c-.47-2.78-2.79-5-5.59-5.34a6.505 6.505 0 0 0-7.27 7.27c.34 2.8 2.56 5.12 5.34 5.59a6.5 6.5 0 0 0 5.34-1.48l.27.28v.79l4.25 4.25c.41.41 1.08.41 1.49 0 .41-.41.41-1.08 0-1.49L15.5 14zm-6 0C7.01 14 5 11.99 5 9.5S7.01 5 9.5 5 14 7.01 14 9.5 11.99 14 9.5 14z'],radio:[24,'M3.24 6.15C2.51 6.43 2 7.17 2 8v12c0 1.1.9 2 2 2h16a2 2 0 0 0 2-2V8c0-1.1-.9-2-2-2H8.3l7.43-3c.46-.19.68-.71.49-1.17a.894.894 0 0 0-1.17-.49L3.24 6.15zM7 20c-1.66 0-3-1.34-3-3s1.34-3 3-3 3 1.34 3 3-1.34 3-3 3zm13-8h-2v-1c0-.55-.45-1-1-1s-1 .45-1 1v1H4V9c0-.55.45-1 1-1h14c.55 0 1 .45 1 1v3z'],person:[24,'M12 12c2.21 0 4-1.79 4-4s-1.79-4-4-4-4 1.79-4 4 1.79 4 4 4zm0 2c-2.67 0-8 1.34-8 4v1c0 .55.45 1 1 1h14c.55 0 1-.45 1-1v-1c0-2.66-5.33-4-8-4z'],skip_next:[24,'m7.58 16.89 5.77-4.07c.56-.4.56-1.24 0-1.63L7.58 7.11C6.91 6.65 6 7.12 6 7.93v8.14c0 .81.91 1.28 1.58.82zM16 7v10c0 .55.45 1 1 1s1-.45 1-1V7c0-.55-.45-1-1-1s-1 .45-1 1z'],skip_previous:[24,'M7 6c.55 0 1 .45 1 1v10c0 .55-.45 1-1 1s-1-.45-1-1V7c0-.55.45-1 1-1zm3.66 6.82 5.77 4.07c.66.47 1.58-.01 1.58-.82V7.93c0-.81-.91-1.28-1.58-.82l-5.77 4.07a1 1 0 0 0 0 1.64z'],shuffle:[24,'M10.59 9.17 6.12 4.7a.996.996 0 1 0-1.41 1.41l4.46 4.46 1.42-1.4zm4.76-4.32 1.19 1.19L4.7 17.88a.996.996 0 1 0 1.41 1.41L17.96 7.46l1.19 1.19a.5.5 0 0 0 .85-.36V4.5c0-.28-.22-.5-.5-.5h-3.79a.5.5 0 0 0-.36.85zm-.52 8.56-1.41 1.41 3.13 3.13-1.2 1.2a.5.5 0 0 0 .36.85h3.79c.28 0 .5-.22.5-.5v-3.79c0-.45-.54-.67-.85-.35l-1.19 1.19-3.13-3.14z'],repeat:[24,'M7 7h10v1.79c0 .45.54.67.85.35l2.79-2.79c.2-.2.2-.51 0-.71l-2.79-2.79a.5.5 0 0 0-.85.36V5H6c-.55 0-1 .45-1 1v4c0 .55.45 1 1 1s1-.45 1-1V7zm10 10H7v-1.79c0-.45-.54-.67-.85-.35l-2.79 2.79c-.2.2-.2.51 0 .71l2.79 2.79a.5.5 0 0 0 .85-.36V19h11c.55 0 1-.45 1-1v-4c0-.55-.45-1-1-1s-1 .45-1 1v3z'],repeat_one:[24,'M7 7h10v1.79c0 .45.54.67.85.35l2.79-2.79c.2-.2.2-.51 0-.71l-2.79-2.79a.5.5 0 0 0-.85.36V5H6c-.55 0-1 .45-1 1v4c0 .55.45 1 1 1s1-.45 1-1V7zm10 10H7v-1.79c0-.45-.54-.67-.85-.35l-2.79 2.79c-.2.2-.2.51 0 .71l2.79 2.79a.5.5 0 0 0 .85-.36V19h11c.55 0 1-.45 1-1v-4c0-.55-.45-1-1-1s-1 .45-1 1v3zm-4-2.75V9.81c0-.45-.36-.81-.81-.81a.74.74 0 0 0-.36.09l-1.49.74a.61.61 0 0 0-.34.55c0 .34.28.62.62.62h.88v3.25c0 .41.34.75.75.75s.75-.34.75-.75z'],expand_more:[24,'M15.88 9.29 12 13.17 8.12 9.29a.996.996 0 1 0-1.41 1.41l4.59 4.59c.39.39 1.02.39 1.41 0l4.59-4.59a.996.996 0 0 0 0-1.41c-.39-.38-1.03-.39-1.42 0z'],close:[24,'M18.3 5.71a.996.996 0 0 0-1.41 0L12 10.59 7.11 5.7A.996.996 0 1 0 5.7 7.11L10.59 12 5.7 16.89a.996.996 0 1 0 1.41 1.41L12 13.41l4.89 4.89a.996.996 0 1 0 1.41-1.41L13.41 12l4.89-4.89c.38-.38.38-1.02 0-1.4z'],arrow_back:[24,'M19 11H7.83l4.88-4.88c.39-.39.39-1.03 0-1.42a.996.996 0 0 0-1.41 0l-6.59 6.59a.996.996 0 0 0 0 1.41l6.59 6.59a.996.996 0 1 0 1.41-1.41L7.83 13H19c.55 0 1-.45 1-1s-.45-1-1-1z'],music_note:[24,'M12 5v8.55c-.94-.54-2.1-.75-3.33-.32-1.34.48-2.37 1.67-2.61 3.07a4.007 4.007 0 0 0 4.59 4.65c1.96-.31 3.35-2.11 3.35-4.1V7h2c1.1 0 2-.9 2-2s-.9-2-2-2h-2c-1.1 0-2 .9-2 2z'],menu_book:[24,'M17.5 4.5c-1.95 0-4.05.4-5.5 1.5-1.45-1.1-3.55-1.5-5.5-1.5-1.45 0-2.99.22-4.28.79C1.49 5.62 1 6.33 1 7.14v11.28c0 1.3 1.22 2.26 2.48 1.94.98-.25 2.02-.36 3.02-.36 1.56 0 3.22.26 4.56.92.6.3 1.28.3 1.87 0 1.34-.67 3-.92 4.56-.92 1 0 2.04.11 3.02.36 1.26.33 2.48-.63 2.48-1.94V7.14c0-.81-.49-1.52-1.22-1.85-1.28-.57-2.82-.79-4.27-.79zM21 17.23c0 .63-.58 1.09-1.2.98-.75-.14-1.53-.2-2.3-.2-1.7 0-4.15.65-5.5 1.5V8c1.35-.85 3.8-1.5 5.5-1.5.92 0 1.83.09 2.7.28.46.1.8.51.8.98v9.47z M13.98 11.01c-.32 0-.61-.2-.71-.52-.13-.39.09-.82.48-.94 1.54-.5 3.53-.66 5.36-.45.41.05.71.42.66.83-.05.41-.42.71-.83.66-1.62-.19-3.39-.04-4.73.39-.08.01-.16.03-.23.03zm0 2.66c-.32 0-.61-.2-.71-.52-.13-.39.09-.82.48-.94 1.53-.5 3.53-.66 5.36-.45.41.05.71.42.66.83-.05.41-.42.71-.83.66-1.62-.19-3.39-.04-4.73.39a.97.97 0 0 1-.23.03zm0 2.66c-.32 0-.61-.2-.71-.52-.13-.39.09-.82.48-.94 1.53-.5 3.53-.66 5.36-.45.41.05.71.42.66.83-.05.41-.42.7-.83.66-1.62-.19-3.39-.04-4.73.39a.97.97 0 0 1-.23.03z'],download:[960,'M480,611.13Q469.74,611.13 459.91,607.22Q450.09,603.3 442.39,595.61L289.91,443.13Q274.52,427.74 274.74,406.09Q274.96,384.43 289.91,369.04Q305.87,353.08 327.46,352.87Q349.04,352.65 365,368.61L427,430.61L427,193.78Q427,171.7 442.46,156.24Q457.91,140.78 480,140.78Q502.09,140.78 517.54,156.24Q533,171.7 533,193.78L533,430.61L595,368.61Q610.39,352.65 631.98,352.58Q653.57,352.52 669.52,368.48Q685.04,384.43 685.26,405.8Q685.48,427.17 669.52,443.13L517.61,595.61Q509.91,603.3 500.09,607.22Q490.26,611.13 480,611.13ZM246.78,819.22Q202.48,819.22 171.63,788.37Q140.78,757.52 140.78,713.22L140.78,646.22Q140.78,624.13 156.24,608.67Q171.7,593.22 193.78,593.22Q215.87,593.22 231.33,608.67Q246.78,624.13 246.78,646.22L246.78,713.22Q246.78,713.22 246.78,713.22Q246.78,713.22 246.78,713.22L713.22,713.22Q713.22,713.22 713.22,713.22Q713.22,713.22 713.22,713.22L713.22,646.22Q713.22,624.13 728.67,608.67Q744.13,593.22 766.22,593.22Q788.3,593.22 803.76,608.67Q819.22,624.13 819.22,646.22L819.22,713.22Q819.22,757.52 788.37,788.37Q757.52,819.22 713.22,819.22L246.78,819.22Z'],chevron_right:[24,'M9.29 6.71a.996.996 0 0 0 0 1.41L13.17 12l-3.88 3.88a.996.996 0 1 0 1.41 1.41l4.59-4.59a.996.996 0 0 0 0-1.41L10.7 6.7c-.38-.38-1.02-.38-1.41.01z']};
function ic(n){return '<svg viewBox="0 0 '+I[n][0]+' '+I[n][0]+'" aria-hidden="true"><path d="'+I[n][1]+'"/></svg>'}
I.vote=[24,'M19 3H5a2 2 0 0 0-2 2v14a2 2 0 0 0 2 2h14a2 2 0 0 0 2-2V5a2 2 0 0 0-2-2zM10.6 16.2a1 1 0 0 1-1.4 0l-3-3a1 1 0 0 1 1.4-1.4l2.3 2.3 6.5-6.5A1 1 0 0 1 17.8 9z'];
function $(s){return root.querySelector(s)}
function esc(t){return String(t==null?'':t).replace(/[&<>"']/g,function(c){return '&#'+c.charCodeAt(0)+';'})}
/* Titel kommen teils mit HTML-Zeichen wie &#8211; */
var ta=document.createElement('textarea');function txt(t){t=String(t==null?'':t);if(t.indexOf('&')<0)return t;ta.innerHTML=t;return ta.value}
function https(u){u=String(u||'');if(u.charAt(0)==='/')u=location.origin+u;return u.indexOf('https://')===0?u:''}
function get(u){return fetch(u).then(function(r){if(!r.ok)throw new Error(r.status);return r.json()})}
function list(x){return Array.isArray(x)?x:(x?Object.keys(x).map(function(k){return x[k]}):[])}

var main=$('.main'),mini=$('.mini'),full=$('.full'),voteBox=$('.votebox'),voteEl=voteBox.firstElementChild;
var RADIO='OneBerlinRadio';
var L={albums:[],singles:[],books:[],podcasts:[],genres:[],state:'load'},stations=[],slots=[],now=null;
var V={tab:'home',filter:'Alles',album:null,q:''};
/* P: was gerade gespielt wird. mode: '', music, radio, station */
var P={mode:'',queue:[],order:[],at:-1,shuffle:false,repeat:0,station:null,status:'',wait:false};
var audio=new Audio();audio.preload='auto';
var session=0,blobUrl='',fails=0;

/* ---------- Katalog: wie in der App ---------- */
function parse(d){
 var names=d.genres||{},it=d.items||{};
 function track(o){return{id:o.id,title:txt(o.title),artist:txt(o.artist),album:txt(o.album),no:+o.trackno||0,year:o.year||'',cover:https(o.cover),url:https(o.src),genres:list(o.genres).map(function(g){return names[g]||String(g)}).filter(function(g){return g&&isNaN(g)})}}
 var all=list(it.track).map(track).filter(function(t){return t.url}),by={},used={},albums=[];
 all.forEach(function(t){by[t.id]=t});
 list(d.albums).forEach(function(a){var ts=list(a.tracks).map(function(i){return by[i]}).filter(Boolean);if(!ts.length)return;ts.forEach(function(t){used[t.id]=1});
  albums.push({name:txt(a.title),artist:txt(a.artist),year:a.year||'',cover:https(a.cover)||first(ts),tracks:ts,kind:'Album',unit:'Titel',text:txt(a.text)})});
 var groups={},order=[];
 all.forEach(function(t){if(used[t.id]||!t.album)return;if(!groups[t.album]){groups[t.album]=[];order.push(t.album)}groups[t.album].push(t)});
 order.forEach(function(n){var ts=groups[n].slice().sort(function(a,b){return(a.no||999)-(b.no||999)}),c={},best='';
  ts.forEach(function(t){used[t.id]=1;if(t.artist){c[t.artist]=(c[t.artist]||0)+1;if(!best||c[t.artist]>c[best])best=t.artist}});
  albums.push({name:n,artist:best,year:(ts.filter(function(t){return t.year})[0]||{}).year||'',cover:first(ts),tracks:ts,kind:'Album',unit:'Titel',text:''})});
 L.albums=albums;L.singles=all.filter(function(t){return !used[t.id]});
 L.podcasts=list(it.podcast).map(track).filter(function(t){return t.url});
 L.books=list(it.audiobook).map(function(b){return{name:txt(b.title),artist:txt(b.artist),year:b.year||'',cover:https(b.cover),kind:'Hörbuch',unit:'Kapitel',text:txt(b.text),
  tracks:list(b.chapters).map(function(c,i){return{id:'b'+b.id+'-'+i,title:txt(c.title),artist:txt(b.artist),album:txt(b.title),no:i+1,cover:https(b.cover),url:https(c.src),genres:[]}})}})
  .filter(function(b){return b.tracks.length&&b.tracks.every(function(t){return t.url})});
 L.genres=[];all.forEach(function(t){t.genres.forEach(function(g){if(L.genres.indexOf(g)<0)L.genres.push(g)})});
 L.state='ok';
}
function first(ts){for(var i=0;i<ts.length;i++)if(ts[i].cover)return ts[i].cover;return ''}
function tracks(){return L.albums.reduce(function(a,b){return a.concat(b.tracks)},[]).concat(L.singles)}
function load(){
 L.state='load';
 get(C.catalog).then(parse).catch(function(){L.state='err'}).then(draw);
 get(C.api+'stations').then(function(d){stations=list(d).filter(function(s){return https(s.stream)});if(V.tab==='radio')draw()}).catch(function(){});
 get(C.schedule).then(function(d){slots=list(d);if(V.tab==='radio')draw()}).catch(function(){});
 fetchNow().then(sync);
}
function fetchNow(){return get(C.api+'now?t='+Date.now()).then(function(d){d.at=Date.now();now=d;return d}).catch(function(){return null})}

/* ---------- Bausteine ---------- */
var lists=[];
function cover(url,name,icon){return '<span class="cv">'+ic(icon||'music_note')+(url?'<img src="'+esc(url)+'" alt="" loading="lazy" onerror="this.remove()">':'')+'</span>'}
function logo(s){var l=C.logos[s.name];return l?'<span class="lg'+(l[1]?' d':'')+'"><img src="'+esc(C.assets+'sender/'+l[0])+'" alt=""></span>':s.logo?cover(https(s.logo),s.name,'radio'):'<span class="lg">'+esc(s.name)+'</span>'}
function tile(a){lists.push(a);var k=lists.length-1;return '<div class="tile"><button class="go" data-album="'+k+'">'+cover(a.cover,a.name,a.kind==='Hörbuch'?'menu_book':'')+'<b>'+esc(a.name)+'</b><span class="a">'+esc(a.artist)+'</span></button><button class="pl" data-play="'+k+'" aria-label="'+esc(a.name)+' abspielen">'+ic('play_arrow')+'</button></div>'}
function rows(ts,n,num,skip){lists.push(ts);var k=lists.length-1;return '<div class="rows'+(num?' one':'')+'">'+ts.slice(0,n||ts.length).map(function(t,i){var sub=t.artist===skip?'':(t.artist||t.album);
 return '<button class="trk" data-list="'+k+'" data-i="'+i+'" data-id="'+esc(t.id)+'">'+(num?'<span class="no">'+(i+1)+'</span>':cover(t.cover,t.title))+'<span class="tx"><b>'+esc(t.title)+'</b>'+(sub?'<span>'+esc(sub)+'</span>':'')+'</span>'+ic('play_arrow')+'</button>'}).join('')+'</div>'}
var WAVE='<svg class="wave" viewBox="0 0 1200 400" preserveAspectRatio="none" aria-hidden="true"><path d="M0 300C180 190 330 380 560 290S900 90 1200 170V400H0z" fill="#fff" opacity=".07"/><path d="M0 350C240 240 420 400 700 310s330-150 500-120V400H0z" fill="#fff" opacity=".08"/></svg>';
function live(){return '<section class="live">'+WAVE+'<div class="t"><span class="pill">Live</span><h2 class="n">'+RADIO+'</h2><p class="s" data-r="song"></p><button class="btn w" data-do="radio"><span data-r="icon"></span><span data-r="label"></span></button></div><div class="art"><span class="eq" aria-hidden="true">'+[42,74,55,100,66,88,48].map(function(h,i){return '<i style="height:'+h+'%;animation-delay:-'+(i*37%11)/10+'s"></i>'}).join('')+'</span><span data-r="cover"></span></div></section>'}

/* ---------- Seiten ---------- */
function home(){
 var kinds=['Alles','Musik'].concat(L.books.length?['Hörbücher']:[],L.podcasts.length?['Podcasts']:[]);if(kinds.indexOf(V.filter)<0)V.filter='Alles';
 var f=V.filter,all=f==='Alles',h='<div class="chips">'+kinds.map(function(k){return '<button class="chip'+(k===f?' on':'')+'" aria-pressed="'+(k===f)+'" data-filter="'+k+'">'+k+'</button>'}).join('')+'</div>';
 if(all)h+=live();
 if(L.state==='load')h+='<p class="para">Musik wird geladen …</p>';
 if(L.state==='err')h+='<p class="para">Die Musik konnte nicht geladen werden.</p><button class="btn" data-do="reload">Noch einmal versuchen</button>';
 function shelf(t,x){return x.length?'<h2>'+t+'</h2><div class="'+(all?'strip':'grid')+'">'+x.map(tile).join('')+'</div>':''}
 if(all||f==='Musik'){h+=shelf('Alben',L.albums);if(L.singles.length)h+='<h2>Einzelne Titel</h2>'+rows(L.singles,all?5:0)+(all&&L.singles.length>5?'<button class="btn more" data-filter="Musik">Alle '+L.singles.length+' Titel zeigen</button>':'')}
 if(all||f==='Hörbücher')h+=shelf('Hörbücher',L.books);
 if((all||f==='Podcasts')&&L.podcasts.length)h+='<h2>Podcasts</h2>'+rows(L.podcasts);
 if(all)h+='<div class="app">'+WAVE+'<span class="tx"><b>Nimm OneBerlinMusic mit</b><span>In der Android-App kannst du Musik herunterladen, ohne Internet hören und Widgets nutzen.</span></span><a class="btn w" href="'+esc(C.app)+'">Zur App</a></div>';
 return h;
}
function album(a){
 return '<button class="ib bk" data-do="back" aria-label="Zurück">'+ic('arrow_back')+'</button><div class="alb">'+cover(a.cover,a.name,a.kind==='Hörbuch'?'menu_book':'')+'<div class="tx"><h2>'+esc(a.name)+'</h2>'+(a.artist?'<p class="ar">'+esc(a.artist)+'</p>':'')+'<p class="me">'+esc([a.kind,a.year,a.tracks.length+' '+a.unit].filter(Boolean).join(' · '))+'</p><div class="acts"><button class="btn p" data-do="all">Abspielen</button>'+(a.kind!=='Hörbuch'&&a.tracks.length>1?'<button class="btn" data-do="mix">Zufällig</button>':'')+'</div></div></div>'+(a.text?'<p class="para" style="margin-top:18px">'+esc(a.text)+'</p>':'')+'<div style="margin-top:18px">'+rows(a.tracks,0,true,a.artist)+'</div>';
}
function results(){
 var q=V.q.trim().toLowerCase();
 function hit(){for(var i=0;i<arguments.length;i++)if(String(arguments[i]||'').toLowerCase().indexOf(q)>-1)return true;return false}
 if(L.state!=='ok')return '<p class="para">'+(L.state==='err'?'Die Musik konnte nicht geladen werden.':'Musik wird geladen …')+'</p>';
 if(!q)return(L.genres.length>1?'<h2>Genres</h2><div class="gen">'+L.genres.map(function(g){return '<button data-genre="'+esc(g)+'">'+esc(g)+'</button>'}).join('')+'</div>':'')+'<h2>Alle Titel</h2>'+rows(tracks());
 var al=L.albums.concat(L.books).filter(function(a){return hit(a.name,a.artist)}),ts=tracks().concat(L.podcasts).filter(function(t){return hit(t.title,t.artist,t.album,t.genres.join(' '))});
 if(!al.length&&!ts.length)return '<p class="para">Nichts gefunden für „'+esc(V.q.trim())+'“.</p>';
 return(al.length?'<h2>Alben und Hörbücher</h2><div class="strip">'+al.map(tile).join('')+'</div>':'')+(ts.length?'<h2>Titel</h2>'+rows(ts):'');
}
function search(){return '<h2 class="big">Suche</h2><input class="q" type="search" placeholder="Titel, Album oder Künstler" aria-label="Titel, Album oder Künstler" value="'+esc(V.q)+'"><div class="out">'+results()+'</div>'}
function days(d){var n=['Mo','Di','Mi','Do','Fr','Sa','So'];return d.length===7?'täglich':d.slice().sort().map(function(x){return n[x-1]}).join(', ')}
function radio(){
 var h=live(),d=new Date(),day=(d.getDay()+6)%7+1,m=d.getHours()*60+d.getMinutes();
 function min(t){t=String(t).split(':');return +t[0]*60+(+t[1]||0)}
 if(slots.length)h+='<h2>Sendungen auf '+RADIO+'</h2>'+slots.slice().sort(function(a,b){return min(a.start)-min(b.start)}).map(function(s){var on=s.days.indexOf(day)>-1&&m>=min(s.start)&&m<min(s.end);
  return '<div class="slot"><b>'+esc(txt(s.title))+'</b><span'+(on?' class="now"':'')+'>'+esc(days(s.days)+' · '+s.start+' bis '+s.end+' Uhr'+(s.host?' · mit '+txt(s.host):'')+(on?' · läuft gerade':''))+'</span></div>'}).join('');
 if(stations.length)h+='<h2>Weitere Sender aus Berlin</h2><div class="stns">'+stations.map(function(s,i){return '<button class="stn" data-station="'+i+'">'+logo(s)+'<span class="tx"><b>'+esc(s.name)+'</b><span>'+esc(s.desc||'')+'</span></span>'+ic('play_arrow')+'</button>'}).join('')+'</div>';
 return h;
}
function draw(top){root.setAttribute('data-view',V.tab);
 voteBox.appendChild(voteEl);lists=[];
 main.innerHTML=V.album?album(V.album):V.tab==='home'?home():V.tab==='search'?search():V.tab==='radio'?radio():'<h2 class="big">Du bestimmst mit</h2><div class="kbvote"></div>';
 if(V.tab==='vote'&&!V.album)main.querySelector(".kbvote").appendChild(voteEl);
 root.querySelectorAll('[data-tab]').forEach(function(b){var on=b.getAttribute('data-tab')===V.tab;b.classList.toggle('on',on);if(on)b.setAttribute('aria-current','page');else b.removeAttribute('aria-current')});
 if(top===true)window.scrollTo(0,0);
 sync();
}

/* ---------- Anzeige der Wiedergabe ---------- */
function cur(){return P.mode==='music'?P.queue[P.order[P.at]]:null}
function on(){return P.wait||(!audio.paused&&!audio.ended&&P.mode!=='')}
function meta(){return(now&&now.current&&now.current.meta)||{}}
function info(){
 var t=cur(),m=meta();
 if(t)return{title:t.title,sub:t.artist||t.album,cover:t.cover,from:t.album||'Einzelne Titel'};
 if(P.mode==='radio')return{title:txt(m.title)||RADIO,sub:txt(m.artist)||RADIO,cover:https(m.cover)||C.radioLogo,from:RADIO};
 if(P.mode==='station')return{title:P.station.name,sub:P.station.desc||'Live',cover:'',from:'Berliner Radiosender'};
 return{title:'',sub:'',cover:'',from:''};
}
function set(el,html){if(el&&el._h!==html){el._h=html;el.innerHTML=html}}
function text(el,t){if(el&&el.textContent!==t)el.textContent=t}
function pic(i){return P.mode==='station'?logo(P.station):cover(i.cover,i.title,P.mode==='radio'?'radio':'')}
function sync(){
 var t=cur(),i=info(),play=on(),r=P.mode==='radio',m=meta();
 root.classList.toggle('plays',r&&play&&!P.wait);root.querySelectorAll('.live').forEach(function(c){
  text(c.querySelector('[data-r=song]'),r&&play&&P.status?P.status:m.title?txt(m.title)+(m.artist?' · '+txt(m.artist):''):'Musik von OneBerlinRecords');
  set(c.querySelector('[data-r=cover]'),cover(https(m.cover)||C.radioLogo,RADIO,'radio'));
  set(c.querySelector('[data-r=icon]'),ic(r&&play?'pause':'play_arrow'));text(c.querySelector('[data-r=label]'),r&&play?'Pause':'Live hören')});
 root.querySelectorAll('.trk').forEach(function(b){var o=!!t&&b.getAttribute('data-id')===String(t.id);b.classList.toggle('on',o);icon(b,o&&play);if(o)b.setAttribute('aria-current','true');else b.removeAttribute('aria-current')});
 root.querySelectorAll('.stn').forEach(function(b){var s=stations[+b.getAttribute('data-station')],o=P.mode==='station'&&P.station===s;b.classList.toggle('on',o);icon(b,o&&play);text(b.querySelector('.tx span'),o&&P.status?P.status:s.desc||'')});
 root.querySelectorAll('.pl').forEach(function(b){var o=P.mode==='music'&&lists[+b.getAttribute('data-play')].tracks===P.queue;b.classList.toggle('on',o);icon(b,o&&play)});
 mini.hidden=!P.mode;root.classList.toggle('has',!!P.mode);if(!P.mode){if(!full.hidden)hideFull();return}
 set(mini.querySelector('[data-r=pic]'),pic(i));text(mini.querySelector('[data-r=title]'),i.title);text(mini.querySelector('[data-r=sub]'),P.status||i.sub);
 root.querySelectorAll('[data-do=toggle]').forEach(function(b){set(b,ic(play?'pause':'play_arrow'));b.setAttribute('aria-label',play?'Pause':'Weiterspielen')});
 set(full.querySelector('.pic'),pic(i));text(full.querySelector('.bar p'),i.from);text(full.querySelector('h2'),i.title);text(full.querySelector('.ar'),i.sub);text(full.querySelector('.st'),P.status);
 root.querySelectorAll('.mu').forEach(function(e){e.hidden=!t});full.querySelector('.pill').hidden=!!t;
 [mini,full].forEach(function(w){var s=w.querySelector('[data-do=shuffle]'),q=w.querySelector('[data-do=repeat]');
 s.classList.toggle('on',P.shuffle);s.setAttribute('aria-pressed',P.shuffle);q.classList.toggle('on',P.repeat>0);set(q,ic(P.repeat===2?'repeat_one':'repeat'));q.setAttribute('aria-label',['Wiederholen aus','Alle wiederholen','Diesen Titel wiederholen'][P.repeat])});
 var n=r&&now&&(now.next||[]).filter(function(x){return x.meta&&x.meta.title})[0];
 text(full.querySelector('.nx'),n?'Danach: '+[txt(n.meta.title),txt(n.meta.artist)].filter(Boolean).join(', '):'');
 time();
 if('mediaSession' in navigator&&window.MediaMetadata){
  var key=i.title+i.sub+i.cover;if(sync.k!==key){sync.k=key;navigator.mediaSession.metadata=new MediaMetadata({title:i.title,artist:i.sub,album:i.from,artwork:i.cover?[{src:i.cover}]:[]})}
  navigator.mediaSession.playbackState=play?'playing':'paused';
 }
}
function icon(b,p){var s=b.lastElementChild,n=p?'pause':'play_arrow';if(b._i!==n){b._i=n;s.outerHTML=ic(n)}}
function clock(s){s=Math.floor(s||0);return Math.floor(s/60)+':'+('0'+s%60).slice(-2)}
var drag=false;function fill(r){r.style.setProperty('--f',r.value/10+'%')}
function time(){
 var d=audio.duration,ok=P.mode==='music'&&isFinite(d)&&d>0,f=ok?audio.currentTime/d:0;
 mini.querySelector('.ln').style.width=f*100+'%';
 [mini,full].forEach(function(w){if(w.hidden)return;var r=w.querySelector('.sk');if(!drag){r.value=Math.round(f*1000);fill(r);text(w.querySelector('[data-r=pos]'),clock(ok?audio.currentTime:0))}
 r.setAttribute('aria-valuetext',clock(audio.currentTime)+' von '+clock(ok?d:0));text(w.querySelector('[data-r=dur]'),ok?clock(d):'')});
}

/* ---------- Wiedergabe ---------- */
function begin(mode){session++;fails=0;P.mode=mode;P.status='';P.wait=false;P.station=null;if(blobUrl){URL.revokeObjectURL(blobUrl);blobUrl=''}return session}
function start(url){var s=session;audio.src=url;var p=audio.play();if(p)p.catch(function(e){if(s!==session||e.name==='AbortError')return;if(e.name==='NotAllowedError')P.status='Zum Starten auf Abspielen tippen';sync()})}
function shuffled(n,keep){var a=[],i,j,x;for(i=0;i<n;i++)if(i!==keep)a.push(i);for(i=a.length-1;i>0;i--){j=Math.floor(Math.random()*(i+1));x=a[i];a[i]=a[j];a[j]=x}return keep<0?a:[keep].concat(a)}
function playList(ts,i,mix){begin('music');P.queue=ts;P.shuffle=!!mix;P.repeat=0;P.order=mix?shuffled(ts.length,i):ts.map(function(_,k){return k});P.at=mix?0:i;start(cur().url);sync()}
function step(n){
 if(P.mode!=='music')return;
 if(n<0&&audio.currentTime>4){audio.currentTime=0;return}
 var k=P.at+n;if(k<0){audio.currentTime=0;return}
 if(k>=P.order.length){if(P.repeat!==1){if(n>0&&audio.ended)sync();return}k=0}
 P.at=k;P.status='';session++;start(cur().url);sync();
}
function playStation(s){begin('station');P.station=s;P.status='Verbinde …';start(s.stream);sync()}
/* Alle hören dieselbe Stelle. Der Radio-Server liefert Dateien nur von Anfang an, deshalb wird das Stück erst geladen und dann an der Live-Stelle gestartet. */
var SILENT='data:audio/wav;base64,UklGRiQAAABXQVZFZm10IBAAAAABAAEAQB8AAEAfAAABAAgAZGF0YQAAAAA=';
function playRadio(auto){
 var s=begin('radio');P.wait=true;P.status='Verbinde …';
 if(!auto){audio.src=SILENT;var u=audio.play();if(u)u.catch(function(){})} // schaltet die Wiedergabe frei, solange der Fingertipp noch gilt
 sync();
 function again(t,ms){if(s!==session)return;P.status=t;sync();setTimeout(function(){if(s===session)playRadio(true)},ms)}
 fetchNow().then(function(d){
  if(s!==session)return;
  if(!d)return again('Keine Verbindung. Ich versuche es weiter.',5000);
  var c=d.current;if(!c||!https(c.src))return again('Gerade läuft kein Programm.',15000);
  sync();
  return fetch(c.src).then(function(r){if(!r.ok)throw new Error(r.status);return r.blob()}).then(function(b){
   if(s!==session)return;
   blobUrl=URL.createObjectURL(b);
   audio.addEventListener('loadedmetadata',function(){if(s!==session)return;var at=(c.offset||0)+(Date.now()-d.at)/1000;if(isFinite(audio.duration)&&at>=audio.duration-1){again('Verbinde …',1500);return}audio.currentTime=at;P.wait=false},{once:true});
   start(blobUrl);
  });
 }).catch(function(){again('Verbindung unterbrochen. Ich versuche es weiter.',4000)});
}
function stopRadio(){session++;P.wait=false;P.status='';audio.pause();sync()}
function toggle(){
 if(P.mode==='radio'){on()?stopRadio():playRadio();return}
 if(P.mode==='station'){on()?audio.pause():playStation(P.station);return}
 if(P.mode==='music'){if(!audio.paused&&!audio.ended){audio.pause()}else if(audio.error){start(cur().url)}else{var p=audio.play();if(p)p.catch(function(){})}}
}
function stop(){begin('');audio.pause();audio.removeAttribute('src');audio.load();P.queue=[];sync()}
audio.addEventListener('playing',function(){if(P.wait)return;fails=0;P.status='';sync()});
audio.addEventListener('waiting',function(){if(P.mode==='station'){P.status='Verbinde …';sync()}});
audio.addEventListener('pause',function(){if(!P.wait)sync()});audio.addEventListener('play',sync);audio.addEventListener('timeupdate',time);audio.addEventListener('durationchange',time);
audio.addEventListener('ended',function(){
 if(P.wait)return;
 if(P.mode==='radio')playRadio(true);
 else if(P.mode==='music'){if(P.repeat===2){audio.currentTime=0;audio.play()}else step(1)}
});
audio.addEventListener('error',function(){
 if(!audio.getAttribute('src')||P.wait)return;
 if(P.mode==='radio'){var s=session;P.status='Verbindung unterbrochen. Ich versuche es weiter.';sync();setTimeout(function(){if(s===session)playRadio(true)},4000);return}
 P.status=P.mode==='station'?P.station.name+' ist gerade nicht erreichbar.':navigator.onLine===false?'Keine Internetverbindung':'Titel gerade nicht abspielbar';sync();
});
if('mediaSession' in navigator){[['play',function(){if(!on())toggle()}],['pause',function(){if(on())toggle()}],['nexttrack',function(){step(1)}],['previoustrack',function(){step(-1)}]].forEach(function(a){try{navigator.mediaSession.setActionHandler(a[0],a[1])}catch(e){}})}

/* ---------- Bedienung, mit Zurück-Taste des Browsers ---------- */
var lastFocus=null;
function push(k){history.pushState({kb:k},'')}
function showFull(){lastFocus=document.activeElement;full.hidden=false;document.documentElement.style.overflow='hidden';push('full');sync();full.querySelector('[data-do=close]').focus()}
function hideFull(){full.hidden=true;document.documentElement.style.overflow='';if(lastFocus&&lastFocus.focus)lastFocus.focus({preventScroll:true})}
/* Als Erster zugreifen: Der WordPress-Router lädt sonst bei „Zurück“ die ganze Seite neu und die Musik bricht ab. */
window.addEventListener('popstate',function(e){
 var ours=!full.hidden||V.album||(history.state&&history.state.kb);if(!ours)return;
 e.stopImmediatePropagation();
 if(!full.hidden)hideFull();else if(V.album){V.album=null;draw(true)}
},true);
function closeFull(){if(history.state&&history.state.kb==='full')history.back();else hideFull()}
root.addEventListener('click',function(e){
 var b=e.target.closest('button');if(!b||!root.contains(b))return;var d=b.dataset;
 if(d.tab){V.tab=d.tab;V.album=null;draw(true);if(d.tab==='search')main.querySelector('.q').focus({preventScroll:true});return}
 if(d.play){var a=lists[+d.play];if(P.queue===a.tracks&&P.mode==='music')toggle();else playList(a.tracks,0);return}
 if(d.filter){V.filter=d.filter;draw();return}
 if(d.genre){V.q=d.genre;draw();return}
 if(d.album){V.album=lists[+d.album];push('album');draw(true);return}
 if(d.list){var ts=lists[+d.list],t=ts[+d.i],c=cur();if(c&&c.id===t.id)toggle();else playList(ts,+d.i);return}
 if(d.station){var s=stations[+d.station];if(P.mode==='station'&&P.station===s)toggle();else playStation(s);return}
 switch(d['do']){
  case 'radio':P.mode==='radio'?toggle():playRadio();break;
  case 'reload':load();draw();break;
  case 'back':if(history.state&&history.state.kb==='album')history.back();else{V.album=null;draw(true)}break;
  case 'all':playList(V.album.tracks,0);break;
  case 'mix':playList(V.album.tracks,Math.floor(Math.random()*V.album.tracks.length),true);break;
  case 'toggle':toggle();break;case 'next':step(1);break;case 'prev':step(-1);break;case 'stop':stop();break;
  case 'open':showFull();break;case 'close':closeFull();break;
  case 'shuffle':var k=P.order[P.at];P.shuffle=!P.shuffle;P.order=P.shuffle?shuffled(P.queue.length,k):P.queue.map(function(_,n){return n});P.at=P.shuffle?0:k;sync();break;
  case 'repeat':P.repeat=(P.repeat+1)%3;sync();break;
 }
});
root.addEventListener('input',function(e){
 if(e.target.classList.contains('q')){V.q=e.target.value;lists=[];main.querySelector('.out').innerHTML=results();sync()}
 if(e.target.classList.contains('sk')&&isFinite(audio.duration)){drag=true;fill(e.target);text(e.target.parentNode.querySelector('[data-r=pos]'),clock(audio.duration*e.target.value/1000))}
});
root.addEventListener('change',function(e){if(e.target.classList.contains('sk')){if(isFinite(audio.duration))audio.currentTime=audio.duration*e.target.value/1000;drag=false}});
document.addEventListener('keydown',function(e){
 if(full.hidden)return;
 if(e.key==='Escape')closeFull();
 if(e.key==='Tab'){var f=[].filter.call(full.querySelectorAll('button,input'),function(x){return x.offsetParent!==null}),a=f[0],z=f[f.length-1];if(e.shiftKey&&document.activeElement===a){e.preventDefault();z.focus()}else if(!e.shiftKey&&document.activeElement===z){e.preventDefault();a.focus()}}
});
/* Titel auf der Radio-Karte aktuell halten, auch wenn man gerade nicht hört */
setInterval(function(){if(document.hidden||P.wait)return;var c=now&&now.current;if(!c||c.offset+(Date.now()-now.at)/1000>c.duration+3){if(P.mode==='radio'&&on())return;fetchNow().then(sync)}},20000);
draw();load();
})();

// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONObject

/**
 * The phone's page for organising the channel list, in the same look as [PhonePage]: reorder by dragging, select
 * ranges, switch channels off and on, put them in the viewer's own groups and mark favourites. It reads
 * GET /organise/data and sends everything back at once with POST /organise/save. It also keeps all of it as a file on
 * the phone and puts such a file back ([Backup]: GET /mytv-live.json, POST /organise/restore). One file, nothing loaded from
 * elsewhere (only the channel logos come from the provider). [t] holds the app's texts in the app's language (keys
 * as in tools/strings.py); in HTML they are escaped, in the script they are JSON strings.
 *
 * The list is drawn windowed (fixed row height, only the rows on screen exist), so 30,000 channels stay smooth.
 */
object OrganisePage {
    /** The texts the page needs (string resource names). */
    val KEYS = listOf(
        "app_name", "phone_code", "phone_wrong_code", "phone_locked", "phone_offline", "retry", "cancel", "loading_title",
        "countries_all", "countries_channels", "group_favourites", "favourite_add", "favourite_remove",
        "orgp_title", "orgp_intro", "orgp_hint", "orgp_search", "orgp_view", "orgp_off_view", "orgp_own_groups",
        "orgp_provider_groups", "orgp_range", "orgp_range_start", "orgp_range_end", "orgp_select_all", "orgp_clear",
        "orgp_selected", "orgp_move_top", "orgp_move_to", "orgp_position", "orgp_move", "orgp_switch_off", "orgp_switch_on",
        "orgp_to_group", "orgp_choose_group", "orgp_new_group", "orgp_add", "orgp_added", "orgp_remove_group", "orgp_rename",
        "orgp_delete", "orgp_deleted", "orgp_group_name", "orgp_done", "orgp_undo", "orgp_save", "orgp_saving", "orgp_saved",
        "orgp_unsaved", "orgp_empty", "orgp_off_tag", "orgp_drag_off",
        "orgp_keep", "orgp_keep_text", "orgp_keep_save", "orgp_keep_restore", "orgp_keep_first", "orgp_keep_saved", "orgp_keep_file",
        "orgp_keep_counts", "orgp_keep_replace", "orgp_keep_go", "orgp_keep_busy", "orgp_keep_done", "orgp_keep_bad",
    )

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun html(t: Map<String, String>, lang: String): String {
        fun h(k: String) = esc(t[k].orEmpty())
        val texts = JSONObject(t as Map<*, *>).toString().replace("<", "\\u003c")
        return """<!doctype html><html lang="${esc(lang)}"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="theme-color" content="#0e1014">
<meta name="referrer" content="no-referrer"><title>${h("orgp_title")} · ${h("app_name")}</title><style>
:root{color-scheme:dark;--bg:#0e1014;--card:rgba(255,255,255,.07);--line:rgba(255,255,255,.14);--dim:rgba(255,255,255,.74);
--faint:rgba(255,255,255,.52);--ink:#14171b;--red:#ff453a;--green:#30d158;--amber:#ffd58a;--bar:#1f2227}
*{box-sizing:border-box}
html{-webkit-text-size-adjust:100%}
body{margin:0;min-height:100vh;background:var(--bg);color:#fff;font:16px/1.45 Roboto,system-ui,-apple-system,"Segoe UI",sans-serif;
display:flex;justify-content:center;padding:max(22px,env(safe-area-inset-top)) max(14px,env(safe-area-inset-right)) 0 max(14px,env(safe-area-inset-left))}
main{width:100%;min-width:0;max-width:560px;padding-bottom:40px;overflow-x:clip}
button,input,select{font:inherit;color:inherit}
button{cursor:pointer;-webkit-tap-highlight-color:transparent}
.brand{display:flex;align-items:center;gap:8px;font-weight:700;font-size:15px;color:var(--dim);margin:4px 4px 18px}
.brand i{width:9px;height:9px;border-radius:50%;background:var(--red)}
h1{font-size:28px;line-height:1.15;margin:0 4px 8px;font-weight:700;letter-spacing:-.01em}
.intro{margin:0 4px 16px;color:var(--dim)}
.hint{margin:0 4px 4px;color:var(--faint);font-size:14px}
.card{background:var(--card);border:1px solid var(--line);border-radius:22px;padding:18px;margin-bottom:14px}
label{display:block;font-size:12px;font-weight:600;letter-spacing:.1em;text-transform:uppercase;color:var(--faint);margin:0 2px 7px}
input,select{width:100%;font-size:16px;font-weight:500;background:rgba(0,0,0,.32);border:1px solid rgba(255,255,255,.18);border-radius:14px;
padding:11px 13px;outline:0;-webkit-appearance:none;appearance:none}
input:focus,select:focus{border-color:#fff}
input::placeholder{color:rgba(255,255,255,.34)}
#code{font-size:26px;font-weight:600;letter-spacing:.45em;text-align:center;padding:13px 14px 13px calc(14px + .45em)}
.err{color:var(--amber);font-weight:600;margin:14px 2px 0}
.t{font-size:18px;font-weight:700;margin:0;display:flex;align-items:center;gap:10px}
.spin{flex:none;width:18px;height:18px;border-radius:50%;border:2.5px solid rgba(255,255,255,.25);border-top-color:#fff;animation:s 1s linear infinite}
@keyframes s{to{transform:rotate(360deg)}}
#tools{position:sticky;top:0;z-index:5;background:var(--bg);padding:10px 0 8px}
.tr{display:flex;gap:8px}
.tr input{flex:11 1 0;min-width:0}
.sw{flex:9 1 0;min-width:0;position:relative}
.sw::after{content:'▾';position:absolute;right:12px;top:50%;transform:translateY(-50%);pointer-events:none;color:var(--dim)}
select{min-width:0;max-width:100%;padding-right:30px;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
select option,select optgroup{background:var(--bar);color:#fff}
.tr2{display:flex;flex-wrap:wrap;align-items:center;gap:8px;margin-top:8px}
#count{flex:1 1 auto;min-width:0;font-size:12px;font-weight:600;letter-spacing:.1em;text-transform:uppercase;color:var(--faint);padding-left:4px}
.mini{max-width:100%;border:1px solid var(--line);background:var(--card);border-radius:999px;padding:7px 13px;font-size:14px;font-weight:600;
white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.mini[aria-pressed=true]{background:#fff;color:var(--ink);border-color:#fff}
.note{margin:6px 4px 0;font-size:14px;color:var(--dim)}
#rhint{color:var(--amber);font-weight:600}
.gt{display:flex;flex-wrap:wrap;gap:8px;margin:2px 0 6px}
.inl{display:flex;gap:8px;width:100%;margin-top:8px}
.inl input{flex:1;min-width:0}
.pri{flex:none;border:0;border-radius:14px;background:#fff;color:var(--ink);font-weight:700;padding:0 16px}
.sec{flex:none;border:0;border-radius:14px;background:rgba(255,255,255,.13);font-weight:600;padding:12px 14px}
.sec:disabled,.pri:disabled{opacity:.4;cursor:default}
.lc{background:var(--card);border:1px solid var(--line);border-radius:22px;overflow:hidden;margin-top:8px}
#list{position:relative}
.row{position:absolute;left:0;right:0;top:0;height:64px;display:flex;align-items:center;gap:10px;padding:0 14px 0 0;
border-bottom:1px solid rgba(255,255,255,.07);user-select:none;-webkit-user-select:none;-webkit-touch-callout:none;cursor:pointer;
-webkit-tap-highlight-color:transparent;transition:background-color .12s}
.row.sel{background:rgba(255,255,255,.13)}
.row:focus-visible{outline:2px solid #fff;outline-offset:-2px}
.h{flex:none;width:42px;align-self:stretch;display:flex;align-items:center;justify-content:center;font-size:22px;color:var(--faint);
touch-action:none;cursor:grab}
.nodrag .h{visibility:hidden;width:4px}
.ck{flex:none;width:22px;height:22px;border-radius:50%;border:2px solid rgba(255,255,255,.4);display:flex;align-items:center;
justify-content:center;font-size:14px;font-weight:800}
.sel .ck{background:#fff;border-color:#fff;color:var(--ink)}
.sel .ck::after{content:'✓'}
.n{flex:none;min-width:34px;text-align:right;font-size:14px;font-weight:600;color:var(--dim);font-variant-numeric:tabular-nums}
.lg{flex:none;width:44px;height:30px;display:flex;align-items:center;justify-content:center}
.lg img{max-width:100%;max-height:100%;object-fit:contain}
.tx{flex:1;min-width:0}
.tx b{display:block;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.tx small{display:block;font-size:12px;color:var(--faint);white-space:nowrap;overflow:hidden;text-overflow:ellipsis;margin-top:1px}
.tx small span{margin-right:6px}
.star{color:var(--amber)}
.own{border:1px solid var(--line);border-radius:999px;padding:0 7px;color:#fff}
.offt{color:var(--amber);font-weight:600}
.off .tx,.off .lg,.off .n{opacity:.45}
.dragging{opacity:.3}
#mark{position:absolute;left:10px;right:10px;top:0;height:4px;margin-top:-2px;border-radius:2px;background:#fff;z-index:2;pointer-events:none}
#empty{padding:22px;text-align:center;margin:0}
#ghost{position:fixed;top:0;left:0;z-index:30;height:52px;line-height:50px;padding:0 18px;border:1px solid #fff;border-radius:16px;
background:#2a2e35;font-weight:700;white-space:nowrap;overflow:hidden;text-overflow:ellipsis;pointer-events:none;box-shadow:0 12px 32px rgba(0,0,0,.55)}
#bar{position:fixed;left:0;right:0;bottom:0;z-index:10;display:flex;justify-content:center;
padding:0 max(10px,env(safe-area-inset-right)) max(10px,env(safe-area-inset-bottom)) max(10px,env(safe-area-inset-left))}
#bar .in{width:100%;max-width:560px;background:var(--bar);border:1px solid var(--line);border-radius:22px;padding:12px;box-shadow:0 -6px 28px rgba(0,0,0,.5)}
.selrow{display:flex;align-items:center;justify-content:space-between;gap:10px;margin:0 4px 10px}
.link{border:0;background:none;color:var(--dim);font-weight:600;padding:4px 2px;text-decoration:underline}
.acts{display:flex;flex-wrap:wrap;gap:8px;margin:0 0 10px}
.acts button,.chipb{flex:none;max-width:100%;border:1px solid var(--line);background:rgba(255,255,255,.1);border-radius:999px;padding:8px 13px;
font-size:14px;font-weight:600;white-space:nowrap;overflow:hidden;text-overflow:ellipsis}
.panel{border-top:1px solid var(--line);padding-top:10px;margin-bottom:10px}
#glist{display:flex;flex-wrap:wrap;gap:8px}
#keep{padding:0;overflow:hidden}
#keep summary{padding:14px 18px;font-weight:600;cursor:pointer;list-style:none;display:flex;justify-content:space-between;gap:10px}
#keep summary::-webkit-details-marker{display:none}
#keep summary::after{content:'▾';color:var(--dim)}
#keep[open] summary::after{content:'▴'}
#keep .kb{padding:0 18px 18px}
#keep p{margin:0 0 12px;font-size:14px;color:var(--dim)}
#keep .kr{display:flex;flex-wrap:wrap;gap:8px}
#keep .kr button{flex:1 1 auto;padding:12px 14px}
#keep .km{margin:12px 0 0;font-weight:600}.km.ok{color:var(--green)!important}.km.bad{color:var(--amber)!important}
#kask{border-top:1px solid var(--line);margin-top:14px;padding-top:14px}
#kask b{display:block;margin-bottom:4px}
.msg{margin:0 4px 10px;font-size:14px;color:var(--dim)}
.msg.ok{color:var(--green);font-weight:600}.msg.bad{color:var(--amber);font-weight:600}
.saverow{display:flex;gap:8px}
.send{flex:1;font-size:18px;font-weight:700;padding:15px;border:0;border-radius:18px;background:#fff;color:var(--ink)}
.send:active{transform:scale(.985)}.send:disabled{opacity:.45;transform:none;cursor:default}
@media (prefers-reduced-motion:reduce){.spin{animation:none}.row{transition:none}.send:active{transform:none}}
[hidden]{display:none!important}
</style></head><body><main>
<div class="brand"><i></i>${h("app_name")}</div>
<h1>${h("orgp_title")}</h1>
<p class="intro">${h("orgp_intro")}</p>
<div class="card" id="codecard" hidden><label for="code">${h("phone_code")}</label>
<input id="code" inputmode="numeric" pattern="[0-9]*" maxlength="4" autocomplete="off"><p class="err" id="codeerr" hidden></p></div>
<div class="card" id="loadcard" hidden><p class="t"><span class="spin"></span>${h("loading_title")}</p></div>
<div class="card" id="failcard" hidden><p class="err" style="margin:0 2px 14px">${h("phone_offline")}</p>
<button type="button" class="sec" id="again">${h("retry")}</button></div>
<div id="app" hidden>
<details class="card" id="keep"><summary>${h("orgp_keep")}</summary><div class="kb"><p>${h("orgp_keep_text")}</p>
<div class="kr"><button type="button" class="sec" id="ksave">${h("orgp_keep_save")}</button>
<button type="button" class="sec" id="kopen">${h("orgp_keep_restore")}</button></div>
<input type="file" id="kfile" accept=".json,application/json" hidden>
<div id="kask" hidden><b id="kwhen"></b><p id="kcount"></p><p>${h("orgp_keep_replace")}</p>
<div class="kr"><button type="button" class="sec" id="kno">${h("cancel")}</button>
<button type="button" class="pri" id="kgo">${h("orgp_keep_go")}</button></div></div>
<p class="km" id="kmsg" role="status" hidden></p></div></details>
<p class="hint">${h("orgp_hint")}</p>
<div id="tools">
<div class="tr"><input id="q" type="search" placeholder="${h("orgp_search")}" aria-label="${h("orgp_search")}" autocomplete="off" spellcheck="false">
<div class="sw"><select id="view" aria-label="${h("orgp_view")}"></select></div></div>
<div class="tr2"><span id="count"></span><button type="button" class="mini" id="range" aria-pressed="false">${h("orgp_range")}</button>
<button type="button" class="mini" id="selall">${h("orgp_select_all")}</button></div>
<p class="note" id="rhint" hidden></p>
</div>
<div class="gt" id="gtools" hidden><button type="button" class="mini" id="ren">${h("orgp_rename")}</button>
<button type="button" class="mini" id="del">${h("orgp_delete")}</button>
<div class="inl" id="renbox" hidden><input id="rname" aria-label="${h("orgp_group_name")}" autocomplete="off">
<button type="button" class="pri" id="rgo">${h("orgp_done")}</button><button type="button" class="sec" id="rcx">${h("cancel")}</button></div></div>
<p class="note" id="draghint" hidden>${h("orgp_drag_off")}</p>
<div class="lc"><div id="list" role="listbox" aria-multiselectable="true" aria-label="${h("orgp_title")}"><div id="mark" aria-hidden="true" hidden></div></div>
<p class="note" id="empty" hidden>${h("orgp_empty")}</p></div>
</div>
</main>
<div id="ghost" aria-hidden="true" hidden></div>
<div id="bar" hidden><div class="in">
<div id="selbox" hidden><div class="selrow"><b id="selcount"></b><button type="button" class="link" id="clear">${h("orgp_clear")}</button></div>
<div class="acts" id="acts"><button type="button" data-a="top">${h("orgp_move_top")}</button><button type="button" data-a="pos">${h("orgp_move_to")}</button>
<button type="button" data-a="off" id="aoff"></button><button type="button" data-a="fav" id="afav"></button>
<button type="button" data-a="grp">${h("orgp_to_group")}</button><button type="button" data-a="ungrp" id="aungrp">${h("orgp_remove_group")}</button></div>
<div class="panel" id="pmove" hidden><label for="pos">${h("orgp_position")}</label><div class="inl">
<input id="pos" type="number" inputmode="numeric" min="1" autocomplete="off">
<button type="button" class="pri" id="posgo">${h("orgp_move")}</button><button type="button" class="sec" id="poscx">${h("cancel")}</button></div></div>
<div class="panel" id="pgroup" hidden><label for="gname">${h("orgp_choose_group")}</label><div id="glist"></div><div class="inl">
<input id="gname" placeholder="${h("orgp_new_group")}" autocomplete="off">
<button type="button" class="pri" id="ggo">${h("orgp_add")}</button><button type="button" class="sec" id="gcx">${h("cancel")}</button></div></div>
</div>
<p class="msg" id="msg" hidden></p>
<div class="saverow"><button type="button" class="sec" id="undo" disabled>${h("orgp_undo")}</button>
<button type="button" class="send" id="save" disabled>${h("orgp_save")}</button></div>
</div></div>
<script>
var T=$texts,E=function(i){return document.getElementById(i)},LANG=document.documentElement.lang,RH=64;
var pin=new URLSearchParams(location.search).get('pin')||'',order=[],byId=new Map(),own=[],fav=[],favSet=new Set(),memb=new Map(),provs=[];
var sel=new Set(),view='all',query='',rows=[],rowIdx=new Map(),pool=new Map(),base='',isDirty=false,hist=[],anchor=null,rangeMode=false;
var drag=null,lp=null,saving=false,msgTimer=0,raf=0,qt=0;
// Views: 'all', 'fav', 'off', 'u<i>' (own group i), 'p<i>' (provider group i).
function F(s){var a=arguments;return String(s||'').replace(/%(\d)\x24s/g,function(m,k){return a[+k]==null?'':String(a[+k])})}
function N(n){try{return n.toLocaleString(LANG)}catch(e){return String(n)}}
function esc(s){return String(s).replace(/&/g,'&amp;').replace(/</g,'&lt;').replace(/>/g,'&gt;').replace(/"/g,'&quot;')}
function fold(s){return String(s).toLowerCase().normalize('NFD').replace(/[\u0300-\u036f]/g,'')}
function isOff(id){return byId.get(id).off}
function code(){return /^\d{4}$/.test(pin)?pin:E('code').value.trim()}
function sig(){return JSON.stringify([order,order.filter(isOff),own,fav])}
function ownView(){return view[0]=='u'?own[+view.slice(1)]:null}
function show(s){E('loadcard').hidden=s!='loading';E('failcard').hidden=s!='failed';E('app').hidden=s!='app';E('bar').hidden=s!='app';if(s=='app')pad()}

// ---- loading and saving ----
async function load(silent){if(!silent)show('loading');
 var r=await fetch('/organise/data?pin='+encodeURIComponent(code()),{cache:'no-store'}).catch(function(){return null});
 if(r&&r.status==403){await denied(r);return}
 var d=r&&r.ok?await r.json().catch(function(){return null}):null;
 if(!d||!Array.isArray(d.channels)){if(!silent)show('failed');return}
 if(silent&&isDirty)return;
 E('codecard').hidden=true;init(d);show('app');render()}
async function denied(r){var j=await r.json().catch(function(){return{}}),c=E('code'),e=E('codeerr');pin='';c.value='';c.disabled=!!j.locked;
 E('codecard').hidden=false;e.textContent=j.locked?T.phone_locked:T.phone_wrong_code;e.hidden=false;if(E('app').hidden)show('');
 E('codecard').scrollIntoView({block:'center'});if(!j.locked)c.focus()}
async function save(){if(saving||!isDirty)return;saving=true;E('save').textContent=T.orgp_saving;bar();
 var s=sig(),body=JSON.stringify({order:order,off:order.filter(isOff),own:own,favourites:fav});
 var r=await fetch('/organise/save?pin='+encodeURIComponent(code()),{method:'POST',headers:{'Content-Type':'application/json'},body:body})
  .catch(function(){return null});
 saving=false;E('save').textContent=T.orgp_save;
 if(r&&r.status==403){await denied(r);bar();return}
 if(!r||!r.ok){say(T.phone_offline,'bad');return}
 E('codecard').hidden=true;base=s;isDirty=sig()!==base;say('✓ '+T.orgp_saved,'ok');if(!isDirty)load(true)}
function init(d){var vk=view[0],vn=vk=='u'?(own[+view.slice(1)]||{}).name:vk=='p'?(provs[+view.slice(1)]||{}).name:null,gi=new Map();
 byId=new Map();order=[];provs=[];
 d.channels.forEach(function(c){var id=c&&c.id!=null?String(c.id):'';if(!id||byId.has(id))return;
  var o={id:id,name:String(c.name||id),logo:c.logo?String(c.logo):'',groups:Array.isArray(c.groups)?c.groups.map(String):[],off:!!c.off,num:0};
  o.key=fold(o.name);byId.set(id,o);order.push(id);
  o.groups.forEach(function(g){if(!gi.has(g)){gi.set(g,provs.length);provs.push({name:g,n:0})}provs[gi.get(g)].n++})});
 function ids(a){return Array.from(new Set((Array.isArray(a)?a:[]).map(String).filter(function(id){return byId.has(id)})))}
 own=(Array.isArray(d.own)?d.own:[]).filter(function(g){return g&&String(g.name||'').trim()})
  .map(function(g){return{name:String(g.name).trim(),ids:ids(g.ids)}});
 fav=ids(d.favourites);sel=new Set(Array.from(sel).filter(function(id){return byId.has(id)}));hist=[];base=sig();
 if(vk=='u'||vk=='p'){var ix=(vk=='u'?own:provs).findIndex(function(g){return g.name==vn});view=ix<0?'all':vk+ix}
 changed()}

// ---- state changes ----
function changed(){var k=0;order.forEach(function(id){var c=byId.get(id);c.num=c.off?0:++k});
 favSet=new Set(fav);memb=new Map();
 own.forEach(function(g){g.ids.forEach(function(id){var m=memb.get(id);if(m)m.push(g.name);else memb.set(id,[g.name])})});
 isDirty=sig()!==base;fillViews();build();bar()}
function keep(){hist.push({order:order.slice(),off:order.filter(isOff),own:own.map(function(g){return{name:g.name,ids:g.ids.slice()}}),
 fav:fav.slice(),view:view});if(hist.length>40)hist.shift()}
function undo(){var s=hist.pop();if(!s)return;order=s.order;var o=new Set(s.off);order.forEach(function(id){byId.get(id).off=o.has(id)});
 own=s.own;fav=s.fav;view=s.view;closePanels();changed()}
function curList(){var g=ownView();return g?g.ids:order}
function same(a,b){return a.length==b.length&&a.every(function(x,i){return x==b[i]})}
function setList(nl){if(same(nl,curList()))return false;keep();var g=ownView();if(g)g.ids=nl;else order=nl;changed();return true}
// Moves the ids of [moving] that are in [list] as one block in front of [before] (null: to the end).
function moveIds(list,moving,before){var m=[],r=[];list.forEach(function(id){(moving.has(id)?m:r).push(id)});
 var k=before==null?r.length:r.indexOf(before);if(k<0)k=r.length;return r.slice(0,k).concat(m,r.slice(k))}
// In an own group: position in that group. Otherwise: the channel number the first moved channel gets.
function moveTo(pos){var L=curList(),r=L.filter(function(id){return !sel.has(id)}),k=-1;
 if(ownView())k=Math.min(r.length,Math.max(0,pos-1));
 else if(pos<=1)k=0;
 else{var n=0,last=0;for(var j=0;j<r.length&&k<0;j++)if(!byId.get(r[j]).off){n++;if(n==pos)k=j;last=j+1}if(k<0)k=last}
 setList(r.slice(0,k).concat(L.filter(function(id){return sel.has(id)}),r.slice(k)))}
function setOff(v){var hit=[];sel.forEach(function(id){if(byId.get(id).off!=v)hit.push(id)});if(!hit.length)return;keep();
 hit.forEach(function(id){byId.get(id).off=v});changed()}
function setFav(v){keep();var n=fav.length;
 if(v)order.forEach(function(id){if(sel.has(id)&&!favSet.has(id))fav.push(id)});else fav=fav.filter(function(id){return !sel.has(id)});
 if(fav.length==n)hist.pop();else changed()}
function toGroup(name){name=String(name||'').trim();if(!name){E('gname').focus();return}keep();
 var g=own.find(function(x){return x.name.toLowerCase()==name.toLowerCase()}),made=!g,s,n=0;
 if(made){g={name:name,ids:[]};own.push(g)}s=new Set(g.ids);
 order.forEach(function(id){if(sel.has(id)&&!s.has(id)){g.ids.push(id);n++}});
 closePanels();if(!made&&!n)hist.pop();else changed();say(F(T.orgp_added,g.name),'ok')}
function unGroup(){var g=ownView();if(!g)return;var nl=g.ids.filter(function(id){return !sel.has(id)});if(nl.length==g.ids.length)return;
 keep();g.ids=nl;changed()}

// ---- list ----
function fillViews(){var h=[],off=0;function o(v,l){h.push('<option value="'+v+'">'+esc(l)+'</option>')}
 order.forEach(function(id){if(isOff(id))off++});
 o('all',T.countries_all);o('fav',T.group_favourites+' ('+N(fav.length)+')');o('off',T.orgp_off_view+' ('+N(off)+')');
 if(own.length){h.push('<optgroup label="'+esc(T.orgp_own_groups)+'">');own.forEach(function(g,i){o('u'+i,g.name+' ('+N(g.ids.length)+')')});
  h.push('</optgroup>')}
 if(provs.length){h.push('<optgroup label="'+esc(T.orgp_provider_groups)+'">');provs.forEach(function(g,i){o('p'+i,g.name+' ('+N(g.n)+')')});
  h.push('</optgroup>')}
 var s=E('view');s.innerHTML=h.join('');s.value=view;if(s.value!=view){view='all';s.value='all'}
 E('gtools').hidden=view[0]!='u';if(view[0]!='u')E('renbox').hidden=true}
function viewRows(){var v=view,g,r;
 r=(v=='fav'?fav:v[0]=='u'?(own[+v.slice(1)]||{ids:[]}).ids:order).map(function(id){return byId.get(id)});
 if(v=='off')r=r.filter(function(c){return c.off});
 else if(v[0]=='p'){g=(provs[+v.slice(1)]||{}).name;r=r.filter(function(c){return c.groups.indexOf(g)>=0})}
 if(query)r=r.filter(function(c){return c.key.indexOf(query)>=0});
 return r}
function canDrag(){return !query&&(view=='all'||view[0]=='u')}
function build(){rows=viewRows();rowIdx=new Map();rows.forEach(function(c,i){rowIdx.set(c.id,i)});
 var L=E('list');L.style.height=rows.length*RH+'px';L.classList.toggle('nodrag',!canDrag());
 E('empty').hidden=rows.length>0;E('draghint').hidden=canDrag()||!rows.length;E('count').textContent=F(T.countries_channels,N(rows.length));
 pool.forEach(function(el){el.remove()});pool.clear();render()}
// Only the rows on screen (plus a margin) exist; scrolling adds and drops them.
function render(){var L=E('list'),top=L.getBoundingClientRect().top,a=Math.max(0,Math.floor(-top/RH)-8),
 b=Math.min(rows.length,Math.ceil((window.innerHeight-top)/RH)+8);
 pool.forEach(function(el,i){if((i<a||i>=b)&&!(drag&&drag.i==i)){el.remove();pool.delete(i)}});
 for(var i=a;i<b;i++)if(!pool.has(i)){var el=row(rows[i],i);pool.set(i,el);L.appendChild(el)}}
function schedule(){if(!raf)raf=requestAnimationFrame(function(){raf=0;render()})}
function chip(m,t,c){var e=document.createElement('span');e.className=c;e.textContent=t;m.appendChild(e)}
function row(c,i){var r=document.createElement('div'),on=sel.has(c.id);r.className='row'+(on?' sel':'')+(c.off?' off':'');
 r.style.transform='translateY('+i*RH+'px)';r.dataset.i=i;r.setAttribute('role','option');r.setAttribute('aria-selected',on);r.tabIndex=0;
 r.innerHTML='<span class="h" aria-hidden="true">≡</span><span class="ck" aria-hidden="true"></span><span class="n"></span>'+
  '<span class="lg"></span><span class="tx"><b></b><small></small></span>';
 var s=r.children,m=s[4].lastChild;s[2].textContent=c.off?'–':c.num;s[4].firstChild.textContent=c.name;
 if(c.logo){var im=document.createElement('img');im.loading='lazy';im.decoding='async';im.alt='';im.referrerPolicy='no-referrer';
  im.onerror=function(){this.remove()};im.src=c.logo;s[3].appendChild(im)}
 if(favSet.has(c.id))chip(m,'★','star');if(c.off)chip(m,T.orgp_off_tag,'offt');
 (memb.get(c.id)||[]).forEach(function(g){chip(m,g,'own')});if(c.groups.length)chip(m,c.groups.join(' · '),'pg');
 return r}
function paint(){pool.forEach(function(el,i){var on=sel.has(rows[i].id);el.classList.toggle('sel',on);el.setAttribute('aria-selected',on)});bar()}

// ---- selecting ----
function tap(i,range){var c=rows[i];if(!c)return;
 if(range&&anchor!=null&&rowIdx.has(anchor)&&sel.has(anchor)){var a=rowIdx.get(anchor),lo=Math.min(a,i),hi=Math.max(a,i);
  for(var k=lo;k<=hi;k++)sel.add(rows[k].id);anchor=c.id;setRange(false)}
 else{if(range||!sel.has(c.id))sel.add(c.id);else sel.delete(c.id);anchor=c.id;if(rangeMode)setRange(true)}
 paint()}
function setRange(v){rangeMode=v;E('range').setAttribute('aria-pressed',v);var h=E('rhint');h.hidden=!v;
 h.textContent=anchor!=null&&rowIdx.has(anchor)&&sel.has(anchor)?T.orgp_range_end:T.orgp_range_start}
function focusRow(i){if(i<0||i>=rows.length)return;var y=E('list').getBoundingClientRect().top+i*RH,tb=E('tools').offsetHeight;
 if(y<tb+8||y+RH>window.innerHeight-E('bar').offsetHeight-8)window.scrollBy(0,y-window.innerHeight/2);render();
 var el=pool.get(i);if(el)el.focus({preventScroll:true})}
var L=E('list');
L.addEventListener('click',function(e){var r=e.target.closest('.row');if(!r||e.target.closest('.h'))return;
 if(lp&&lp.fired){lp=null;return}tap(+r.dataset.i,rangeMode||e.shiftKey)});
L.addEventListener('keydown',function(e){var r=e.target.closest('.row');if(!r)return;var i=+r.dataset.i;
 if(e.key==' '||e.key=='Enter'){e.preventDefault();tap(i,rangeMode||e.shiftKey)}
 else if(e.key=='ArrowDown'||e.key=='ArrowUp'){e.preventDefault();focusRow(i+(e.key=='ArrowDown'?1:-1))}});
L.addEventListener('contextmenu',function(e){if(e.target.closest('.row'))e.preventDefault()});
L.addEventListener('pointerdown',function(e){var r=e.target.closest('.row');if(!r||e.button>0)return;var i=+r.dataset.i;
 if(e.target.closest('.h')){if(canDrag())startDrag(e,i);return}
 // Holding a row selects everything from the last tapped row up to it.
 var p={x:e.clientX,y:e.clientY,fired:false};p.t=setTimeout(function(){p.fired=true;if(navigator.vibrate)navigator.vibrate(12);tap(i,true)},480);lp=p});
function lpStop(){if(lp&&!lp.fired){clearTimeout(lp.t);lp=null}}
L.addEventListener('pointermove',function(e){if(lp&&!lp.fired&&Math.abs(e.clientX-lp.x)+Math.abs(e.clientY-lp.y)>10)lpStop()});
L.addEventListener('pointerup',lpStop);L.addEventListener('pointercancel',lpStop);

// ---- dragging (by the handle; the selected block moves along when the row is selected) ----
function startDrag(e,i){e.preventDefault();var c=rows[i],ids=sel.has(c.id)?new Set(sel):new Set([c.id]),lr=E('list').getBoundingClientRect(),g=E('ghost');
 g.textContent=c.name+(ids.size>1?'  +'+N(ids.size-1):'');g.style.left=lr.left+'px';g.style.width=lr.width+'px';g.hidden=false;
 drag={i:i,ids:ids,y:e.clientY,gap:i,pid:e.pointerId};var el=pool.get(i);if(el)el.classList.add('dragging');moveDrag();requestAnimationFrame(dragLoop)}
function moveDrag(){var top=E('list').getBoundingClientRect().top,gap=Math.max(0,Math.min(rows.length,Math.round((drag.y-top)/RH)));drag.gap=gap;
 var m=E('mark');m.hidden=false;m.style.transform='translateY('+gap*RH+'px)';E('ghost').style.transform='translateY('+(drag.y-26)+'px)'}
function dragLoop(){if(!drag)return;var tb=E('tools').getBoundingClientRect().bottom,lo=window.innerHeight-E('bar').offsetHeight,d=0;
 if(drag.y<tb+60)d=-Math.min(28,Math.ceil((tb+60-drag.y)/5));else if(drag.y>lo-60)d=Math.min(28,Math.ceil((drag.y-lo+60)/5));
 if(d){window.scrollBy(0,d);moveDrag()}requestAnimationFrame(dragLoop)}
function endDrag(ok){var d=drag,before=null;drag=null;E('ghost').hidden=true;E('mark').hidden=true;var el=pool.get(d.i);if(el)el.classList.remove('dragging');
 if(ok){for(var j=d.gap;j<rows.length;j++)if(!d.ids.has(rows[j].id)){before=rows[j].id;break}if(setList(moveIds(curList(),d.ids,before)))return}
 render()}
window.addEventListener('pointermove',function(e){if(drag&&e.pointerId==drag.pid){e.preventDefault();drag.y=e.clientY;moveDrag()}},{passive:false});
window.addEventListener('pointerup',function(e){if(drag&&e.pointerId==drag.pid)endDrag(true)});
window.addEventListener('pointercancel',function(e){if(drag&&e.pointerId==drag.pid)endDrag(false)});
window.addEventListener('scroll',schedule,{passive:true});
window.addEventListener('resize',function(){schedule();pad()});

// ---- bar ----
function pad(){E('app').style.paddingBottom=(E('bar').offsetHeight+24)+'px'}
function setMsg(t,c){var m=E('msg');m.textContent=t;m.className='msg'+(c?' '+c:'');m.hidden=!t}
function say(t,c){clearTimeout(msgTimer);setMsg(t,c);msgTimer=setTimeout(function(){msgTimer=0;bar()},4500);bar()}
function closePanels(){E('pmove').hidden=true;E('pgroup').hidden=true}
function bar(){var n=sel.size,on=false,allFav=true;E('selbox').hidden=!n;
 if(n){sel.forEach(function(id){if(!isOff(id))on=true;if(!favSet.has(id))allFav=false});E('selcount').textContent=F(T.orgp_selected,N(n));
  E('aoff').textContent=on?T.orgp_switch_off:T.orgp_switch_on;E('aoff').dataset.v=on?'1':'';
  E('afav').textContent=allFav?T.favourite_remove:T.favourite_add;E('afav').dataset.v=allFav?'':'1';E('aungrp').hidden=view[0]!='u'}
 else closePanels();
 E('save').disabled=!isDirty||saving;E('undo').disabled=!hist.length||saving;if(!msgTimer)setMsg(isDirty?T.orgp_unsaved:'','');pad()}
function openGroups(){var l=E('glist');l.innerHTML='';
 own.forEach(function(g){var b=document.createElement('button');b.type='button';b.className='chipb';b.textContent=g.name;
  b.onclick=function(){toGroup(g.name)};l.appendChild(b)});
 l.hidden=!own.length;E('pgroup').hidden=false;E('gname').value='';if(!own.length)E('gname').focus()}
E('acts').onclick=function(e){var b=e.target.closest('button');if(!b)return;var a=b.dataset.a,was;
 if(a=='top'){closePanels();moveTo(1)}
 else if(a=='pos'){was=E('pmove').hidden;closePanels();if(was){E('pmove').hidden=false;E('pos').value='';E('pos').focus()}pad()}
 else if(a=='off')setOff(!!b.dataset.v);
 else if(a=='fav')setFav(!!b.dataset.v);
 else if(a=='grp'){was=E('pgroup').hidden;closePanels();if(was)openGroups();pad()}
 else if(a=='ungrp')unGroup()};
E('posgo').onclick=function(){var p=parseInt(E('pos').value,10);if(p>0){closePanels();moveTo(p)}else E('pos').focus()};
E('pos').onkeydown=function(e){if(e.key=='Enter')E('posgo').click()};
E('ggo').onclick=function(){toGroup(E('gname').value)};
E('gname').onkeydown=function(e){if(e.key=='Enter')toGroup(this.value)};
E('poscx').onclick=E('gcx').onclick=function(){closePanels();pad()};
E('clear').onclick=function(){sel.clear();anchor=null;setRange(false);paint()};
E('undo').onclick=undo;E('save').onclick=save;

// ---- toolbar and own-group controls ----
function toTop(){var y=E('list').getBoundingClientRect().top+window.scrollY-E('tools').offsetHeight-12;if(window.scrollY>y)window.scrollTo(0,Math.max(0,y))}
E('q').addEventListener('input',function(){clearTimeout(qt);var v=this.value;qt=setTimeout(function(){query=fold(v.trim());build();toTop()},140)});
E('view').onchange=function(){view=this.value;E('gtools').hidden=view[0]!='u';E('renbox').hidden=true;setRange(false);build();bar();toTop()};
E('range').onclick=function(){setRange(!rangeMode)};
E('selall').onclick=function(){rows.forEach(function(c){sel.add(c.id)});paint()};
E('ren').onclick=function(){var g=ownView();if(!g)return;E('renbox').hidden=false;E('rname').value=g.name;E('rname').removeAttribute('aria-invalid');E('rname').focus()};
E('rgo').onclick=function(){var g=ownView(),v=E('rname').value.trim();if(!g)return;
 if(v&&v!=g.name&&own.some(function(x){return x!==g&&x.name.toLowerCase()==v.toLowerCase()})){E('rname').setAttribute('aria-invalid','true');E('rname').focus();return}
 E('renbox').hidden=true;if(!v||v==g.name)return;keep();g.name=v;changed()};
E('rname').onkeydown=function(e){if(e.key=='Enter')E('rgo').click();else if(e.key=='Escape')E('renbox').hidden=true};
E('rcx').onclick=function(){E('renbox').hidden=true};
E('del').onclick=function(){var g=ownView();if(!g)return;keep();own.splice(own.indexOf(g),1);view='all';changed();say(T.orgp_deleted,'')};
document.addEventListener('keydown',function(e){if(e.key=='Escape'){closePanels();setRange(false);pad()}});

// ---- a file on the phone ----
var kept=null,keeping=false;
function km(t,c){var m=E('kmsg');m.textContent=t||'';m.className='km'+(c?' '+c:'');m.hidden=!t}
function kdrop(){kept=null;E('kask').hidden=true;E('kfile').value=''}
E('ksave').onclick=async function(){kdrop();if(isDirty){km(T.orgp_keep_first,'bad');return}
 // Asked first, so that a wrong code or a TV that is gone is said here instead of on an empty page.
 var r=await fetch('/status?pin='+encodeURIComponent(code()),{cache:'no-store'}).catch(function(){return null});
 if(r&&r.status==403){await denied(r);return}
 if(!r||!r.ok){km(T.phone_offline,'bad');return}
 location.href='/${Backup.FILE_NAME}?pin='+encodeURIComponent(code());km('✓ '+T.orgp_keep_saved,'ok')};
E('kopen').onclick=function(){if(keeping)return;kdrop();km('');E('kfile').click()};
E('kfile').onchange=async function(){var f=this.files[0];if(!f)return;var t=await f.text().catch(function(){return''}),d=null;
 try{d=JSON.parse(t)}catch(e){}
 var c=d&&d.app=='MyTV Live'&&d.channels;if(!c){kdrop();km(T.orgp_keep_bad,'bad');return}
 function n(a){return N(Array.isArray(a)?a.length:0)}
 var w=new Date(d.created);E('kwhen').textContent=isNaN(w)?f.name:F(T.orgp_keep_file,w.toLocaleString(LANG,{dateStyle:'long',timeStyle:'short'}));
 E('kcount').textContent=F(T.orgp_keep_counts,n(c.favourites),n(c.own),n(c.off));kept=t;E('kask').hidden=false;
 E('kask').scrollIntoView({block:'nearest'})};
E('kno').onclick=function(){if(!keeping)kdrop()};
E('kgo').onclick=async function(){if(keeping||!kept)return;keeping=true;E('kgo').disabled=true;E('kgo').textContent=T.orgp_keep_busy;
 var r=await fetch('/organise/restore?pin='+encodeURIComponent(code()),{method:'POST',headers:{'Content-Type':'application/json'},body:kept})
  .catch(function(){return null});
 keeping=false;E('kgo').disabled=false;E('kgo').textContent=T.orgp_keep_go;
 if(r&&r.status==403){await denied(r);return}
 if(!r){km(T.phone_offline,'bad');return}
 kdrop();if(!r.ok){km(T.orgp_keep_bad,'bad');return}
 km('✓ '+T.orgp_keep_done,'ok');isDirty=false;load(true)};

// ---- start ----
E('again').onclick=function(){load(false)};
E('code').addEventListener('input',function(){var v=this.value.trim();if(!/^\d{4}$/.test(v))return;pin=v;E('codeerr').hidden=true;
 if(E('app').hidden)load(false);else{E('codecard').hidden=true;save()}});
if(/^\d{4}$/.test(pin))load(false);else{E('codecard').hidden=false;E('code').focus()}
</script></body></html>"""
    }
}

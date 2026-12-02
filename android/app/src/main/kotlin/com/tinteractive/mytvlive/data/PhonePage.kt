// SPDX-License-Identifier: GPL-3.0-only
package com.tinteractive.mytvlive.data

import org.json.JSONObject

/**
 * The phone's page for adding a subscription, in the app's own look: solid dark background, glass cards, a white
 * button with dark text, the red live dot. One file, nothing loaded from elsewhere. [t] holds the app's texts in the
 * app's language (keys as in tools/strings.py); in HTML they are escaped, in the script they are JSON strings.
 */
object PhonePage {
    /** The texts the page needs (string resource names). */
    val KEYS = listOf(
        "app_name", "phone_page_title", "phone_page_intro", "phone_code", "add_xtream", "add_m3u", "field_server", "field_server_hint",
        "field_user", "field_password", "field_url", "field_url_hint", "phone_show", "phone_hide", "phone_send", "phone_sent",
        "err_fill_in", "phone_wrong_code", "phone_locked", "phone_offline", "phone_done_hint", "phone_send_again",
    )

    private fun esc(s: String) = s.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;").replace("\"", "&quot;")

    fun html(t: Map<String, String>, lang: String): String {
        fun h(k: String) = esc(t[k].orEmpty())
        val texts = JSONObject(t as Map<*, *>).toString().replace("<", "\\u003c")
        return """<!doctype html><html lang="${esc(lang)}"><head><meta charset="utf-8">
<meta name="viewport" content="width=device-width,initial-scale=1,viewport-fit=cover"><meta name="theme-color" content="#0e1014">
<title>${h("app_name")}</title><style>
:root{color-scheme:dark;--bg:#0e1014;--card:rgba(255,255,255,.07);--line:rgba(255,255,255,.14);--dim:rgba(255,255,255,.74);
--faint:rgba(255,255,255,.52);--ink:#14171b;--red:#ff453a;--green:#30d158;--amber:#ffd58a}
*{box-sizing:border-box}
body{margin:0;min-height:100vh;background:var(--bg);color:#fff;font:16px/1.45 Roboto,system-ui,-apple-system,"Segoe UI",sans-serif;
display:flex;justify-content:center;padding:max(22px,env(safe-area-inset-top)) max(18px,env(safe-area-inset-right)) max(40px,env(safe-area-inset-bottom)) max(18px,env(safe-area-inset-left))}
main{width:100%;max-width:460px}
.brand{display:flex;align-items:center;gap:8px;font-weight:700;font-size:15px;color:var(--dim);margin:4px 4px 18px}
.brand i{width:9px;height:9px;border-radius:50%;background:var(--red)}
h1{font-size:28px;line-height:1.15;margin:0 4px 8px;font-weight:700;letter-spacing:-.01em}
.intro{margin:0 4px 20px;color:var(--dim)}
.card{background:var(--card);border:1px solid var(--line);border-radius:22px;padding:18px;margin-bottom:14px}
.seg{display:grid;grid-template-columns:1fr 1fr;gap:4px;padding:4px;border-radius:16px;background:rgba(0,0,0,.35);margin-bottom:18px}
.seg button{border:0;background:none;padding:11px 6px;border-radius:12px;font:600 15px/1.2 inherit;color:var(--dim);cursor:pointer}
.seg button[aria-pressed=true]{background:#fff;color:var(--ink)}
label{display:block;font-size:12px;font-weight:600;letter-spacing:.1em;text-transform:uppercase;color:var(--faint);margin:16px 2px 7px}
.fields label:first-child{margin-top:0}
input,textarea{width:100%;font:500 17px/1.35 inherit;color:#fff;background:rgba(0,0,0,.32);border:1px solid rgba(255,255,255,.18);
border-radius:14px;padding:13px 14px;outline:0;-webkit-appearance:none;appearance:none}
textarea{resize:vertical;min-height:104px;word-break:break-all}
input:focus,textarea:focus{border-color:#fff}
input::placeholder,textarea::placeholder{color:rgba(255,255,255,.34)}
.pw{position:relative}.pw input{padding-right:96px}
.pw button{position:absolute;right:6px;top:6px;bottom:6px;padding:0 12px;border:0;border-radius:10px;background:rgba(255,255,255,.13);
color:#fff;font:600 14px inherit;cursor:pointer}
#code{font-size:26px;font-weight:600;letter-spacing:.45em;text-align:center;padding-left:.45em}
.err{color:var(--amber);font-weight:600;margin:14px 2px 0}
.send{width:100%;font:700 18px inherit;padding:16px;border:0;border-radius:18px;background:#fff;color:var(--ink);margin-top:20px;cursor:pointer}
.send:active{transform:scale(.985)}.send:disabled{opacity:.45}
#st .t{font-size:20px;font-weight:700;margin:0;display:flex;align-items:center;gap:10px}
#st .x{color:var(--dim);margin:6px 0 0}
#st.ok .t{color:var(--green)}#st.bad .t{color:var(--amber)}
.spin{flex:none;width:18px;height:18px;border-radius:50%;border:2.5px solid rgba(255,255,255,.25);border-top-color:#fff;animation:s 1s linear infinite}
@keyframes s{to{transform:rotate(360deg)}}
@media (prefers-reduced-motion:reduce){.spin{animation:none}}
[hidden]{display:none!important}
</style></head><body><main>
<div class="brand"><i></i>${h("app_name")}</div>
<h1>${h("phone_page_title")}</h1>
<p class="intro">${h("phone_page_intro")}</p>
<div class="card" id="codecard" hidden><label for="code">${h("phone_code")}</label>
<input id="code" inputmode="numeric" pattern="[0-9]*" maxlength="4" autocomplete="off"></div>
<form class="card" id="form" novalidate>
<div class="seg" role="group"><button type="button" id="kx" aria-pressed="true">${h("add_xtream")}</button><button type="button" id="km" aria-pressed="false">${h("add_m3u")}</button></div>
<div class="fields" id="fx">
<label for="server">${h("field_server")}</label><input id="server" type="url" inputmode="url" autocomplete="off" autocapitalize="none" spellcheck="false" placeholder="${h("field_server_hint")}">
<label for="user">${h("field_user")}</label><input id="user" autocomplete="username" autocapitalize="none" spellcheck="false">
<label for="password">${h("field_password")}</label><div class="pw"><input id="password" type="password" autocomplete="current-password" autocapitalize="none" spellcheck="false"><button type="button" id="eye">${h("phone_show")}</button></div>
</div>
<div class="fields" id="fm" hidden>
<label for="url">${h("field_url")}</label><textarea id="url" inputmode="url" autocapitalize="none" spellcheck="false" placeholder="${h("field_url_hint")}"></textarea>
</div>
<p class="err" id="err" hidden></p>
<button class="send" id="send" type="submit">${h("phone_send")}</button>
</form>
<div class="card" id="st" hidden><p class="t"><span class="spin" id="spin"></span><span id="stt"></span></p><p class="x" id="stx"></p></div>
</main><script>
var T=$texts,E=function(i){return document.getElementById(i)},q=new URLSearchParams(location.search);
var kind='xtream',pin=q.get('pin')||'',poll=null;
if(!/^\d{4}$/.test(pin))E('codecard').hidden=false;
function setKind(k){kind=k;E('kx').setAttribute('aria-pressed',k=='xtream');E('km').setAttribute('aria-pressed',k=='m3u');
 E('fx').hidden=k!='xtream';E('fm').hidden=k!='m3u';E('err').hidden=true}
E('kx').onclick=function(){setKind('xtream')};E('km').onclick=function(){setKind('m3u')};
E('eye').onclick=function(){var p=E('password'),show=p.type=='password';p.type=show?'text':'password';this.textContent=show?T.phone_hide:T.phone_show};
// A pasted provider link with the user name and password in it fills in all three fields.
E('server').addEventListener('input',function(){try{var u=new URL(this.value.trim());var a=u.searchParams.get('username'),b=u.searchParams.get('password');
 if(a&&b){E('user').value=a;E('password').value=b;this.value=u.origin}}catch(e){}});
function err(t){var e=E('err');e.textContent=t||'';e.hidden=!t}
function status(cls,title,text,busy){var s=E('st');s.hidden=false;s.className='card'+(cls?' '+cls:'');E('stt').textContent=title;E('stx').textContent=text||'';E('spin').hidden=!busy;
 s.scrollIntoView({behavior:'smooth',block:'nearest'})}
function code(){return /^\d{4}$/.test(pin)?pin:E('code').value.trim()}
E('form').onsubmit=async function(ev){ev.preventDefault();err('');
 var d={kind:kind,server:E('server').value.trim(),user:E('user').value.trim(),password:E('password').value,url:E('url').value.trim()};
 if(kind=='xtream'?!(d.server&&d.user&&d.password):!d.url){err(T.err_fill_in);return}
 E('send').disabled=true;
 var r=await fetch('/submit?pin='+encodeURIComponent(code()),{method:'POST',headers:{'Content-Type':'application/json'},body:JSON.stringify(d)}).catch(function(){return null});
 if(!r){E('send').disabled=false;err(T.phone_offline);return}
 if(r.status==403){var j=await r.json().catch(function(){return{}});pin='';E('codecard').hidden=false;E('send').disabled=!!j.locked;err(j.locked?T.phone_locked:T.phone_wrong_code);return}
 if(!r.ok){E('send').disabled=false;err(T.phone_offline);return}
 status('',T.phone_sent,'',true);clearInterval(poll);poll=setInterval(check,1500)};
async function check(){var r=await fetch('/status?pin='+encodeURIComponent(code())).catch(function(){return null});
 if(!r||!r.ok)return;var s=await r.json();
 if(s.phase=='loading')status('',s.title,s.text,true);
 else if(s.phase=='ready'){clearInterval(poll);status('ok','✓ '+s.title,T.phone_done_hint,false);E('send').disabled=false;E('send').textContent=T.phone_send_again}
 else if(s.phase=='failed'){clearInterval(poll);status('bad',s.title,s.text,false);E('send').disabled=false;E('send').textContent=T.phone_send_again}}
</script></body></html>"""
    }
}

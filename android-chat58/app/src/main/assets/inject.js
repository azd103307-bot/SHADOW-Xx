(function () {
  "use strict";
  var KEY = "chat-identity";
  var HEARTS = "pally-hearts";
  var APK_URL = "https://github.com/azd103307-bot/SHADOW-Xx/releases/download/chat59-v1/59chat.apk";

  var st = document.createElement("style");
  st.textContent = ".msg{font-size:14px !important;padding:6px 10px !important;border-radius:14px !important;max-width:80% !important;line-height:1.45 !important;box-shadow:none !important}" +
    ".msg .msg-body{font-size:14px !important;white-space:pre-wrap !important}" +
    ".msg .msg-meta{font-size:10px !important;opacity:.6}" +
    ".msg .pally-quote{display:block;font-size:12px;opacity:.75;border-inline-start:3px solid #7fe3c0;padding:2px 8px;margin-bottom:4px;border-radius:6px;background:rgba(127,227,192,.10)}" +
    "#pally-reply{font-size:12px !important}";
  document.head.appendChild(st);

  function hearts() {
    try { return JSON.parse(localStorage.getItem(HEARTS) || "{}") || {}; } catch (e) { return {}; }
  }
  function saveHearts(h) {
    try { localStorage.setItem(HEARTS, JSON.stringify(h)); } catch (e) {}
  }

  function showGate() {
    if (localStorage.getItem(KEY)) return;
    var old = document.getElementById("pally-gate");
    if (old) old.remove();
    var d = document.createElement("div");
    d.id = "pally-gate";
    d.style.cssText = "position:fixed;inset:0;z-index:2147483646;background:#081513;display:flex;flex-direction:column;justify-content:center;align-items:center;gap:16px;padding:24px;font-family:Almarai,Tahoma,sans-serif;color:#e8f4f1;direction:rtl";
    var h = document.createElement("div");
    h.textContent = "اكتب اسمك";
    h.style.cssText = "font-size:24px;font-weight:800";
    var i = document.createElement("input");
    i.type = "text";
    i.maxLength = 30;
    i.placeholder = "اكتب اسمك";
    i.style.cssText = "width:100%;max-width:320px;height:56px;border-radius:14px;border:1px solid rgba(127,227,192,.35);background:#0f2320;color:#e8f4f1;font-size:18px;text-align:center;padding:0 12px;outline:none";
    var b = document.createElement("button");
    b.textContent = "ابدأ المحادثة";
    b.style.cssText = "width:100%;max-width:320px;height:56px;border:0;border-radius:999px;background:#7fe3c0;color:#04140f;font-size:18px;font-weight:800";
    b.onclick = function () {
      var v = (i.value || "").trim();
      if (!v) return;
      try { localStorage.setItem(KEY, v.slice(0, 30)); } catch (e) {}
      location.reload();
    };
    d.appendChild(h);
    d.appendChild(i);
    d.appendChild(b);
    document.body.appendChild(d);
  }

  function hookMic() {
    var mic = document.getElementById("micBtn");
    if (!mic) return false;
    if (mic.getAttribute("data-pally-mic")) return true;
    mic.setAttribute("data-pally-mic", "1");
    var rec = null;
    var chunks = [];
    mic.addEventListener("click", function (ev) {
      ev.preventDefault();
      ev.stopPropagation();
      if (!localStorage.getItem(KEY)) return;
      if (rec && rec.state === "recording") { rec.stop(); return; }
      if (!navigator.mediaDevices || !navigator.mediaDevices.getUserMedia || typeof MediaRecorder === "undefined") return;
      navigator.mediaDevices.getUserMedia({ audio: true }).then(function (stream) {
        chunks = [];
        rec = new MediaRecorder(stream);
        mic.style.background = "#e53935";
        mic.style.color = "#ffffff";
        rec.ondataavailable = function (e) { if (e.data && e.data.size) chunks.push(e.data); };
        rec.onstop = function () {
          mic.style.background = "";
          mic.style.color = "";
          try { stream.getTracks().forEach(function (x) { x.stop(); }); } catch (e) {}
          var blob = new Blob(chunks, { type: rec.mimeType || "audio/webm" });
          var fd = new FormData();
          fd.append("name", localStorage.getItem(KEY) || "");
          fd.append("body", "");
          fd.append("media", blob, "recording.webm");
          fetch("/api/messages", { method: "POST", body: fd }).then(function () { location.reload(); });
        };
        rec.start();
      }).catch(function () { var mi = document.getElementById("micInput"); if (mi) mi.click(); });
    }, true);
    return true;
  }

  function makeOverlay(id) {
    var old = document.getElementById(id);
    if (old) old.remove();
    var d = document.createElement("div");
    d.id = id;
    d.style.cssText = "position:fixed;inset:0;z-index:2147483647;background:#081513;display:flex;flex-direction:column;justify-content:center;align-items:center;gap:16px;padding:24px;font-family:Almarai,Tahoma,sans-serif;color:#e8f4f1;direction:rtl";
    document.body.appendChild(d);
    return d;
  }

  function showInvite() {
    var d = makeOverlay("pally-invite");
    var h = document.createElement("div");
    h.textContent = "دعوة للدردشة";
    h.style.cssText = "font-size:24px;font-weight:800";
    var i = document.createElement("input");
    i.type = "tel";
    i.inputMode = "tel";
    i.placeholder = "اكتب رقم شخص";
    i.style.cssText = "width:100%;max-width:320px;height:56px;border-radius:14px;border:1px solid rgba(127,227,192,.35);background:#0f2320;color:#e8f4f1;font-size:18px;text-align:center;padding:0 12px;outline:none;direction:ltr";
    var b = document.createElement("button");
    b.textContent = "إرسال عبر الواتساب";
    b.style.cssText = "width:100%;max-width:320px;height:56px;border:0;border-radius:999px;background:#25d366;color:#04140f;font-size:18px;font-weight:800";
    b.onclick = function () {
      var tel = (i.value || "").replace(/[^0-9+]/g, "").replace(/^\+/, "").replace(/^00/, "");
      if (tel.length < 8) return;
      var msg = "تعال دردش معي! حمّل التطبيق من هنا: " + APK_URL;
      window.location.href = "https://wa.me/" + tel + "?text=" + encodeURIComponent(msg);
    };
    var x = document.createElement("button");
    x.textContent = "رجوع";
    x.style.cssText = "width:100%;max-width:320px;height:48px;border:1px solid rgba(127,227,192,.35);border-radius:999px;background:transparent;color:#e8f4f1;font-size:16px";
    x.onclick = function () { d.remove(); };
    d.appendChild(h);
    d.appendChild(i);
    d.appendChild(b);
    d.appendChild(x);
  }

  function showDeleteAll() {
    var d = makeOverlay("pally-delall");
    var h = document.createElement("div");
    h.textContent = "حذف كل الرسائل";
    h.style.cssText = "font-size:24px;font-weight:800";
    var b = document.createElement("button");
    b.textContent = "حذف الكل";
    b.style.cssText = "width:100%;max-width:320px;height:56px;border:0;border-radius:999px;background:#e53935;color:#fff;font-size:18px;font-weight:800";
    b.onclick = function () {
      b.textContent = "جاري الحذف…";
      b.disabled = true;
      fetch("/api/messages?after=0", { headers: { accept: "application/json" }, cache: "no-store" })
        .then(function (r) { return r.json(); })
        .then(function (data) {
          var list = (data && data.messages) || [];
          var name = localStorage.getItem(KEY) || "";
          var chain = Promise.resolve();
          list.forEach(function (m) {
            chain = chain.then(function () {
              return fetch("/api/messages/" + m.id + "/delete", {
                method: "POST",
                headers: { "content-type": "application/json", accept: "application/json" },
                body: JSON.stringify({ name: name })
              }).catch(function () {});
            });
          });
          return chain;
        })
        .then(function () { location.reload(); });
    };
    var x = document.createElement("button");
    x.textContent = "رجوع";
    x.style.cssText = "width:100%;max-width:320px;height:48px;border:1px solid rgba(127,227,192,.35);border-radius:999px;background:transparent;color:#e8f4f1;font-size:16px";
    x.onclick = function () { d.remove(); };
    d.appendChild(h);
    d.appendChild(b);
    d.appendChild(x);
  }

  function hookIcon() {
    var icon = document.querySelector(".brand-icon");
    if (!icon || !localStorage.getItem(KEY)) return false;
    if (icon.getAttribute("data-pally-inv")) return true;
    icon.setAttribute("data-pally-inv", "1");
    var count = 0;
    var timer = null;
    icon.addEventListener("click", function (ev) {
      ev.preventDefault();
      ev.stopPropagation();
      count += 1;
      window.clearTimeout(timer);
      timer = window.setTimeout(function () {
        var c = count;
        count = 0;
        if (c >= 7) showDeleteAll();
        else if (c >= 5) showInvite();
      }, 900);
    }, true);
    return true;
  }

  function addHeart(msg) {
    var s = document.createElement("span");
    s.className = "pally-heart";
    s.textContent = "\u2764\ufe0f";
    s.style.cssText = "position:absolute;bottom:-4px;inset-inline-start:6px;font-size:13px;line-height:1";
    msg.style.position = "relative";
    msg.appendChild(s);
  }

  function markHearts() {
    var h = hearts();
    var nodes = document.querySelectorAll(".msg[data-id]");
    for (var i = 0; i < nodes.length; i++) {
      var id = nodes[i].getAttribute("data-id");
      if (h[id] && !nodes[i].querySelector(".pally-heart")) addHeart(nodes[i]);
    }
  }

  function renderQuotes() {
    var nodes = document.querySelectorAll(".msg .msg-body");
    for (var i = 0; i < nodes.length; i++) {
      if (nodes[i].getAttribute("data-pally-q")) continue;
      nodes[i].setAttribute("data-pally-q", "1");
      var t = nodes[i].textContent || "";
      var m = t.match(/^\[\[q:(.*?)\]\]\n?([\s\S]*)$/);
      if (!m) continue;
      nodes[i].textContent = "";
      var q = document.createElement("span");
      q.className = "pally-quote";
      q.textContent = m[1];
      nodes[i].appendChild(q);
      nodes[i].appendChild(document.createTextNode(m[2]));
    }
  }

  var lastTapId = null;
  var lastTapAt = 0;
  function hookHearts() {
    var stream = document.getElementById("stream");
    if (!stream || stream.getAttribute("data-pally-hearts")) return true;
    stream.setAttribute("data-pally-hearts", "1");
    stream.addEventListener("click", function (ev) {
      var el = ev.target;
      if (!el || typeof el.closest !== "function") return;
      var msg = el.closest(".msg");
      if (!msg) return;
      var id = msg.getAttribute("data-id");
      if (!id) return;
      var now = Date.now();
      if (lastTapId === id && now - lastTapAt < 450) {
        lastTapId = null;
        lastTapAt = 0;
        var h = hearts();
        if (h[id]) {
          delete h[id];
          var badge = msg.querySelector(".pally-heart");
          if (badge) badge.remove();
        } else {
          h[id] = 1;
          addHeart(msg);
        }
        saveHearts(h);
        return;
      }
      lastTapId = id;
      lastTapAt = now;
    }, false);
    setTimeout(markHearts, 600);
    setInterval(function () { markHearts(); renderQuotes(); }, 2500);
    setTimeout(renderQuotes, 600);
    return true;
  }

  var replyText = "";
  function showReplyBar(text) {
    replyText = text || "";
    var old = document.getElementById("pally-reply");
    if (old) old.remove();
    if (!replyText) return;
    var form = document.getElementById("composerForm");
    if (!form) return;
    var bar = document.createElement("div");
    bar.id = "pally-reply";
    bar.style.cssText = "display:flex;align-items:center;gap:8px;padding:5px 10px;margin:0 8px;border-radius:10px;background:rgba(127,227,192,.15);color:#e8f4f1;font-family:Almarai,Tahoma,sans-serif;border-inline-start:3px solid #7fe3c0";
    var t = document.createElement("span");
    t.textContent = "رد على: " + replyText;
    t.style.cssText = "flex:1;overflow:hidden;text-overflow:ellipsis;white-space:nowrap";
    var x = document.createElement("button");
    x.type = "button";
    x.textContent = "\u2715";
    x.style.cssText = "border:0;background:transparent;color:#e8f4f1;font-size:16px";
    x.onclick = function () { replyText = ""; bar.remove(); };
    bar.appendChild(t);
    bar.appendChild(x);
    form.parentNode.insertBefore(bar, form);
  }

  function hookReply() {
    var form = document.getElementById("composerForm");
    var stream = document.getElementById("stream");
    if (!form || !stream) return false;
    if (form.getAttribute("data-pally-reply")) return true;
    form.setAttribute("data-pally-reply", "1");
    form.addEventListener("submit", function () {
      var input = document.getElementById("messageInput");
      if (!input || !replyText) return;
      var v = (input.value || "").trim();
      var q = replyText.replace(/\n+/g, " ").slice(0, 80);
      input.value = v ? "[[q:" + q + "]]\n" + v : "[[q:" + q + "]]";
      replyText = "";
      var bar = document.getElementById("pally-reply");
      if (bar) bar.remove();
      setTimeout(renderQuotes, 1500);
    }, true);

    var startX = 0, startY = 0, msgEl = null;
    stream.addEventListener("touchstart", function (ev) {
      if (ev.touches.length !== 1) return;
      var el = ev.target;
      if (!el || typeof el.closest !== "function") return;
      msgEl = el.closest(".msg");
      if (!msgEl) return;
      startX = ev.touches[0].clientX;
      startY = ev.touches[0].clientY;
    }, { passive: true });
    stream.addEventListener("touchend", function (ev) {
      if (!msgEl) return;
      var t = ev.changedTouches && ev.changedTouches[0];
      if (!t) return;
      var dx = t.clientX - startX;
      var dy = Math.abs(t.clientY - startY);
      if (dx < -70 && dy < 50) {
        var body = msgEl.querySelector(".msg-body");
        var txt = body ? body.textContent : "رسالة";
        showReplyBar(txt);
        var input = document.getElementById("messageInput");
        if (input) input.focus();
      }
      msgEl = null;
    }, { passive: true });
    return true;
  }

  showGate();
  var tries = 0;
  var timer = window.setInterval(function () {
    tries += 1;
    hookMic();
    hookIcon();
    var a = hookHearts();
    var b = hookReply();
    if ((a && b) || tries > 150) clearInterval(timer);
  }, 400);
})();

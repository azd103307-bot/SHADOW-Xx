(function () {
  "use strict";
  var KEY = "chat-identity";
  var APK_URL = "https://github.com/azd103307-bot/SHADOW-Xx/releases/download/chat59-v1/59chat.apk";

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

  showGate();
  var tries = 0;
  var timer = window.setInterval(function () {
    tries += 1;
    hookMic();
    if ((hookMic() && hookIcon()) || tries > 100) clearInterval(timer);
  }, 400);
})();

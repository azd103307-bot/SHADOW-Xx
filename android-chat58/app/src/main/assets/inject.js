(function () {
  "use strict";
  var KEY = "chat-identity";

  function showGate() {
    if (localStorage.getItem(KEY)) return;
    var old = document.getElementById("pally-gate");
    if (old) old.remove();
    var d = document.createElement("div");
    d.id = "pally-gate";
    d.style.cssText = "position:fixed;inset:0;z-index:2147483647;background:#081513;display:flex;flex-direction:column;justify-content:center;align-items:center;gap:16px;padding:24px;font-family:Almarai,Tahoma,sans-serif;color:#e8f4f1;direction:rtl";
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

  showGate();
  var tries = 0;
  var timer = setInterval(function () {
    tries += 1;
    if (hookMic() || tries > 100) clearInterval(timer);
  }, 400);
})();

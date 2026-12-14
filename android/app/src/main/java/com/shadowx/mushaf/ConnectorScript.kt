package com.shadowx.mushaf

import org.json.JSONObject

object ConnectorScript {
    fun observer(): String = """
(() => {
  if (window.__bnmRoomObserverInstalled) return;
  window.__bnmRoomObserverInstalled = true;

  let requestId = "";
  let baselineNode = null;
  let baselineText = "";
  let lastText = "";
  let completedText = "";
  let writingSent = false;
  let quietTimer = null;

  const post = (type, text) => {
    try {
      window.BnmRoom.postMessage(JSON.stringify({
        type: type,
        text: text || "",
        requestId: requestId
      }));
    } catch (_) {}
  };

  const latestAssistant = () => {
    const nodes = document.querySelectorAll('[data-message-author-role="assistant"]');
    return nodes.length ? nodes[nodes.length - 1] : null;
  };

  const stopVisible = () => {
    const selectors = [
      '[data-testid="stop-button"]',
      'button[aria-label*="Stop"]',
      'button[aria-label*="إيقاف"]'
    ];
    return selectors.some(selector => {
      const node = document.querySelector(selector);
      return !!node && node.offsetParent !== null && !node.disabled;
    });
  };

  window.__bnmRoomArm = (id) => {
    requestId = id || "";
    baselineNode = latestAssistant();
    baselineText = baselineNode
      ? (baselineNode.innerText || baselineNode.textContent || "").trim()
      : "";
    lastText = "";
    completedText = "";
    writingSent = false;
    if (quietTimer) clearTimeout(quietTimer);
    quietTimer = null;
  };

  const inspect = () => {
    if (!requestId) return;

    const node = latestAssistant();
    if (!node) return;

    const text = (node.innerText || node.textContent || "").trim();
    if (!text) return;
    if (node === baselineNode && text === baselineText) return;

    if (text !== lastText) {
      lastText = text;
      if (!writingSent) {
        writingSent = true;
        post("writing", "");
      }
      if (quietTimer) clearTimeout(quietTimer);

      quietTimer = setTimeout(() => {
        quietTimer = null;
        const currentNode = latestAssistant();
        const current = currentNode
          ? (currentNode.innerText || currentNode.textContent || "").trim()
          : "";
        if (current && current === lastText && !stopVisible() && completedText !== current) {
          completedText = current;
          post("complete", current);
          requestId = "";
        }
      }, 1200);
    } else if (writingSent && !stopVisible() && completedText !== text && !quietTimer) {
      quietTimer = setTimeout(() => {
        quietTimer = null;
        if (!stopVisible() && text === lastText && completedText !== text) {
          completedText = text;
          post("complete", text);
          requestId = "";
        }
      }, 1200);
    }
  };

  const start = () => {
    if (!document.documentElement) return;
    new MutationObserver(inspect).observe(document.documentElement, {
      subtree: true,
      childList: true,
      characterData: true
    });
    setInterval(inspect, 500);
    post("ready", "");
  };

  if (document.readyState === "loading") {
    document.addEventListener("DOMContentLoaded", start, {once:true});
  } else {
    start();
  }
})();
""".trimIndent()

    fun sendPrompt(text: String, requestId: String): String {
        val quotedText = JSONObject.quote(text)
        val quotedId = JSONObject.quote(requestId)

        return """
(() => {
  const value = $quotedText;
  const id = $quotedId;

  const notify = (type, text) => {
    try {
      window.BnmRoom.postMessage(JSON.stringify({
        type: type,
        text: text || "",
        requestId: id
      }));
    } catch (_) {}
  };

  if (typeof window.__bnmRoomArm !== "function") {
    notify("error", "مراقب الرد غير جاهز");
    return;
  }

  window.__bnmRoomArm(id);

  const input =
    document.querySelector("#prompt-textarea") ||
    document.querySelector("textarea") ||
    document.querySelector('[contenteditable="true"]');

  if (!input) {
    notify("error", "لم يتم العثور على مربع الكتابة");
    return;
  }

  input.focus();

  if (input.tagName === "TEXTAREA" || input.tagName === "INPUT") {
    const proto = input.tagName === "TEXTAREA"
      ? window.HTMLTextAreaElement.prototype
      : window.HTMLInputElement.prototype;
    const setter = Object.getOwnPropertyDescriptor(proto, "value")?.set;
    if (setter) setter.call(input, value);
    else input.value = value;
  } else {
    input.textContent = value;
  }

  input.dispatchEvent(new InputEvent("input", {
    bubbles: true,
    inputType: "insertText",
    data: value
  }));
  input.dispatchEvent(new Event("change", {bubbles:true}));

  setTimeout(() => {
    const button =
      document.querySelector('[data-testid="send-button"]') ||
      Array.from(document.querySelectorAll("button")).find(node => {
        const label = ((node.getAttribute("aria-label") || "") + " " +
          (node.innerText || "")).toLowerCase();
        return label.includes("send") || label.includes("إرسال");
      });

    if (!button || button.disabled) {
      notify("error", "زر الإرسال غير متاح");
      return;
    }

    button.click();
    notify("sent", "");
  }, 300);
})();
""".trimIndent()
    }

    fun stopGeneration(): String = """
(() => {
  const button =
    document.querySelector('[data-testid="stop-button"]') ||
    document.querySelector('button[aria-label*="Stop"]') ||
    document.querySelector('button[aria-label*="إيقاف"]');
  if (button && !button.disabled) button.click();
  if (typeof window.__bnmRoomArm === "function") window.__bnmRoomArm("");
})();
""".trimIndent()
}

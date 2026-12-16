package com.shadowx.airoom

/**
 * Isolated page-reading and message-writing bridge for the AI room WebViews.
 * All selectors come from SiteAdapter; no page code is injected into other apps.
 */
object ConnectorScript {
    fun observer(config: String): String = """
        (() => {
          const c = $config;
          const post = (type, text, requestId) => {
            try {
              if (window.BnmRoom) BnmRoom.postMessage(JSON.stringify({
                type, text: text || "", requestId: requestId || ""
              }));
            } catch (_) {}
          };
          if (window.__bnmRoomObserverInstalled) {
            post("ready", "");
            return;
          }
          window.__bnmRoomObserverInstalled = true;
          let requestId = "";
          let baseline = "";
          let lastText = "";
          let stableTimer = 0;
          const queryAll = selectors => {
            for (const selector of selectors || []) {
              try {
                const nodes = [...document.querySelectorAll(selector)];
                if (nodes.length) return nodes;
              } catch (_) {}
            }
            return [];
          };
          const latestAnswer = () => {
            const nodes = queryAll(c.response);
            const fallback = nodes.length ? nodes :
              queryAll([
                '[data-message-author-role="assistant"]',
                '[data-testid^="conversation-turn-"] [data-message-author-role="assistant"]',
                'main article [data-message-author-role="assistant"]'
              ]);
            return fallback.filter(node => node && node.isConnected).pop() || null;
          };
          const textOf = node => node ?
            (node.innerText || node.textContent || "").split(String.fromCharCode(160)).join(" ").trim() : "";
          const isGenerating = () => {
            const explicit = queryAll(c.stop);
            if (explicit.some(node => {
              const style = getComputedStyle(node);
              return style.display !== "none" && style.visibility !== "hidden" &&
                node.getClientRects().length > 0 && !node.disabled;
            })) return true;
            return [...document.querySelectorAll(
              'button[aria-label*="Stop"],button[aria-label*="إيقاف"],button[data-testid*="stop"]'
            )].some(node => node.getClientRects().length > 0 && !node.disabled);
          };
          window.__bnmRoomArm = id => {
            requestId = id || "";
            baseline = textOf(latestAnswer());
            lastText = "";
            clearTimeout(stableTimer);
          };
          const inspect = () => {
            if (!requestId) return;
            const text = textOf(latestAnswer());
            if (!text || text === baseline || text === lastText) return;
            lastText = text;
            post("writing", "", requestId);
            clearTimeout(stableTimer);
            stableTimer = setTimeout(() => {
              const finalText = textOf(latestAnswer());
              if (requestId && finalText && finalText === lastText &&
                  finalText !== baseline && !isGenerating()) {
                const completedId = requestId;
                requestId = "";
                post("complete", finalText, completedId);
              }
            }, 1800);
          };
          if (document.documentElement) {
            new MutationObserver(inspect).observe(document.documentElement, {
              subtree: true, childList: true, characterData: true, attributes: true
            });
          }
          setInterval(inspect, 700);
          post("ready", "");
        })();
    """.trimIndent()

    fun send(config: String, text: String, requestId: String): String {
        val value = org.json.JSONObject.quote(text)
        val token = org.json.JSONObject.quote(requestId)
        return """
          (() => {
            const c = $config, value = $value, requestId = $token;
            const post = (type, text) => {
              try {
                if (window.BnmRoom) BnmRoom.postMessage(JSON.stringify({
                  type, text: text || "", requestId
                }));
              } catch (_) {}
            };
            const find = selectors => {
              for (const selector of selectors || []) {
                try {
                  const node = document.querySelector(selector);
                  if (node) return node;
                } catch (_) {}
              }
              return null;
            };
            const input = find(c.input) ||
              document.querySelector('[contenteditable="true"],textarea,[role="textbox"]');
            if (!input || typeof window.__bnmRoomArm !== "function") {
              post("error", "مربع الكتابة أو مراقب الرد غير جاهز");
              return;
            }
            window.__bnmRoomArm(requestId);
            input.focus();
            if (input.isContentEditable) {
              document.execCommand("selectAll", false, null);
              const inserted = document.execCommand("insertText", false, value);
              if (!inserted || (input.innerText || "").trim() !== value.trim()) {
                input.textContent = value;
                input.dispatchEvent(new InputEvent("input", {
                  bubbles: true, inputType: "insertText", data: value
                }));
              }
            } else if (input.tagName === "TEXTAREA" || input.tagName === "INPUT") {
              const prototype = input.tagName === "TEXTAREA" ?
                HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
              const setter = Object.getOwnPropertyDescriptor(prototype, "value")?.set;
              if (setter) setter.call(input, value);
              else input.value = value;
            } else {
              input.textContent = value;
            }
            input.dispatchEvent(new InputEvent("input", {
              bubbles: true, inputType: "insertText", data: value
            }));
            input.dispatchEvent(new Event("change", { bubbles: true }));
            setTimeout(() => {
              const button = find(c.send) ||
                [...document.querySelectorAll("button")].find(node =>
                  /send|submit|إرسال/i.test(
                    (node.getAttribute("aria-label") || "") + " " + (node.innerText || "")
                  )
                );
              if (!button || button.disabled) {
                post("error", "زر الإرسال غير متاح");
                return;
              }
              button.click();
              post("sent", "");
            }, 350);
          })();
        """.trimIndent()
    }
}

package com.shadowx.airoom

/** Gemini-only page bridge with cycle-scoped response reading. */
object ConnectorScript {
    fun observer(config: String): String = """
        (() => {
          const c = $config;
          const post = (type, text, requestId) => {
            try {
              if (window.GeminiRoom) GeminiRoom.postMessage(JSON.stringify({
                type, text: text || "", requestId: requestId || ""
              }));
            } catch (_) {}
          };
          if (window.__geminiRoomObserverInstalled) {
            post("ready", "");
            return;
          }
          window.__geminiRoomObserverInstalled = true;

          let requestId = "";
          let baseline = new Map();
          let lastText = "";
          let stableTimer = 0;

          const nodesFor = selectors => {
            const found = [];
            for (const selector of selectors || []) {
              try { found.push(...document.querySelectorAll(selector)); } catch (_) {}
            }
            return [...new Set(found)].filter(node => node && node.isConnected);
          };
          const responseNodes = () => {
            const specific = nodesFor(["model-response-text"]);
            return specific.length ? specific : nodesFor(["message-content"]);
          };
          const textOf = node => node
            ? (node.innerText || node.textContent || "")
                .split(String.fromCharCode(160)).join(" ").trim()
            : "";
          const latestFreshAnswer = () => {
            const nodes = responseNodes();
            for (let i = nodes.length - 1; i >= 0; i--) {
              const node = nodes[i], text = textOf(node);
              if (!text) continue;
              if (!baseline.has(node)) return { node, text };
              const oldText = baseline.get(node) || "";
              if (text !== oldText) {
                const freshText = oldText && text.startsWith(oldText)
                  ? text.slice(oldText.length).trim() : text;
                if (freshText) return { node, text: freshText };
              }
            }
            return null;
          };
          const isGenerating = () => nodesFor(c.stop).some(node => {
            const style = getComputedStyle(node);
            return style.display !== "none" && style.visibility !== "hidden" &&
              node.getClientRects().length > 0 && !node.disabled;
          });

          window.__geminiRoomArm = id => {
            requestId = id || "";
            baseline = new Map(responseNodes().map(node => [node, textOf(node)]));
            lastText = "";
            clearTimeout(stableTimer);
          };
          const inspect = () => {
            if (!requestId) return;
            const fresh = latestFreshAnswer();
            if (!fresh || !fresh.text || fresh.text === lastText) return;
            lastText = fresh.text;
            post("writing", "", requestId);
            clearTimeout(stableTimer);
            stableTimer = setTimeout(() => {
              const current = latestFreshAnswer();
              const finalText = current ? current.text : "";
              if (requestId && finalText && finalText === lastText && !isGenerating()) {
                const completedId = requestId;
                requestId = "";
                post("complete", finalText, completedId);
              }
            }, 2200);
          };
          if (document.documentElement) {
            new MutationObserver(inspect).observe(document.documentElement, {
              subtree: true, childList: true, characterData: true, attributes: true
            });
          }
          setInterval(inspect, 650);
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
                if (window.GeminiRoom) GeminiRoom.postMessage(JSON.stringify({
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
            let input = find(c.input);
            if (input && !input.isContentEditable && input.querySelector) {
              input = input.querySelector(".ql-editor,[contenteditable='true'],[role='textbox']") || input;
            }
            if (!input || !(input.isContentEditable ||
                input.matches(".ql-editor,[contenteditable='true'],textarea,input,[role='textbox']"))) {
              post("not-ready", "");
              return;
            }
            const sendButton = find(c.send);
            if (!sendButton || sendButton.disabled ||
                typeof window.__geminiRoomArm !== "function") {
              post("not-ready", "");
              return;
            }
            window.__geminiRoomArm(requestId);
            input.focus();
            try { input.scrollIntoView({ block: "center", behavior: "auto" }); } catch (_) {}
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
              const prototype = input.tagName === "TEXTAREA"
                ? HTMLTextAreaElement.prototype : HTMLInputElement.prototype;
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
              const button = find(c.send);
              if (!button || button.disabled) {
                post("not-ready", "");
                return;
              }
              button.click();
              post("sent", "");
            }, 250);
          })();
        """.trimIndent()
    }
}

package com.shadowx.mushaf;

import android.app.Activity;
import android.content.Intent;
import android.graphics.Color;
import android.net.Uri;
import android.os.Bundle;
import android.security.keystore.KeyGenParameterSpec;
import android.security.keystore.KeyProperties;
import android.util.Base64;
import android.view.Gravity;
import android.view.View;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.TextView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.io.BufferedReader;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.OutputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.security.KeyStore;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.util.Iterator;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import javax.crypto.Cipher;
import javax.crypto.KeyGenerator;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;

public class PallyActivity extends Activity {
    private static final String MCP_URL = "https://agent.pally.com/mcp";
    private static final String AUTH_METADATA_URL = "https://agent.pally.com/.well-known/oauth-authorization-server";
    private static final String RESOURCE = "https://agent.pally.com/mcp";
    private static final String REDIRECT_URI = "bayerl://pally/callback";
    private static final String PREFS = "bayerl_pally_secure";
    private static final String SECRET_KEY = "pally_state";
    private static final String KEY_ALIAS = "BayerlPallyOAuthKey";
    private static final String PROTOCOL_VERSION = "2025-03-26";

    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private TextView statusView;
    private TextView transcript;
    private ScrollView transcriptScroll;
    private EditText messageInput;
    private Button connectButton;
    private Button sendButton;
    private Button checkButton;
    private JSONArray tools = new JSONArray();
    private String sessionId;
    private String mcpProtocolVersion = PROTOCOL_VERSION;
    private String lastHandle;
    private int rpcId = 1;

    @Override
    protected void onCreate(Bundle savedInstanceState) {
        super.onCreate(savedInstanceState);
        buildUi();
        JSONObject saved = readSecrets();
        if (!saved.optString("access_token", "").isEmpty()) {
            setStatus("يوجد اتصال محفوظ. جارٍ التحقق...");
            appendLine("النظام", "جارٍ إعادة فتح اتصال Pally المحفوظ على هذا الجهاز.");
            worker.execute(() -> {
                try {
                    ensureAccessToken(saved);
                    initializeMcp();
                    loadTools();
                    runOnUiThread(() -> setStatus("متصل بـ Pally"));
                } catch (Exception e) {
                    runOnUiThread(() -> {
                        setStatus("الاتصال يحتاج إلى إعادة تفويض");
                        appendLine("النظام", safeMessage(e));
                    });
                }
            });
        } else {
            setStatus("غير متصل");
            appendLine("بايرل", "اربط حساب Pally أولاً. ستنتقل إلى صفحة التفويض الرسمية، ثم تعود إلى هنا.");
        }
        handleOAuthRedirect(getIntent() == null ? null : getIntent().getData());
    }

    private void buildUi() {
        LinearLayout root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(16), dp(18), dp(16), dp(14));
        root.setBackgroundColor(Color.rgb(0, 0, 0));

        TextView title = new TextView(this);
        title.setText("Pally داخل بايرل");
        title.setTextColor(Color.WHITE);
        title.setTextSize(24);
        title.setGravity(Gravity.CENTER);
        title.setTypeface(null, 1);
        root.addView(title, new LinearLayout.LayoutParams(-1, dp(48)));

        statusView = new TextView(this);
        statusView.setTextColor(Color.LTGRAY);
        statusView.setTextSize(13);
        statusView.setGravity(Gravity.CENTER);
        root.addView(statusView, new LinearLayout.LayoutParams(-1, dp(34)));

        LinearLayout actions = new LinearLayout(this);
        actions.setOrientation(LinearLayout.HORIZONTAL);
        actions.setGravity(Gravity.CENTER);
        connectButton = makeButton("ربط Pally");
        connectButton.setOnClickListener(v -> beginOAuth());
        actions.addView(connectButton, new LinearLayout.LayoutParams(0, dp(46), 1f));

        Button disconnect = makeButton("مسح الاتصال");
        disconnect.setOnClickListener(v -> clearConnection());
        LinearLayout.LayoutParams disconnectLp = new LinearLayout.LayoutParams(0, dp(46), 1f);
        disconnectLp.setMargins(dp(8), 0, 0, 0);
        actions.addView(disconnect, disconnectLp);
        root.addView(actions);

        transcriptScroll = new ScrollView(this);
        transcript = new TextView(this);
        transcript.setTextColor(Color.rgb(235, 235, 235));
        transcript.setTextSize(15);
        transcript.setGravity(Gravity.RIGHT);
        transcript.setTextIsSelectable(true);
        transcript.setPadding(dp(12), dp(12), dp(12), dp(12));
        transcriptScroll.addView(transcript);
        LinearLayout.LayoutParams scrollLp = new LinearLayout.LayoutParams(-1, 0, 1f);
        scrollLp.setMargins(0, dp(12), 0, dp(12));
        transcriptScroll.setBackgroundColor(Color.rgb(16, 16, 16));
        root.addView(transcriptScroll, scrollLp);

        checkButton = makeButton("استلام رد Pally");
        checkButton.setVisibility(View.GONE);
        checkButton.setOnClickListener(v -> checkPallyReply());
        root.addView(checkButton, new LinearLayout.LayoutParams(-1, dp(44)));

        LinearLayout composer = new LinearLayout(this);
        composer.setOrientation(LinearLayout.HORIZONTAL);
        messageInput = new EditText(this);
        messageInput.setTextColor(Color.WHITE);
        messageInput.setHintTextColor(Color.GRAY);
        messageInput.setHint("اكتب رسالة إلى Pally...");
        messageInput.setTextSize(15);
        messageInput.setMinLines(1);
        messageInput.setMaxLines(4);
        messageInput.setGravity(Gravity.RIGHT | Gravity.CENTER_VERTICAL);
        messageInput.setInputType( android.text.InputType.TYPE_CLASS_TEXT
                | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE);
        messageInput.setBackgroundColor(Color.rgb(25, 25, 25));
        composer.addView(messageInput, new LinearLayout.LayoutParams(0, dp(54), 1f));

        sendButton = makeButton("إرسال");
        sendButton.setOnClickListener(v -> sendMessage());
        LinearLayout.LayoutParams sendLp = new LinearLayout.LayoutParams(dp(82), dp(54));
        sendLp.setMargins(dp(8), 0, 0, 0);
        composer.addView(sendButton, sendLp);
        LinearLayout.LayoutParams composerLp = new LinearLayout.LayoutParams(-1, dp(54));
        composerLp.setMargins(0, dp(10), 0, 0);
        root.addView(composer, composerLp);

        TextView note = new TextView(this);
        note.setText("الاتصال مشفّر على الجهاز. لا تدخل كلمة مرورك هنا. إذا ظهر رمز تحقق يبدأ بـ PALLY-، أرسله في محادثتك مع Pally خلال 10 دقائق ثم ارجع إلى بايرل.");
        note.setTextColor(Color.GRAY);
        note.setTextSize(11);
        note.setGravity(Gravity.CENTER);
        note.setPadding(dp(4), dp(8), dp(4), 0);
        root.addView(note);

        setContentView(root);
    }

    private Button makeButton(String label) {
        Button b = new Button(this);
        b.setText(label);
        b.setTextColor(Color.BLACK);
        b.setTextSize(13);
        b.setAllCaps(false);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(225, 225, 225)));
        return b;
    }

    private int dp(int value) {
        return (int) (value * getResources().getDisplayMetrics().density + 0.5f);
    }

    private void setStatus(String value) {
        runOnUiThread(() -> statusView.setText(value));
    }

    private void appendLine(String who, String text) {
        runOnUiThread(() -> {
            if (transcript == null) return;
            if (transcript.length() > 18000) transcript.setText("");
            transcript.append(who + ":\n" + text + "\n\n");
            transcriptScroll.post(() -> transcriptScroll.fullScroll(View.FOCUS_DOWN));
        });
    }

    private void beginOAuth() {
        connectButton.setEnabled(false);
        setStatus("جارٍ تجهيز الاتصال الآمن...");
        worker.execute(() -> {
            try {
                JSONObject secret = readSecrets();
                JSONObject meta = httpJson("GET", AUTH_METADATA_URL, null, null, null);
                String issuer = meta.optString("issuer", "https://agent.pally.com");
                String registrationEndpoint = meta.optString("registration_endpoint", "");
                String authorizationEndpoint = meta.optString("authorization_endpoint", "");
                String tokenEndpoint = meta.optString("token_endpoint", "");
                if (!isHttps(registrationEndpoint) || !isHttps(authorizationEndpoint) || !isHttps(tokenEndpoint)) {
                    throw new Exception("تعذر العثور على نقاط OAuth الرسمية المطلوبة من خادم Pally.");
                }

                String clientId = secret.optString("client_id", "");
                if (clientId.isEmpty()) {
                    JSONObject registration = new JSONObject();
                    registration.put("client_name", "Bayerl Android");
                    registration.put("application_type", "native");
                    registration.put("redirect_uris", new JSONArray().put(REDIRECT_URI));
                    registration.put("grant_types", new JSONArray().put("authorization_code").put("refresh_token"));
                    registration.put("response_types", new JSONArray().put("code"));
                    registration.put("token_endpoint_auth_method", "none");
                    JSONObject registered = httpJson("POST", registrationEndpoint, registration, null, null);
                    clientId = registered.optString("client_id", "");
                    if (clientId.isEmpty()) throw new Exception("لم يُرجع Pally معرّف تطبيق OAuth.");
                }

                String verifier = randomUrlSafe(48);
                String state = randomUrlSafe(32);
                String challenge = base64Url(MessageDigest.getInstance("SHA-256")
                        .digest(verifier.getBytes(StandardCharsets.US_ASCII)));
                secret.put("client_id", clientId);
                secret.put("issuer", issuer);
                secret.put("authorization_endpoint", authorizationEndpoint);
                secret.put("token_endpoint", tokenEndpoint);
                secret.put("code_verifier", verifier);
                secret.put("oauth_state", state);
                secret.put("access_token", secret.optString("access_token", ""));
                writeSecrets(secret);

                Uri authUri = Uri.parse(authorizationEndpoint).buildUpon()
                        .appendQueryParameter("response_type", "code")
                        .appendQueryParameter("client_id", clientId)
                        .appendQueryParameter("redirect_uri", REDIRECT_URI)
                        .appendQueryParameter("code_challenge", challenge)
                        .appendQueryParameter("code_challenge_method", "S256")
                        .appendQueryParameter("state", state)
                        .appendQueryParameter("resource", RESOURCE)
                        .build();

                runOnUiThread(() -> {
                    connectButton.setEnabled(true);
                    setStatus("أكمل التفويض في صفحة Pally");
                    appendLine("بايرل", "افتح صفحة Pally الرسمية وسجّل الدخول ووافق على الربط. إذا ظهر رمز قصير مثل PALLY-XXXXXX، أرسله في محادثتك المعتادة مع Pally خلال 10 دقائق لإكمال الموافقة. ثم ارجع إلى بايرل.");
                    try {
                        startActivity(new Intent(Intent.ACTION_VIEW, authUri));
                    } catch (Exception e) {
                        appendLine("خطأ", "تعذر فتح صفحة التفويض.");
                    }
                });
            } catch (Exception e) {
                runOnUiThread(() -> {
                    connectButton.setEnabled(true);
                    setStatus("تعذر بدء الربط");
                    appendLine("خطأ", safeMessage(e));
                });
            }
        });
    }

    private void handleOAuthRedirect(Uri uri) {
        if (uri == null || !"bayerl".equalsIgnoreCase(uri.getScheme())
                || !"pally".equalsIgnoreCase(uri.getHost())
                || uri.getPath() == null || !uri.getPath().startsWith("/callback")) return;

        String error = uri.getQueryParameter("error");
        if (error != null) {
            appendLine("Pally", "لم يكتمل التفويض: " + error);
            setStatus("لم يكتمل التفويض");
            return;
        }
        String code = uri.getQueryParameter("code");
        String returnedState = uri.getQueryParameter("state");
        JSONObject secret = readSecrets();
        String expectedState = secret.optString("oauth_state", "");
        if (code == null || code.isEmpty() || expectedState.isEmpty() || !expectedState.equals(returnedState)) {
            appendLine("خطأ", "تعذر التحقق من استجابة OAuth. أعد محاولة الربط من داخل بايرل.");
            setStatus("تعذر التحقق من التفويض");
            return;
        }
        String returnedIssuer = uri.getQueryParameter("iss");
        String expectedIssuer = secret.optString("issuer", "");
        if (returnedIssuer != null && !expectedIssuer.isEmpty() && !expectedIssuer.equals(returnedIssuer)) {
            appendLine("خطأ", "خادم التفويض الذي أعاد النتيجة لا يطابق خادم Pally.");
            setStatus("تم رفض الاستجابة");
            return;
        }

        appendLine("بايرل", "وصل رد التفويض. جارٍ إكمال تسجيل الدخول مع Pally...");
        setStatus("جارٍ إكمال الربط...");
        worker.execute(() -> {
            try {
                secret.put("authorization_code", code);
                tokenExchange(secret, "authorization_code");
                secret.remove("oauth_state");
                secret.remove("code_verifier");
                secret.remove("authorization_code");
                writeSecrets(secret);
                initializeMcp();
                loadTools();
                setStatus("متصل بـ Pally");
                appendLine("بايرل", "اكتمل تفويض OAuth واتصل التطبيق بخادم Pally. إذا عرضت صفحة التفويض رمز PALLY-XXXXXX، تأكد من إرساله في محادثتك مع Pally لإتمام التحقق.");
            } catch (Exception e) {
                setStatus("فشل إكمال الربط");
                appendLine("خطأ", safeMessage(e));
            }
        });
    }

    private void tokenExchange(JSONObject secret, String grantType) throws Exception {
        String endpoint = secret.optString("token_endpoint", "");
        StringBuilder form = new StringBuilder();
        addForm(form, "grant_type", grantType);
        addForm(form, "client_id", secret.optString("client_id", ""));
        addForm(form, "resource", RESOURCE);
        if ("authorization_code".equals(grantType)) {
            addForm(form, "code", secret.optString("authorization_code", ""));
            addForm(form, "redirect_uri", REDIRECT_URI);
            addForm(form, "code_verifier", secret.optString("code_verifier", ""));
        } else {
            addForm(form, "refresh_token", secret.optString("refresh_token", ""));
        }
        JSONObject token = httpForm(endpoint, form.toString());
        String access = token.optString("access_token", "");
        if (access.isEmpty()) throw new Exception("لم يُرجع خادم Pally رمز وصول.");
        secret.put("access_token", access);
        String refresh = token.optString("refresh_token", "");
        if (!refresh.isEmpty()) secret.put("refresh_token", refresh);
        long expiresIn = token.optLong("expires_in", 3600);
        secret.put("expires_at", System.currentTimeMillis() + Math.max(60, expiresIn) * 1000L);
        writeSecrets(secret);
    }

    private void ensureAccessToken(JSONObject secret) throws Exception {
        String access = secret.optString("access_token", "");
        if (access.isEmpty()) throw new Exception("لا يوجد اتصال محفوظ. اضغط ربط Pally.");
        long expires = secret.optLong("expires_at", 0);
        if (expires > 0 && expires < System.currentTimeMillis() + 60000) {
            if (secret.optString("refresh_token", "").isEmpty()) {
                throw new Exception("انتهت صلاحية الاتصال. أعد ربط Pally.");
            }
            tokenExchange(secret, "refresh_token");
        }
    }

    private void initializeMcp() throws Exception {
        sessionId = null;
        JSONObject params = new JSONObject();
        params.put("protocolVersion", PROTOCOL_VERSION);
        params.put("capabilities", new JSONObject());
        params.put("clientInfo", new JSONObject().put("name", "Bayerl Android").put("version", "2.13.0"));
        JSONObject response = mcpRequest("initialize", params, true);
        JSONObject result = response.optJSONObject("result");
        if (result == null) throw new Exception("لم يكتمل بدء جلسة MCP مع Pally: " + response);
        String serverVersion = result.optString("protocolVersion", PROTOCOL_VERSION);
        mcpProtocolVersion = serverVersion;
        JSONObject initialized = new JSONObject();
        mcpNotification("notifications/initialized", initialized, serverVersion);
    }

    private void loadTools() throws Exception {
        JSONObject response = mcpRequest("tools/list", new JSONObject(), false);
        JSONObject result = response.optJSONObject("result");
        if (result == null) throw new Exception("لم أستطع قراءة أدوات Pally: " + response);
        tools = result.optJSONArray("tools");
        if (tools == null) tools = new JSONArray();
        boolean hasMessage = findTool("message_pally") != null;
        boolean hasCheck = findTool("check_pally") != null;
        if (!hasMessage) throw new Exception("اتصل خادم Pally، لكن أداة message_pally غير موجودة في قائمة الأدوات.");
        appendLine("النظام", "أدوات Pally جاهزة: message_pally" + (hasCheck ? " و check_pally." : "."));
    }

    private JSONObject mcpRequest(String method, JSONObject params, boolean isInitialize) throws Exception {
        JSONObject req = new JSONObject();
        req.put("jsonrpc", "2.0");
        req.put("id", rpcId++);
        req.put("method", method);
        req.put("params", params == null ? new JSONObject() : params);
        return postMcp(req, isInitialize);
    }

    private void mcpNotification(String method, JSONObject params, String protocolVersion) throws Exception {
        JSONObject req = new JSONObject();
        req.put("jsonrpc", "2.0");
        req.put("method", method);
        if (params != null && params.length() > 0) req.put("params", params);
        postMcp(req, false, protocolVersion);
    }

    private JSONObject postMcp(JSONObject request, boolean isInitialize) throws Exception {
        return postMcp(request, isInitialize, PROTOCOL_VERSION);
    }

    private JSONObject postMcp(JSONObject request, boolean isInitialize, String protocolVersion) throws Exception {
        JSONObject secret = readSecrets();
        ensureAccessToken(secret);
        java.util.HashMap<String, String> headers = new java.util.HashMap<>();
        headers.put("Authorization", "Bearer " + secret.optString("access_token", ""));
        headers.put("Accept", "application/json, text/event-stream");
        if (!isInitialize) {
            headers.put("MCP-Protocol-Version", protocolVersion == null ? mcpProtocolVersion : protocolVersion);
            if (sessionId != null && !sessionId.isEmpty()) headers.put("Mcp-Session-Id", sessionId);
        }
        HttpResult result = http("POST", MCP_URL, request.toString(), "application/json", headers);
        if (result.sessionId != null && !result.sessionId.isEmpty()) sessionId = result.sessionId;
        if (result.status < 200 || result.status >= 300) {
            throw new Exception("رد خادم Pally HTTP " + result.status + ": " + trim(result.body, 900));
        }
        if (request.has("id")) {
            JSONObject response = parseMcpResponse(result.body, result.contentType);
            if (response.has("error")) throw new Exception("خطأ MCP: " + response.optJSONObject("error"));
            return response;
        }
        return new JSONObject();
    }

    private JSONObject parseMcpResponse(String body, String contentType) throws Exception {
        if (body == null || body.trim().isEmpty()) throw new Exception("أعاد خادم Pally استجابة فارغة.");
        String trimmed = body.trim();
        if (trimmed.startsWith("{")) return new JSONObject(trimmed);
        if (contentType != null && contentType.toLowerCase().contains("text/event-stream")) {
            String lastJson = null;
            StringBuilder data = new StringBuilder();
            for (String line : body.split("\\r?\\n")) {
                if (line.startsWith("data:")) {
                    if (data.length() > 0) data.append("\n");
                    data.append(line.substring(5).trim());
                } else if (line.isEmpty() && data.length() > 0) {
                    String item = data.toString().trim();
                    if (item.startsWith("{")) lastJson = item;
                    data.setLength(0);
                }
            }
            if (data.length() > 0 && data.toString().trim().startsWith("{")) lastJson = data.toString().trim();
            if (lastJson != null) return new JSONObject(lastJson);
        }
        throw new Exception("صيغة رد MCP غير معروفة: " + trim(body, 700));
    }

    private void sendMessage() {
        String message = messageInput.getText().toString().trim();
        if (message.isEmpty()) return;
        messageInput.setText("");
        sendButton.setEnabled(false);
        appendLine("أنت", message);
        setStatus("جارٍ إرسال الرسالة إلى Pally...");
        worker.execute(() -> {
            try {
                JSONObject tool = findTool("message_pally");
                if (tool == null) {
                    initializeMcp();
                    loadTools();
                    tool = findTool("message_pally");
                }
                JSONObject args = buildArguments(tool, message, false);
                JSONObject params = new JSONObject().put("name", "message_pally").put("arguments", args);
                JSONObject response = mcpRequest("tools/call", params, false);
                JSONObject result = response.optJSONObject("result");
                if (result == null) throw new Exception("استجابة Pally لا تحتوي على نتيجة.");
                if (result.optBoolean("isError", false)) throw new Exception(extractText(result));
                String output = extractText(result);
                if (output.isEmpty()) output = result.toString();
                String handle = extractHandle(result);
                if (!handle.isEmpty()) {
                    lastHandle = handle;
                    runOnUiThread(() -> checkButton.setVisibility(View.VISIBLE));
                }
                appendLine("Pally", output);
                setStatus("متصل بـ Pally");
            } catch (Exception e) {
                appendLine("خطأ", safeMessage(e));
                setStatus("تعذر إرسال الرسالة");
            } finally {
                runOnUiThread(() -> sendButton.setEnabled(true));
            }
        });
    }

    private void checkPallyReply() {
        if (lastHandle == null || lastHandle.isEmpty()) return;
        checkButton.setEnabled(false);
        setStatus("جارٍ جلب رد Pally...");
        worker.execute(() -> {
            try {
                JSONObject tool = findTool("check_pally");
                if (tool == null) throw new Exception("أداة check_pally غير متاحة.");
                JSONObject args = buildArguments(tool, lastHandle, true);
                JSONObject params = new JSONObject().put("name", "check_pally").put("arguments", args);
                JSONObject response = mcpRequest("tools/call", params, false);
                JSONObject result = response.optJSONObject("result");
                if (result == null) throw new Exception("لم يصل رد من Pally.");
                String output = extractText(result);
                if (output.isEmpty()) output = result.toString();
                appendLine("Pally", output);
                String nextHandle = extractHandle(result);
                if (nextHandle.isEmpty()) {
                    lastHandle = null;
                    runOnUiThread(() -> checkButton.setVisibility(View.GONE));
                } else {
                    lastHandle = nextHandle;
                }
                setStatus("متصل بـ Pally");
            } catch (Exception e) {
                appendLine("خطأ", safeMessage(e));
                setStatus("تعذر جلب الرد");
            } finally {
                runOnUiThread(() -> checkButton.setEnabled(true));
            }
        });
    }

    private JSONObject buildArguments(JSONObject tool, String value, boolean handle) throws Exception {
        JSONObject schema = tool.optJSONObject("inputSchema");
        JSONObject properties = schema == null ? null : schema.optJSONObject("properties");
        JSONArray required = schema == null ? null : schema.optJSONArray("required");
        String chosen = null;
        if (properties != null) {
            String[] preferred = handle
                    ? new String[]{"handle", "task_id", "job_id", "id", "request_id"}
                    : new String[]{"message", "text", "prompt", "request", "content", "body", "input"};
            for (String key : preferred) {
                if (properties.has(key)) { chosen = key; break; }
            }
            if (chosen == null && required != null && required.length() > 0) chosen = required.optString(0, null);
            if (chosen == null && properties.length() == 1) chosen = properties.keys().next();
        }
        if (chosen == null || chosen.isEmpty()) {
            throw new Exception("تعذر تحديد حقل الرسالة في تعريف أداة " + tool.optString("name") + ".");
        }
        return new JSONObject().put(chosen, value);
    }

    private JSONObject findTool(String name) {
        for (int i = 0; i < tools.length(); i++) {
            JSONObject item = tools.optJSONObject(i);
            if (item != null && name.equals(item.optString("name"))) return item;
        }
        return null;
    }

    private String extractText(JSONObject result) {
        StringBuilder out = new StringBuilder();
        JSONArray content = result.optJSONArray("content");
        if (content != null) {
            for (int i = 0; i < content.length(); i++) {
                JSONObject part = content.optJSONObject(i);
                if (part == null) continue;
                String type = part.optString("type", "");
                if ("text".equals(type) || part.has("text")) {
                    String text = part.optString("text", "");
                    if (!text.isEmpty()) {
                        if (out.length() > 0) out.append("\n");
                        out.append(text);
                    }
                }
            }
        }
        JSONObject structured = result.optJSONObject("structuredContent");
        if (out.length() == 0 && structured != null) return structured.toString();
        return out.toString();
    }

    private String extractHandle(JSONObject value) {
        String found = findString(value, "handle");
        if (found.isEmpty()) found = findString(value, "job_id");
        if (found.isEmpty()) found = findString(value, "task_id");
        if (!found.isEmpty()) return found;
        String text = extractText(value);
        try {
            JSONObject parsed = new JSONObject(text);
            found = findString(parsed, "handle");
            if (found.isEmpty()) found = findString(parsed, "job_id");
            if (found.isEmpty()) found = findString(parsed, "task_id");
        } catch (Exception ignored) { }
        return found;
    }

    private String findString(JSONObject obj, String key) {
        if (obj == null) return "";
        String direct = obj.optString(key, "");
        if (!direct.isEmpty() && !"null".equals(direct)) return direct;
        Iterator<String> keys = obj.keys();
        while (keys.hasNext()) {
            String k = keys.next();
            Object child = obj.opt(k);
            if (child instanceof JSONObject) {
                String v = findString((JSONObject) child, key);
                if (!v.isEmpty()) return v;
            } else if (child instanceof JSONArray) {
                JSONArray arr = (JSONArray) child;
                for (int i = 0; i < arr.length(); i++) {
                    JSONObject nested = arr.optJSONObject(i);
                    String v = findString(nested, key);
                    if (!v.isEmpty()) return v;
                }
            }
        }
        return "";
    }

    private JSONObject httpJson(String method, String url, JSONObject body,
                                java.util.Map<String, String> headers, String contentType) throws Exception {
        String raw = http(method, url, body == null ? null : body.toString(), contentType, headers).body;
        return new JSONObject(raw);
    }

    private JSONObject httpForm(String url, String form) throws Exception {
        java.util.HashMap<String, String> headers = new java.util.HashMap<>();
        headers.put("Accept", "application/json");
        String raw = http("POST", url, form, "application/x-www-form-urlencoded", headers).body;
        return new JSONObject(raw);
    }

    private HttpResult http(String method, String address, String body, String contentType,
                            java.util.Map<String, String> headers) throws Exception {
        HttpURLConnection connection = (HttpURLConnection) new URL(address).openConnection();
        connection.setRequestMethod(method);
        connection.setConnectTimeout(25000);
        connection.setReadTimeout(90000);
        connection.setInstanceFollowRedirects(false);
        connection.setRequestProperty("User-Agent", "Bayerl-Android/2.13.0");
        if (headers != null) {
            for (String key : headers.keySet()) connection.setRequestProperty(key, headers.get(key));
        }
        if (contentType != null) connection.setRequestProperty("Content-Type", contentType);
        if (body != null) {
            connection.setDoOutput(true);
            byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
            connection.setFixedLengthStreamingMode(bytes.length);
            OutputStream output = connection.getOutputStream();
            output.write(bytes);
            output.flush();
            output.close();
        }
        int status = connection.getResponseCode();
        InputStream stream = status >= 400 ? connection.getErrorStream() : connection.getInputStream();
        String response = readStream(stream);
        HttpResult result = new HttpResult();
        result.status = status;
        result.body = response;
        result.contentType = connection.getContentType();
        result.sessionId = connection.getHeaderField("Mcp-Session-Id");
        connection.disconnect();
        if (status < 200 || status >= 300) {
            throw new Exception("HTTP " + status + ": " + trim(response, 1000));
        }
        return result;
    }

    private String readStream(InputStream stream) throws Exception {
        if (stream == null) return "";
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        byte[] buffer = new byte[4096];
        int count;
        while ((count = stream.read(buffer)) != -1) out.write(buffer, 0, count);
        return new String(out.toByteArray(), StandardCharsets.UTF_8);
    }

    private void addForm(StringBuilder form, String key, String value) throws Exception {
        if (form.length() > 0) form.append("&");
        form.append(URLEncoder.encode(key, "UTF-8")).append("=")
                .append(URLEncoder.encode(value == null ? "" : value, "UTF-8"));
    }

    private String randomUrlSafe(int size) {
        byte[] bytes = new byte[size];
        new SecureRandom().nextBytes(bytes);
        return base64Url(bytes);
    }

    private String base64Url(byte[] bytes) {
        return Base64.encodeToString(bytes, Base64.URL_SAFE | Base64.NO_WRAP | Base64.NO_PADDING);
    }

    private boolean isHttps(String value) {
        return value != null && value.startsWith("https://");
    }

    private String trim(String value, int max) {
        if (value == null) return "";
        return value.length() <= max ? value : value.substring(0, max) + "...";
    }

    private String safeMessage(Exception e) {
        String message = e == null ? null : e.getMessage();
        if (message == null || message.trim().isEmpty()) return "حدث خطأ غير معروف أثناء الاتصال بـ Pally.";
        return trim(message, 1200);
    }

    private void clearConnection() {
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(SECRET_KEY).apply();
        sessionId = null;
        lastHandle = null;
        tools = new JSONArray();
        checkButton.setVisibility(View.GONE);
        setStatus("تم مسح بيانات الاتصال من هذا الجهاز");
        appendLine("النظام", "حُذفت رموز الاتصال المحفوظة محلياً. لإبطال الربط من جهة Pally، احذف الموصل من إعدادات Pally إن كان متاحاً.");
    }

    private JSONObject readSecrets() {
        String saved = getSharedPreferences(PREFS, MODE_PRIVATE).getString(SECRET_KEY, "");
        if (saved.isEmpty()) return new JSONObject();
        try {
            String[] parts = saved.split(":", 2);
            byte[] iv = Base64.decode(parts[0], Base64.NO_WRAP);
            byte[] encrypted = Base64.decode(parts[1], Base64.NO_WRAP);
            Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
            cipher.init(Cipher.DECRYPT_MODE, getSecretKey(), new GCMParameterSpec(128, iv));
            return new JSONObject(new String(cipher.doFinal(encrypted), StandardCharsets.UTF_8));
        } catch (Exception e) {
            getSharedPreferences(PREFS, MODE_PRIVATE).edit().remove(SECRET_KEY).apply();
            return new JSONObject();
        }
    }

    private void writeSecrets(JSONObject data) throws Exception {
        Cipher cipher = Cipher.getInstance("AES/GCM/NoPadding");
        cipher.init(Cipher.ENCRYPT_MODE, getSecretKey());
        byte[] encrypted = cipher.doFinal(data.toString().getBytes(StandardCharsets.UTF_8));
        String value = Base64.encodeToString(cipher.getIV(), Base64.NO_WRAP) + ":"
                + Base64.encodeToString(encrypted, Base64.NO_WRAP);
        getSharedPreferences(PREFS, MODE_PRIVATE).edit().putString(SECRET_KEY, value).apply();
    }

    private SecretKey getSecretKey() throws Exception {
        KeyStore keyStore = KeyStore.getInstance("AndroidKeyStore");
        keyStore.load(null);
        java.security.Key key = keyStore.getKey(KEY_ALIAS, null);
        if (key instanceof SecretKey) return (SecretKey) key;
        KeyGenerator generator = KeyGenerator.getInstance(KeyProperties.KEY_ALGORITHM_AES, "AndroidKeyStore");
        generator.init(new KeyGenParameterSpec.Builder(KEY_ALIAS,
                KeyProperties.PURPOSE_ENCRYPT | KeyProperties.PURPOSE_DECRYPT)
                .setBlockModes(KeyProperties.BLOCK_MODE_GCM)
                .setEncryptionPaddings(KeyProperties.ENCRYPTION_PADDING_NONE)
                .setRandomizedEncryptionRequired(true)
                .build());
        return generator.generateKey();
    }

    @Override
    protected void onNewIntent(Intent intent) {
        super.onNewIntent(intent);
        setIntent(intent);
        handleOAuthRedirect(intent == null ? null : intent.getData());
    }

    @Override
    protected void onDestroy() {
        worker.shutdownNow();
        super.onDestroy();
    }

    private static class HttpResult {
        int status;
        String body;
        String contentType;
        String sessionId;
    }
}

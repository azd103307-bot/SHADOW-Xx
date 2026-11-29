const corsHeaders = (env) => ({
  "Access-Control-Allow-Origin": env.ALLOWED_ORIGIN || "*",
  "Access-Control-Allow-Methods": "POST, OPTIONS",
  "Access-Control-Allow-Headers": "Content-Type, x-app-password",
  "Vary": "Origin"
});
function json(data, status, env) {
  return new Response(JSON.stringify(data), { status, headers: { ...corsHeaders(env), "Content-Type": "application/json; charset=utf-8", "Cache-Control": "no-store" } });
}
async function callOpenAI(messages, env) {
  const r = await fetch("https://api.openai.com/v1/responses", { method:"POST", headers:{ "Authorization":"Bearer "+env.OPENAI_API_KEY, "Content-Type":"application/json" }, body:JSON.stringify({ model:env.OPENAI_MODEL || "gpt-5.5", input:messages.map(m=>({role:m.role==="assistant"?"assistant":"user",content:m.content})), store:false }) });
  const d=await r.json(); if(!r.ok) throw new Error(d.error?.message || "OpenAI request failed");
  const text=(d.output||[]).flatMap(x=>x.content||[]).filter(x=>x.type==="output_text").map(x=>x.text).join("\n") || d.output_text || "";
  if(!text) throw new Error("OpenAI returned no text"); return text;
}
async function callGemini(messages, env) {
  const model=env.GEMINI_MODEL || "gemini-2.5-flash";
  const contents=messages.map(m=>({role:m.role==="assistant"?"model":"user",parts:[{text:m.content}]}));
  const r=await fetch("https://generativelanguage.googleapis.com/v1beta/models/"+encodeURIComponent(model)+":generateContent?key="+encodeURIComponent(env.GEMINI_API_KEY),{method:"POST",headers:{"Content-Type":"application/json"},body:JSON.stringify({contents})});
  const d=await r.json();if(!r.ok)throw new Error(d.error?.message||"Gemini request failed");
  const text=(d.candidates?.[0]?.content?.parts||[]).map(p=>p.text||"").join("\n");if(!text)throw new Error("Gemini returned no text");return text;
}
async function callClaude(messages, env) {
  const r=await fetch("https://api.anthropic.com/v1/messages",{method:"POST",headers:{"x-api-key":env.ANTHROPIC_API_KEY,"anthropic-version":"2023-06-01","content-type":"application/json"},body:JSON.stringify({model:env.ANTHROPIC_MODEL||"claude-sonnet-4-5",max_tokens:2048,messages:messages.map(m=>({role:m.role==="assistant"?"assistant":"user",content:m.content}))})});
  const d=await r.json();if(!r.ok)throw new Error(d.error?.message||"Claude request failed");
  const text=(d.content||[]).filter(x=>x.type==="text").map(x=>x.text).join("\n");if(!text)throw new Error("Claude returned no text");return text;
}
export default {
 async fetch(request, env) {
  if(request.method==="OPTIONS") return new Response(null,{status:204,headers:corsHeaders(env)});
  const url=new URL(request.url);
  if(url.pathname!=="/api/chat") return json({error:"Not found"},404,env);
  if(request.method!=="POST") return json({error:"Method not allowed"},405,env);
  if(!env.APP_PASSWORD || request.headers.get("x-app-password")!==env.APP_PASSWORD) return json({error:"رمز الوصول غير صحيح أو لم يتم إعداده."},401,env);
  let body;try{body=await request.json()}catch{return json({error:"Invalid JSON"},400,env)}
  const messages=Array.isArray(body.messages)?body.messages.filter(m=>["user","assistant"].includes(m.role)&&typeof m.content==="string").slice(-16):[];
  if(!messages.length || messages[messages.length-1].role!=="user") return json({error:"أرسل رسالة مستخدم صحيحة."},400,env);
  const chosen=body.provider||"auto";
  const providers=chosen==="auto"?["openai","gemini","anthropic"]:[chosen];
  const available={openai:!!env.OPENAI_API_KEY,gemini:!!env.GEMINI_API_KEY,anthropic:!!env.ANTHROPIC_API_KEY};
  const errors=[];
  for(const p of providers){
   if(!available[p]){errors.push(p+": API key missing");continue}
   try{
    const reply=p==="openai"?await callOpenAI(messages,env):p==="gemini"?await callGemini(messages,env):await callClaude(messages,env);
    return json({reply,provider:p},200,env);
   }catch(e){errors.push(p+": "+String(e.message||e).slice(0,240));if(chosen!=="auto")break}
  }
  return json({error:"لم يعمل أي محرك متاح. "+errors.join(" | ")},502,env);
 }
};
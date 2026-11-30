const $=id=>document.getElementById(id);
const defaults={count:0,target:33,step:1,dhikr:'سبحان الله',history:[],started:Date.now(),hidden:false};
let state={...defaults};try{state={...state,...JSON.parse(localStorage.getItem('tasbih-state')||'{}')}}catch{}
function save(){try{localStorage.setItem('tasbih-state',JSON.stringify(state))}catch{}}
function render(){$('count').textContent=Math.max(0,Number(state.count)||0).toLocaleString('ar');$('targetLabel').textContent='الهدف: '+Number(state.target||33).toLocaleString('ar');$('step').textContent='+'+state.step+'⌄';$('dhikr').textContent=state.hidden?'••••••••':state.dhikr;$('toggleScreen').textContent=state.hidden?'◉':'◎'}
function add(n=state.step){state.history.push(state.count);if(state.history.length>100)state.history.shift();state.count=Math.max(0,Number(state.count)||0)+n;if(state.count>=state.target&&state.count-n<state.target){if(navigator.vibrate)navigator.vibrate([80,50,120])}else if(navigator.vibrate)navigator.vibrate(20);save();render()}
$('tap').addEventListener('click',()=>add());$('undo').onclick=()=>{if(state.history.length){state.count=state.history.pop();save();render()}};$('minus').onclick=()=>{state.history.push(state.count);state.count=Math.max(0,state.count-1);save();render()};
$('step').onclick=()=>{$('stepMenu').hidden=!$('stepMenu').hidden};document.querySelectorAll('[data-step]').forEach(b=>b.onclick=()=>{state.step=Number(b.dataset.step);$('stepMenu').hidden=true;save();render()});
$('edit').onclick=()=>{$('dhikrInput').value=state.dhikr;$('editDialog').showModal()};$('saveDhikr').onclick=()=>{const v=$('dhikrInput').value.trim();if(v)state.dhikr=v;save();render()};
$('target').onclick=()=>$('targetDialog').showModal();document.querySelectorAll('[data-target]').forEach(b=>b.onclick=()=>{state.target=Number(b.dataset.target);save();render()});$('saveTarget').onclick=()=>{const v=Number($('customTarget').value);if(Number.isInteger(v)&&v>0&&v<=999999){state.target=v;save();render()}};
$('info').onclick=()=>$('infoDialog').showModal();$('toggleScreen').onclick=()=>{state.hidden=!state.hidden;render()};
function tick(){const d=new Date();$('clock').textContent=d.toLocaleTimeString('ar',{hour:'2-digit',minute:'2-digit',hour12:true})}tick();setInterval(tick,10000);render();
if('serviceWorker'in navigator)addEventListener('load',()=>navigator.serviceWorker.register('./sw.js').catch(()=>{}));
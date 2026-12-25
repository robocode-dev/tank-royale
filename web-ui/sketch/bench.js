// The benchmark page: draws the busiest part of the recorded battle at a fixed size and times every frame.
const SIZES={'1920x1080':[1920,1080],'2560x1440':[2560,1440]},TURNS=30,FAST=1000;
const TESTS=[['Above','top',0],['Side','side',0],['Follow','follow',0],['Above, fastest playback','top',0,FAST],['Above','top',1],['Side','side',1],['Follow','follow',1]];
// Limits from the engine analysis: a low-end laptop at 1920x1080 without shadows, a desktop at 2560x1440 with shadows.
const goal=(size,shadows)=>size==='1920x1080'&&!shadows?30:size==='2560x1440'&&shadows?60:0;
export const p95=a=>[...a].sort((x,y)=>x-y)[Math.max(0,Math.ceil(a.length*.95)-1)];
export function browserName(ua=navigator.userAgent){const f=(r,n)=>{const m=ua.match(r);return m&&`${n} ${m[1]}`};
 return f(/Edg\/([\d]+)/,'Edge')||f(/OPR\/([\d]+)/,'Opera')||f(/Firefox\/([\d.]+)/,'Firefox')||f(/Chrome\/([\d]+)/,navigator.brave?'Brave':'Chrome or Chromium')||f(/Version\/([\d.]+).*Safari/,'Safari')||'Unknown browser'}
const system=(ua=navigator.userAgent)=>/Android/.test(ua)?'Android':/iPhone|iPad/.test(ua)?'iOS':/Windows/.test(ua)?'Windows':/Mac OS X/.test(ua)?'macOS':/CrOS/.test(ua)?'ChromeOS':/Linux/.test(ua)?'Linux':'Unknown system';
export function createBench({$,esc,D,view,canvas,active,say}){
 const B={size:'1920x1080',seconds:6,name:'',rows:[],when:'',running:false,token:0,ran:''};
 const F=D.frames,span=TURNS*9,load=F.map(f=>f.b.length+f.u.length);for(const e of D.ev)if(e.k==='death')for(let i=e.t;i<Math.min(F.length,e.t+60);i++)load[i]+=4;
 let from=0,best=-1,sum=0;load.forEach((v,i)=>{sum+=v-(i>=span?load[i-span]:0);if(i>=span-1&&sum>best){best=sum;from=i-span+1}});
 const bot=F[Math.min(F.length-1,from+span)].b[0][0],gpu=view.gpu(),slow=/swiftshader|llvmpipe|softpipe|basic render|software/i.test(gpu);
 const facts=()=>[['Browser',browserName()],['System',system()],['Graphics',gpu],['Processor threads',navigator.hardwareConcurrency||'not told'],['Screen',`${screen.width} × ${screen.height}${devicePixelRatio!==1?`, scale ${+devicePixelRatio.toFixed(2)}`:''}`]];
 const verdict=r=>{if(!r.goal)return'no limit set';const ms=1000/r.goal;return r.cost<=ms&&r.gap<=ms+2?`${r.goal} FPS met`:`${r.goal} FPS not met`};
 const ms=v=>v.toFixed(1)+' ms';
 const table=()=>TESTS.map((t,i)=>{const r=B.rows[i],now=B.running&&i===B.rows.length;return`<tr class="${now?'now':''}"><td>${t[0]}<td>${t[2]?'On':'Off'}${r?`<td class="n"><b>${r.fps.toFixed(0)}</b><td class="n">${ms(r.gap)}<td class="n">${ms(r.cost)}<td class="${r.goal?verdict(r).includes('not')?'err':'good':'mu'}">${verdict(r)}`:`<td class="n" colspan="4"><span class="mu">${now?'Measuring':''}</span>`}`}).join('');
 const text=()=>[`Tank Royale benchmark, ${B.when}`,...(B.name?[`Computer: ${B.name}`]:[]),...facts().map(f=>f.join(': ')),`Drawn at: ${B.ran}`,...TESTS.map((t,i)=>{const r=B.rows[i];return r?`${t[0]}, shadows ${t[2]?'on':'off'}: ${r.fps.toFixed(0)} FPS, 95% of frames within ${ms(r.gap)}, drawing ${ms(r.cost)}, ${verdict(r)}`:''}).filter(Boolean)].join('\n');
 function paint(){if(!active())return;const done=!B.running&&B.rows.length===TESTS.length;$('#bt').innerHTML=table();$('#bs').textContent=B.running?`Test ${B.rows.length+1} of ${TESTS.length}. Leave this page open and don't touch the computer.`:done?`Finished ${B.when}, drawn at ${B.ran.replace('x',' × ')}.`:'Takes about a minute. Close other programs first, and plug in the charger on a laptop.';
  const go=$('#bg');go.textContent=B.running?'Stop':done?'Run again':'Run benchmark';$('#bc').disabled=!done;$('#bz').disabled=B.running}
 function page(){B.token++;B.running=false;if(B.rows.length<TESTS.length)B.rows=[];
  $('main').innerHTML=`<div class="bench"><section><div class="row"><h1>Benchmark</h1><label class="row sp">Drawn at<select id="bz">${Object.keys(SIZES).map(k=>`<option value="${k}" ${k===B.size?'selected':''}>${k.replace('x',' × ')}</option>`).join('')}</select></label></div><div class="view" id="bv"></div><p class="mu">The same battle with 20 bots every time, always drawn at the chosen size, whatever the size of the screen.</p></section>
   <section class="box"><label class="f">Computer<input id="bn" placeholder="For example: old Linux PC, Core 2 Duo, 4 GB" value="${esc(B.name)}"></label><dl>${facts().map(f=>`<div><dt>${f[0]}</dt><dd>${esc(f[1])}</dd></div>`).join('')}</dl>${slow?'<p class="err">This browser draws without the graphics card. Turn on hardware acceleration to test the card.</p>':''}
   <div class="tw"><table><thead><tr><th>View<th>Shadows<th class="n">FPS<th class="n">95% of frames within<th class="n">Drawing takes<th>Limit</thead><tbody id="bt"></tbody></table></div><p id="bs" role="status"></p><div class="row"><button class="go" id="bg" data-a="bench"></button><button id="bc" data-a="benchcopy">Copy result</button></div></section></div>`;
  $('#bv').append(canvas);view.fix(SIZES[B.size]);view.opt('radar',true);view.opt('debug',false);view.opt('shadows',true);view.mode('top');view.draw(from,1);paint()}
 const one=(t,tok)=>new Promise(res=>{const[,mode,sh,tps=TURNS]=t,gaps=[];let start=0,prev=0,pos=from;view.opt('shadows',!!sh);view.select(bot);view.mode(mode);view.cut();
  const move=dt=>{pos+=dt/1000*tps;if(pos>=(tps===FAST?F.length-1:from+span))pos=tps===FAST?0:from};
  const step=now=>{if(tok!==B.token||!active())return res(null);if(document.hidden)return res('hidden');if(!start)start=prev=now;const dt=now-prev,age=now-start;prev=now;
   // The first second warms up the graphics driver and is not counted.
   move(dt);view.draw(pos,Math.min(.1,dt/1000));if(age>1000)gaps.push(dt);
   if(age>=1000+B.seconds*1000&&gaps.length>1){const total=gaps.reduce((x,y)=>x+y,0);draws(move,()=>pos,tok).then(costs=>res(costs&&{fps:gaps.length*1000/total,gap:p95(gaps),cost:p95(costs),goal:goal(B.size,sh)}))}else requestAnimationFrame(step)};requestAnimationFrame(step)});
 // Times drawing by itself: many frames in a row between two screen updates, because a wait inside a shown frame can also be a wait for the screen.
 async function draws(move,pos,tok){const costs=[],end=performance.now()+B.seconds*1000/3;while(performance.now()<end||costs.length<20){await new Promise(r=>setTimeout(r,20));if(tok!==B.token||!active())return null;const t=performance.now();
   for(let n=0;n<4||performance.now()-t<120;n++){move(1000/60);const a=performance.now();view.draw(pos(),1/60);view.wait();if(n)costs.push(performance.now()-a)}}return costs}
 async function run(){if(B.running){B.token++;B.running=false;B.rows=[];paint();return}const tok=++B.token;B.running=true;B.rows=[];B.ran=B.size;view.fix(SIZES[B.size]);paint();
  for(const t of TESTS){const r=await one(t,tok);if(tok!==B.token||!r){if(tok===B.token)B.running=false;return}if(r==='hidden'){B.running=false;B.rows=[];paint();say('Stopped, because the page was hidden');return}B.rows.push(r);paint()}
  B.running=false;B.when=new Date().toISOString().slice(0,10);paint()}
 const copy=()=>(navigator.clipboard?.writeText(text())??Promise.reject()).then(()=>say('Result copied'),()=>say('The browser did not allow copying. Take a screenshot instead'));
 return{B,page,run,copy,text,size(v){B.size=v;B.rows=[];view.fix(SIZES[v]);view.draw(from,1);paint()}}}

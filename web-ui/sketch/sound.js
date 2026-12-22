// Plays the battle events as sound. The files are the same six as for the desktop client; the web client adds
// direction, distance and pitch, so twenty bots do not sound like one bot repeated.
const FILE={fire:'gunshot',hit:'bullet_hit',clash:'bullets_collision',wall:'wall_collision',ram:'bots_collision',death:'death'};
const LEVEL={fire:.42,hit:.7,clash:.6,wall:.5,ram:.6,death:1},GAP={fire:.03,hit:.045,clash:.05,wall:.09,ram:.09,death:.05};
export function createSound(){
 const raw=JSON.parse(document.getElementById('sounds').textContent),buf={},last={};let ctx,out,live=0,played=0;
 // Browsers allow sound only after the person has clicked or pressed a key.
 function wake(){if(!ctx){ctx=new AudioContext();out=ctx.createGain();const lim=ctx.createDynamicsCompressor();lim.threshold.value=-14;lim.ratio.value=8;lim.attack.value=.002;lim.release.value=.18;out.connect(lim).connect(ctx.destination);
   for(const[n,b]of Object.entries(raw))ctx.decodeAudioData(Uint8Array.from(atob(b),c=>c.charCodeAt(0)).buffer).then(x=>buf[n]=x)}
  if(ctx.state==='suspended')ctx.resume()}
 for(const e of['pointerdown','keydown'])document.addEventListener(e,wake,{capture:true});
 function one(kind,rate,gain,pan){const b=buf[FILE[kind]],now=ctx.currentTime;if(!b||now-(last[kind]??-1)<GAP[kind]||(live>=28&&kind!=='death'))return;last[kind]=now;
  const s=ctx.createBufferSource(),g=ctx.createGain(),p=ctx.createStereoPanner();s.buffer=b;s.playbackRate.value=rate*(.95+Math.random()*.1);g.gain.value=gain*LEVEL[kind];p.pan.value=pan;s.connect(g).connect(p).connect(out);live++;played++;s.onended=()=>{live--;p.disconnect()};s.start()}
 return{wake,info:()=>({state:ctx?.state,live,played,files:Object.keys(buf).length}),
  play(D,from,to,view,volume){if(!ctx||ctx.state!=='running'||to<=from)return;out.gain.value=volume*volume;
   for(const e of D.ev){if(e.t<=from)continue;if(e.t>to)break;if(!FILE[e.k])continue;let{x,y}=e;if(x===undefined){const b=D.frames[e.t].b.find(b=>b[0]===e.v);if(!b)continue;x=b[1];y=b[2]}
    const h=view.hear(x,y),big=e.p===undefined?1:e.p/3;one(e.k,e.p===undefined?1:1.35-.5*big,h.gain*(e.p===undefined?1:.55+.45*big),h.pan)}}}}

import fs from'fs';import zlib from'zlib';
// Usage: node prep.mjs RECORDING.battle.gz (a recording with one round)
const f=process.argv[2];const L=zlib.gunzipSync(fs.readFileSync(f)).toString().trim().split('\n').map(x=>JSON.parse(x));
const G=L.find(m=>m.type.startsWith('GameStarted')),T=L.filter(m=>m.type.startsWith('Tick')),E=L.at(-1),r=(v,k=10)=>Math.round(v*k)/k;
const K=['bodyColor','turretColor','radarColor','gunColor','tracksColor','scanColor'],D=['#001199','#0066CC','#AAAAFF','#888888','#888888','#FFFFFF'],set={},cc={},col={},lastHit={};
T.forEach((t,n)=>{for(const b of t.botStates){const c=col[b.id]??=[...D],s=set[b.id]??=[],l=cc[b.id]??=[];let ch=false;K.forEach((k,i)=>{if(!b[k])return;const v=b[k].slice(0,7);if(!s[i]){s[i]=v;c[i]=v;l.forEach(e=>e[1][i]=v)}else if(s[i]!==v){s[i]=v;ch=true}});if(ch)l.push([n,c.map((v,i)=>s[i]??v)])}});
const frames=T.map(t=>({b:t.botStates.map(b=>[b.id,r(b.x),r(b.y),r(b.direction),r(b.gunDirection),r(b.radarDirection),r(b.radarSweep>180?b.radarSweep-360:b.radarSweep),r(b.speed),r(b.turnRate),r(b.energy),r(b.gunHeat),r(b.gunTurnRate),r(b.radarTurnRate)]),
 u:t.bulletStates.map(b=>[b.bulletId,b.ownerId,r(b.x),r(b.y),r(b.power),r(b.direction),(b.color||'#FFFFFF').slice(0,7)])}));
const ev=[];T.forEach((t,i)=>{for(const e of t.events){const b=e.bullet,o={t:i};
 if(e.type==='BulletFiredEvent')Object.assign(o,{k:'fire',a:b.ownerId,x:r(b.x),y:r(b.y),d:r(b.direction),p:r(b.power),id:b.bulletId,c:(b.color||'#FFFFFF').slice(0,7)});
 else if(e.type==='BulletHitBotEvent'){Object.assign(o,{k:'hit',a:b.ownerId,v:e.victimId,x:r(b.x),y:r(b.y),p:r(b.power),m:r(e.damage),e:r(e.energy)});lastHit[e.victimId]=b.ownerId}
 else if(e.type==='BulletHitBulletEvent')Object.assign(o,{k:'clash',a:b.ownerId,v:e.hitBullet.ownerId,x:r(b.x),y:r(b.y)});
 else if(e.type==='BulletHitWallEvent')Object.assign(o,{k:'bwall',x:r(b.x),y:r(b.y)});
 else if(e.type==='BotHitWallEvent')Object.assign(o,{k:'wall',v:e.victimId});
 else if(e.type==='BotHitBotEvent'){Object.assign(o,{k:'ram',a:e.botId,v:e.victimId,r:e.rammed});lastHit[e.victimId]=e.botId}
 else if(e.type==='BotDeathEvent'){const p=T[Math.max(0,i-1)].botStates.find(b=>b.id===e.victimId);Object.assign(o,{k:'death',v:e.victimId,a:lastHit[e.victimId],x:r(p.x),y:r(p.y)})}
 else continue;ev.push(o)}});
// The events as the server sent them, for the consoles. Numbers get two decimals to keep the file small.
const two=(k,v)=>typeof v==='number'?r(v,100):v,raw=T.map(t=>JSON.parse(JSON.stringify(t.events,two))),bc={},said=[];for(const t of T)for(const b of t.botStates){if(b.bulletColor)bc[b.id]??=b.bulletColor.slice(0,7);if(b.stdOut)said.push([t.turnNumber,b.id,b.stdOut.trim()])}
const sid=Object.fromEntries(T[0].botStates.map(b=>[b.id,b.sessionId]));
const out={raw,said,setup:G.gameSetup.gameType,bots:G.participants.map(p=>({id:p.id,name:p.name,version:p.version,lang:p.programmingLang,desc:p.description,authors:p.authors,c:col[p.id],own:set[p.id]??[],bc:bc[p.id],sid:sid[p.id],cc:cc[p.id]})),frames,ev,results:E.results};
fs.writeFileSync('data.b64',zlib.gzipSync(JSON.stringify(out),{level:9}).toString('base64'));console.log((fs.statSync('data.b64').size/1024|0)+' kB',ev.length);

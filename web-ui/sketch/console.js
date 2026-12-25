// What a bot's console shows, read from bot-console.json, which the Swing client reads too. Nothing here knows how a page or a window looks.
import spec from '../../lib/look/src/main/resources/bot-console.json';
export {spec};
const at=(o,path)=>path.split('.').reduce((v,k)=>v?.[k],o);
const short=v=>typeof v==='number'&&!Number.isInteger(v)?v.toFixed(1):String(v);
// The line about an event: every part of the summary whose field is shown and set. A list gives the number of its entries.
const summary=(parts,shown)=>parts.flatMap(part=>{let ok=true;const text=part.replace(/\{([^}]+)\}/,(_,path)=>{const v=path.split('.').reduce((f,k)=>f?.find(([n])=>n===k)?.[1],shown);ok=v!=null;return Array.isArray(v)?v.length:short(v)});return ok?[text]:[]}).join(' · ');
// The events of one turn as the bot sees them: [{turn, name, group, summary, fields: [[name, value]]}]. A bullet is a value with fields of its own.
export function eventsFor(id,tick,botName){
 const alive=tick.botStates.some(b=>b.id===id&&b.energy>=0),died=tick.events.some(e=>e.type==='BotDeathEvent'&&e.victimId===id);if(!alive&&!died)return[];
 const bot=v=>`${v} (${botName(v)})`,fields=(o,names)=>names.flatMap(n=>{const v=o[n];
  if(spec.bots.includes(n))return v===id?[]:[[n,bot(v)]];
  if(spec.bullets.in.includes(n))return[[n,fields(v,spec.bullets.fields)]];
  const own=spec.bullets.ownBulletsIn[n];if(own){const mine=v.filter(b=>b.ownerId===id);return mine.length?[[n,mine.map(b=>[own,fields(b,spec.bullets.fields)])]]:[]}
  return[[n,v??null]]});
 return[{...tick,type:'TickEvent'},...tick.events.filter(e=>e.turnNumber===tick.turnNumber)].flatMap(e=>{const s=spec.events[e.type];if(!s||(s.concerns&&!s.concerns.some(p=>at(e,p)===id)))return[];
  const own=Object.entries(s.name??{}).find(([f])=>e[f]===id);return[{turn:e.turnNumber,name:own?own[1]:e.type,group:s.group,summary:summary(s.summary,fields(e,s.fields)),fields:fields(e,s.fields)}]})}
export const properties=state=>spec.properties.map(([label,key])=>[label,state[key]??null]);
// Splits text with terminal colour codes into pieces: [{text, fg, bg, bold, italic, underline}]. A colour is 0-15, '#rrggbb' or null.
export function terminalText(text){const out=[];let st={fg:null,bg:null},i=0;const hex=(...c)=>'#'+c.map(v=>(v||0).toString(16).padStart(2,'0')).join(''),
  wide=p=>{const m=p.shift();if(m===2)return hex(p.shift(),p.shift(),p.shift());if(m===5){const c=p.shift();if(c>=232){const g=(c-232)*10+13;return hex(g,g,g)}if(c>=16){const n=c-16;return hex(Math.floor(n/36)*51,Math.floor(n%36/6)*51,n%6*51)}return c}return null};
 const add=t=>t&&out.push({text:t,...st});
 for(const m of text.matchAll(/\x1b\[([\d;]*)m/g)){add(text.slice(i,m.index));i=m.index+m[0].length;const p=(m[1]||'0').split(';').map(Number);while(p.length){const c=p.shift();
   if(c===0)st={fg:null,bg:null};else if(c===1)st={...st,bold:true};else if(c===2||c===21||c===22)st={...st,bold:false};else if(c===3)st={...st,italic:true};else if(c===23)st={...st,italic:false};else if(c===4)st={...st,underline:true};else if(c===24)st={...st,underline:false};
   else if(c===38)st={...st,fg:wide(p)};else if(c===48)st={...st,bg:wide(p)};else if(c===39)st={...st,fg:null};else if(c===49)st={...st,bg:null};
   else if(c>=30&&c<=37)st={...st,fg:c-30};else if(c>=90&&c<=97)st={...st,fg:c-82};else if(c>=40&&c<=47)st={...st,bg:c-40};else if(c>=100&&c<=107)st={...st,bg:c-92}}}
 add(text.slice(i));return out}

// 3D battle view for the sketch. One scene, several cameras.
import * as X from 'three';
import {OrbitControls} from 'three/addons/controls/OrbitControls.js';
const R=Math.PI/180,A=500,la=(a,b,t)=>a+((((b-a+540)%360)+360)%360-180)*t,lp=(a,b,t)=>a+(b-a)*t;
const HX=12.3,TR=4.85,WR=3.9,TL=4*HX+2*Math.PI*TR,LUGS=14,WHEELS=[-12.3,-4.1,4.1,12.3],TZ=13.15;
const hash=n=>{const s=Math.sin(n*127.1)*43758.5453;return s-Math.floor(s)};
function track(p){p=((p%TL)+TL)%TL;const L=2*HX,C=Math.PI*TR;
 if(p<L)return[-HX+p,TR,0];p-=L;if(p<C){const a=p/TR;return[HX+Math.sin(a)*TR,Math.cos(a)*TR,-a]}p-=C;if(p<L)return[HX-p,-TR,Math.PI];p-=L;const a=p/TR;return[-HX-Math.sin(a)*TR,-Math.cos(a)*TR,Math.PI-a]}
function stadium(s,r,h){s.moveTo(-h,r);s.lineTo(h,r);s.absarc(h,0,r,Math.PI/2,-Math.PI/2,true);s.lineTo(-h,-r);s.absarc(-h,0,r,-Math.PI/2,Math.PI/2,true);return s}
const ext=(s,d,b=0)=>new X.ExtrudeGeometry(s,{depth:d-2*b,bevelEnabled:b>0,bevelSize:b,bevelThickness:b,bevelOffset:-b,bevelSegments:2,curveSegments:16}).translate(0,0,-(d-2*b)/2);
const poly=p=>new X.Shape(p.map(q=>new X.Vector2(...q)));
function rrect(w,h,r){const s=new X.Shape(),x=-w/2,y=-h/2;s.moveTo(x+r,y);s.lineTo(x+w-r,y);s.quadraticCurveTo(x+w,y,x+w,y+r);s.lineTo(x+w,y+h-r);s.quadraticCurveTo(x+w,y+h,x+w-r,y+h);s.lineTo(x+r,y+h);s.quadraticCurveTo(x,y+h,x,y+h-r);s.lineTo(x,y+r);s.quadraticCurveTo(x,y,x+r,y);return s}
function floorTexture(){const c=document.createElement('canvas');c.width=c.height=2048;const g=c.getContext('2d');g.fillStyle='#3b4260';g.fillRect(0,0,2048,2048);
 for(let i=0;i<10;i++)for(let j=0;j<10;j++){g.fillStyle=(i+j)%2?'rgba(255,255,255,.022)':'rgba(0,0,0,.03)';g.fillRect(i*204.8,j*204.8,204.8,204.8)}
 g.strokeStyle='rgba(170,176,255,.13)';g.lineWidth=2;for(let i=1;i<10;i++){g.beginPath();g.moveTo(i*204.8,0);g.lineTo(i*204.8,2048);g.moveTo(0,i*204.8);g.lineTo(2048,i*204.8);g.stroke()}
 for(let i=0;i<9000;i++){g.fillStyle=`rgba(0,0,0,${hash(i)*.09})`;g.fillRect(hash(i+.3)*2048,hash(i+.7)*2048,2+hash(i+.1)*5,2)}
 const t=new X.CanvasTexture(c);t.colorSpace=X.SRGBColorSpace;t.anisotropy=4;return t}
export function createView(canvas,data,cb={}){
 const r=new X.WebGLRenderer({canvas,antialias:true,powerPreference:'high-performance'});r.shadowMap.enabled=true;r.shadowMap.type=X.PCFShadowMap;r.toneMapping=X.NeutralToneMapping;
 const s=new X.Scene();s.background=new X.Color('#0b0e1b');s.fog=new X.Fog('#0b0e1b',1900,4200);
 const cam=new X.PerspectiveCamera(36,1,4,7000),ctl=new OrbitControls(cam,canvas);ctl.maxPolarAngle=1.5;ctl.minDistance=70;ctl.maxDistance=2600;ctl.enableDamping=false;
 s.add(new X.HemisphereLight('#dfe4ff','#2a2c44',1.9));const sun=new X.DirectionalLight('#fff3df',3);sun.position.set(-560,950,420);sun.castShadow=true;sun.shadow.mapSize.set(4096,4096);Object.assign(sun.shadow.camera,{left:-760,right:760,top:760,bottom:-760,near:100,far:2300});sun.shadow.bias=-.0004;sun.shadow.normalBias=.8;s.add(sun);
 const std=(c,o={})=>new X.MeshStandardMaterial({color:c,roughness:.55,metalness:.15,...o});
 // Floor, walls and tracks are matt and cover most of the picture, so they get a material without highlights, which is much cheaper per pixel.
 // The large flat parts glow faintly to make up for the light the highlights gave them.
 const matt=(c,o={})=>new X.MeshLambertMaterial({color:c,...o}),lit={emissive:new X.Color(.022,.021,.0195)};
 const mesh=(p,g,m,x=0,y=0,z=0,sh=true)=>{const k=new X.Mesh(g,m);k.position.set(x,y,z);k.castShadow=k.receiveShadow=sh;p.add(k);return k};
 const ground=mesh(s,new X.PlaneGeometry(9000,9000),matt('#14182a',lit),0,-14,0);ground.rotation.x=-Math.PI/2;ground.castShadow=false;
 mesh(s,new X.BoxGeometry(1040,13,1040),matt('#20263d',lit),0,-7,0);
 const fl=mesh(s,new X.PlaneGeometry(1000,1000),matt('#fff',{map:floorTexture(),...lit}));fl.rotation.x=-Math.PI/2;fl.castShadow=false;
 const wm=matt('#4a5374',lit),cap=new X.MeshBasicMaterial({color:'#8f93e6'});for(const[x,z,w,d]of[[0,-506,1024,12],[0,506,1024,12],[-506,0,12,1000],[506,0,12,1000]]){mesh(s,new X.BoxGeometry(w,13,d),wm,x,6.5,z);mesh(s,new X.BoxGeometry(w-(w>d?18:9),.8,d-(d>w?18:9)),cap,x,13.2,z,false)}
 // Tank, modelled on the Tank Royale logo: rounded turret, stepped gun, crescent radar, tracks around road wheels.
 const flat=g=>g.rotateX(-Math.PI/2);
 const g={hull:ext(poly([[-12.5,3],[12,3],[15,7.5],[15,11.5],[-15,11.5],[-15,7.5]]),16,.6),
  deck:ext(poly([[-15.85,10.9],[15.85,10.9],[15.85,14.6],[-8.64,14.6],[-15.85,11.8]]),24.5,.5),
  tur:ext(poly([[-9.36,14.4],[6.5,14.4],[6.5,22.2],[-4.8,22.2],[-9.36,18.3]]),15.84,.8),
  g1:new X.CylinderGeometry(2.5,2.7,5.8,24).rotateZ(Math.PI/2),g2:new X.CylinderGeometry(1.45,1.6,11,22).rotateZ(Math.PI/2),g3:new X.CylinderGeometry(2.1,2.1,2.6,20).rotateZ(Math.PI/2),mast:new X.CylinderGeometry(2.88,2.88,2.4,24)};
 {const D=5,p=[];for(let i=0;i<=14;i++){const t=i/14;p.push(new X.Vector2(t,-(1-t*t)*D))}for(let i=14;i>=0;i--){const t=i/14;p.push(new X.Vector2(t*.93,-(1-t*t)*(D-.6)))}
  g.dish=new X.LatheGeometry(p,48).rotateZ(-Math.PI/2).scale(1,3.8,8.9).translate(-.72,0,0)}
 const belt=stadium(new X.Shape(),TR-.35,HX);belt.holes.push(stadium(new X.Path(),WR,HX));
 const N=data.bots.length,inst=(geo,mat,n,sh=true)=>{const m=new X.InstancedMesh(geo,mat,n);m.frustumCulled=false;m.castShadow=m.receiveShadow=sh;m.instanceMatrix.setUsage(X.DynamicDrawUsage);s.add(m);return m};
 const wheelG=new X.CylinderGeometry(WR,WR,9.7,24).rotateX(Math.PI/2),hubG=new X.CylinderGeometry(1.3,1.3,9.84,12).rotateX(Math.PI/2),boltG=new X.BoxGeometry(5.8,.9,9.78);
 const I={belt:inst(ext(belt,9.5),matt('#fff'),N*2),lug:inst(new X.BoxGeometry(4.1,.95,9.7),matt('#fff'),N*2*LUGS),wheel:inst(wheelG,std('#fff',{metalness:.45,roughness:.4}),N*2*WHEELS.length),hub:inst(hubG,std('#fff',{metalness:.5,roughness:.35}),N*2*WHEELS.length),bolt:inst(boltG,matt('#fff'),N*2*WHEELS.length)};
 // The radar beam is a cone from the dish, wide as the angle the radar swept this turn and 1200 units long. Seen from above it
 // covers exactly the scanned sector. It is strongest where the dish points now and fades behind it, outwards, at the floor and at the walls.
 const coneG=new X.BufferGeometry();{const n=64,a=[],ix=[];for(let i=0;i<=n;i++){const f=i/n*2*Math.PI;a.push(f,0,0,f,1,0);if(i<n)ix.push(2*i,2*i+1,2*i+3)}coneG.setAttribute('position',new X.Float32BufferAttribute(a,3));coneG.setIndex(ix)}
 const coneMat=()=>new X.ShaderMaterial({transparent:true,depthWrite:false,side:X.DoubleSide,uniforms:{uH:{value:0},uC:{value:new X.Color()}},
  vertexShader:`uniform float uH;varying vec3 vW,vN;varying float vD,vL;const float V=.046,T=-.014;
   vec3 ray(float f){float a=abs(uH)*cos(f),b=T+V*sin(f);return vec3(cos(b)*cos(a),sin(b),-cos(b)*sin(a));}
   void main(){float f=position.x;vec3 d=ray(f);vN=normalize(mat3(modelMatrix)*cross(d,ray(f+.01)-ray(f-.01)));vD=position.y;vL=.5+.5*cos(f)*(uH<0.?-1.:1.);
    vec4 w=modelMatrix*vec4(d*1200.*position.y,1.);vW=w.xyz;gl_Position=projectionMatrix*viewMatrix*w;}`,
  fragmentShader:`uniform vec3 uC;varying vec3 vW,vN;varying float vD,vL;
   void main(){float edge=500.-max(abs(vW.x),abs(vW.z));if(edge<0.)discard;float rim=1.-abs(dot(normalize(vN),normalize(cameraPosition-vW)));
    float a=(.07+.2*rim*rim)*(.45+.55*vL)*(1.-.75*vD)*smoothstep(0.,9.,vW.y)*smoothstep(0.,70.,edge);gl_FragColor=vec4(uC,a);
    #include <colorspace_fragment>
   }`});
 const bots=new Map();data.bots.forEach((b,n)=>{const m=b.c.map(c=>std(c)),root=new X.Group(),hull=new X.Group(),gun=new X.Group(),rad=new X.Group();m[3].metalness=.45;
  mesh(hull,g.hull,m[0]);mesh(hull,g.deck,m[0]);mesh(gun,g.tur,m[1]);mesh(gun,g.g1,m[3],9.4,18.2,0);mesh(gun,g.g2,m[3],17.4,18.2,0);mesh(gun,g.g3,m[3],23.2,18.2,0);mesh(rad,g.mast,m[2],0,23.2,0);m[2].side=X.DoubleSide;mesh(rad,g.dish,m[2],0,27.3,0);
  root.add(hull,gun,rad);root.traverse(o=>o.userData.id=b.id);s.add(root);
  const scan=new X.Mesh(coneG,coneMat());scan.frustumCulled=false;scan.position.y=27.3;scan.renderOrder=2;root.add(scan);bots.set(b.id,{n,root,hull,gun,rad,scan,m,b,shown:null})});
 // A bot may change any of its colours at any time. Belt, treads, wheels and hubs are all shades of its tracks colour.
 const coloursAt=(b,i)=>{let c=b.c;for(const e of b.cc??[]){if(e[0]>i)break;c=e[1]}return c};
 const TC=new X.Color(),TW=new X.Color('#ffffff'),TH=new X.Color();
 function paint(k,c){if(k.shown===c)return;k.shown=c;k.m.forEach((m,i)=>m.color.set(c[i]));{const u=k.scan.material.uniforms.uC.value.set(c[5]),h=Math.max(u.r,u.g,u.b);if(h<.25)u.addScalar(.25-h)}TC.set(c[4]);const all=(m,n,f)=>{f(TH.copy(TC));for(let i=0;i<2*n;i++)m.setColorAt(k.n*2*n+i,TH);m.instanceColor.needsUpdate=true};all(I.belt,1,h=>h.multiplyScalar(.3));all(I.lug,LUGS,h=>h);all(I.wheel,WHEELS.length,h=>h.lerp(TW,.16));all(I.hub,WHEELS.length,h=>h.lerp(TW,.5));all(I.bolt,WHEELS.length,h=>h.multiplyScalar(.35))}
 for(const k of bots.values())paint(k,k.b.c);
 // Distance rolled by each track, summed over the battle, so scrubbing back and forth turns the wheels correctly.
 const roll=data.bots.map(()=>[new Float32Array(data.frames.length),new Float32Array(data.frames.length)]);{const c=data.bots.map(()=>[0,0]),ix=new Map(data.bots.map((b,i)=>[b.id,i]));data.frames.forEach((f,i)=>{for(const b of f.b){const n=ix.get(b[0]),w=b[8]*R*TZ;c[n][0]+=b[7]-w;c[n][1]+=b[7]+w}c.forEach((v,n)=>{roll[n][0][i]=v[0];roll[n][1][i]=v[1]})})}
 const add={transparent:true,depthWrite:false,blending:X.AdditiveBlending};
 const bullets=inst(new X.SphereGeometry(1,14,10),new X.MeshBasicMaterial(),64,false),trails=inst(new X.CylinderGeometry(1,.05,1,10,1,true).rotateZ(-Math.PI/2).translate(-.5,0,0),new X.MeshBasicMaterial({...add,opacity:.42}),64,false),glow=inst(new X.SphereGeometry(1,18,12),new X.MeshBasicMaterial({...add,opacity:.55}),220,false),chips=inst(new X.BoxGeometry(1,1,1),std('#fff',{roughness:.6}),420,true),rings=inst(flat(new X.RingGeometry(.86,1,48)),new X.MeshBasicMaterial({...add,side:X.DoubleSide,opacity:.8}),60,false);
 // Soft light around each bullet: a camera-facing disc, and a pool of light on the floor below it.
 const softF='varying vec2 vP;varying vec3 vC;uniform float uK;void main(){float d=length(vP);if(d>1.)discard;float a=1.-d;gl_FragColor=vec4(vC,uK*a*a);\n#include <colorspace_fragment>\n}';
 const soft=(k,face)=>new X.ShaderMaterial({...add,uniforms:{uK:{value:k}},fragmentShader:softF,vertexShader:'varying vec2 vP;varying vec3 vC;void main(){vC=instanceColor;'+(face?'vP=position.xy;vec4 p=modelViewMatrix*instanceMatrix*vec4(0.,0.,0.,1.);p.xy+=position.xy*length(instanceMatrix[0].xyz);':'vP=position.xz;vec4 p=modelViewMatrix*instanceMatrix*vec4(position,1.);')+'gl_Position=projectionMatrix*p;}'});
 const halo=inst(new X.PlaneGeometry(2,2),soft(.95,true),64,false),pool=inst(flat(new X.PlaneGeometry(2,2)),soft(.34,false),64,false);
 // Explosions as in the Swing client: circles that grow, change colour and fade, here as translucent spheres.
 const PUFFS=420,puffA=new X.InstancedBufferAttribute(new Float32Array(PUFFS),1),puffG=new X.SphereGeometry(1,28,18);puffG.setAttribute('aA',puffA);puffA.setUsage(X.DynamicDrawUsage);
 const puffs=inst(puffG,new X.ShaderMaterial({transparent:true,depthWrite:false,vertexShader:'attribute float aA;varying float vA;varying vec3 vC,vN,vV;void main(){vA=aA;vC=instanceColor;vec4 p=modelViewMatrix*instanceMatrix*vec4(position,1.);vN=normalize(normalMatrix*normal);vV=normalize(-p.xyz);gl_Position=projectionMatrix*p;}',
  fragmentShader:'varying float vA;varying vec3 vC,vN,vV;void main(){float f=clamp(dot(normalize(vN),normalize(vV)),0.,1.);gl_FragColor=vec4(vC*(.72+.4*f),vA*(.5+.5*smoothstep(0.,.55,f)));\n#include <colorspace_fragment>\n}'}),PUFFS,false);
 for(const m of[halo,pool,puffs])m.setColorAt(0,new X.Color(1,1,1));
 const FADE=['#c0c0c0','#ffffff','#ffff00','#ffc800','#7f3300','#787878','#646464','#505050','#464646','#3c3c3c','#323232','#282828','#1e1e1e','#141414','#0a0a0a','#000000'].map(c=>new X.Color(c)),PC=new X.Color();
 // A dark bullet keeps its dark core but gets pale light, so it can still be seen.
 const pale=new X.Color('#b4b8ff'),lights=new Map(),lightOf=c=>{let l=lights.get(c);if(!l){l=new X.Color(c);const m=Math.max(l.r,l.g,l.b),k=Math.min(1,m/.16);l.multiplyScalar(1/Math.max(m,.001));l.lerpColors(pale,l,k);lights.set(c,l)}return l};
 const sel=new X.Mesh(flat(new X.RingGeometry(27,30,56)),new X.MeshBasicMaterial({color:'#aaaaff',transparent:true,opacity:.95,depthWrite:false}));sel.position.y=.9;s.add(sel);
 const dbg=new X.Group();s.add(dbg);const dl=new X.Mesh(new X.PlaneGeometry(1,2.4).rotateX(-Math.PI/2).translate(.5,0,0),new X.MeshBasicMaterial({color:'#ffd84a',depthWrite:false,transparent:true})),dr=new X.Mesh(flat(new X.RingGeometry(38,40.5,56)),new X.MeshBasicMaterial({color:'#59f08a',depthWrite:false,transparent:true}));dl.position.y=dr.position.y=1.1;dbg.add(dl,dr);
 const fires=new Map();for(const e of data.ev)if(e.k==='fire')fires.set(e.id,e);const byTurn=data.frames.map(()=>[]);for(const e of data.ev)byTurn[e.t].push(e);
 const M=new X.Matrix4(),P=new X.Matrix4(),Q=new X.Matrix4(),q=new X.Quaternion(),q2=new X.Quaternion(),v=new X.Vector3(),sc=new X.Vector3(),eu=new X.Euler(),C=new X.Color(),zero=new X.Matrix4().makeScale(0,0,0);
 const comp=(x,y,z,rx,ry,rz,a,b=a,c=a)=>M.compose(v.set(x,y,z),q.setFromEuler(eu.set(rx,ry,rz,'YXZ')),sc.set(a,b,c));
 const o={radar:true,shadows:true,debug:false},st={mode:'top',id:data.bots[0].id,pos:0,jump:true,cur:[]};let W=1,H=1,fixed=null;
 const reduce=matchMedia('(prefers-reduced-motion: reduce)').matches;
 function fit(){const t=Math.tan(cam.fov*R/2),as=W/H,b=st.cur.find(b=>b[0]===st.id);
  if(st.mode==='top')return[[0,Math.max(580/t,540/(t*as)),-21.5],[0,0,-22]];
  if(st.mode==='side'){const d=Math.max(610/(t*as)+330,1180);return[[0,d*.4,d*.93],[0,-20,70]]}
  if(st.mode==='follow'&&b){const a=b[3]*R,x=b[1]-A,z=A-b[2];return[[x-Math.cos(a)*135,82,z+Math.sin(a)*135],[x+Math.cos(a)*50,12,z-Math.sin(a)*50]]}return null}
 ctl.addEventListener('start',()=>{if(st.mode!=='free'){st.mode='free';cb.mode?.('free')}});
 let down=null;canvas.addEventListener('pointerdown',e=>down=[e.clientX,e.clientY]);canvas.addEventListener('click',e=>{if(!down||Math.hypot(e.clientX-down[0],e.clientY-down[1])>5)return;const b=canvas.getBoundingClientRect(),rc=new X.Raycaster();rc.setFromCamera(new X.Vector2((e.clientX-b.left)/W*2-1,1-(e.clientY-b.top)/H*2),cam);const h=rc.intersectObjects([...bots.values()].filter(k=>k.root.visible).flatMap(k=>[k.hull,k.gun,k.rad]),true)[0];if(h)cb.pick?.(h.object.userData.id)});
 function pose(pos){const F=data.frames,i=Math.min(Math.max(0,Math.floor(pos)),F.length-1),j=Math.min(i+1,F.length-1),t=pos-i,nb=new Map(F[j].b.map(b=>[b[0],b])),nu=new Map(F[j].u.map(b=>[b[0],b])),seen=new Set();st.cur=[];
  for(const a of F[i].b){const b=nb.get(a[0])??a,k=bots.get(a[0]);const c=[a[0],lp(a[1],b[1],t),lp(a[2],b[2],t),la(a[3],b[3],t),la(a[4],b[4],t),la(a[5],b[5],t),a[6],a[7],a[8],a[9],a[10]];st.cur.push(c);seen.add(a[0]);
   k.root.visible=true;paint(k,coloursAt(k.b,i));k.root.position.set(c[1]-A,0,A-c[2]);k.hull.rotation.y=c[3]*R;k.gun.rotation.y=c[4]*R;k.rad.rotation.y=c[5]*R;k.scan.visible=o.radar&&Math.abs(c[6])>.05;
   if(k.scan.visible){k.scan.rotation.y=(c[5]-c[6]/2)*R;k.scan.material.uniforms.uH.value=Math.sign(c[6])*Math.max(.006,Math.abs(c[6])*R/2)}
   P.makeRotationY(c[3]*R).setPosition(c[1]-A,0,A-c[2]);for(let d=0;d<2;d++){const z=d?TZ:-TZ,ro=lp(roll[k.n][d][i],roll[k.n][d][j],t),y=TR+.48;I.belt.setMatrixAt(k.n*2+d,Q.multiplyMatrices(P,comp(0,y,z,0,0,0,1)));
    for(let n=0;n<LUGS;n++){const[x,yy,an]=track(ro+n*TL/LUGS);I.lug.setMatrixAt((k.n*2+d)*LUGS+n,Q.multiplyMatrices(P,comp(x,y+yy,z,0,0,an,1)))}
    WHEELS.forEach((x,n)=>{Q.multiplyMatrices(P,comp(x,y,z,0,0,-ro/WR+n,1));const w=(k.n*2+d)*WHEELS.length+n;I.wheel.setMatrixAt(w,Q);I.hub.setMatrixAt(w,Q);I.bolt.setMatrixAt(w,Q)})}}
  for(const[id,k]of bots)if(!seen.has(id)&&k.root.visible!==false){k.root.visible=false;for(let d=0;d<2;d++){I.belt.setMatrixAt(k.n*2+d,zero);for(let n=0;n<LUGS;n++)I.lug.setMatrixAt((k.n*2+d)*LUGS+n,zero);for(let n=0;n<WHEELS.length;n++)for(const m of[I.wheel,I.hub,I.bolt])m.setMatrixAt((k.n*2+d)*WHEELS.length+n,zero)}}
  for(const m of Object.values(I))m.instanceMatrix.needsUpdate=true;
  let nb2=0;for(const a of F[i].u){if(nb2>=64)break;const b=nu.get(a[0]),d=a[5]*R,sp=20-3*a[4],x=b?lp(a[2],b[2],t):a[2]+Math.cos(d)*sp*t,y=b?lp(a[3],b[3],t):a[3]+Math.sin(d)*sp*t,f=fires.get(a[0]),rad=1.7+a[4]*.75,len=Math.min(95,f?Math.hypot(x-f.x,y-f.y):95);C.set(a[6]);
   bullets.setMatrixAt(nb2,comp(x-A,17.8,A-y,0,0,0,rad));bullets.setColorAt(nb2,C);C.copy(lightOf(a[6]));halo.setMatrixAt(nb2,comp(x-A,17.8,A-y,0,0,0,rad*3.6));halo.setColorAt(nb2,C);pool.setMatrixAt(nb2,comp(x-A,.8,A-y,0,0,0,rad*7));pool.setColorAt(nb2,C);trails.setMatrixAt(nb2,comp(x-A-Math.cos(d)*rad*.75,17.8,A-y+Math.sin(d)*rad*.75,0,d,0,len||.01,rad*.8,rad*.8));trails.setColorAt(nb2,C);nb2++}
  bullets.count=trails.count=halo.count=pool.count=nb2;
  let ng=0,nc=0,nr=0;const puffList=[],Pf=(x,y,z,r0,r1,life,ag)=>{if(ag>=0&&ag<life){const t=ag/life;puffList.push({x,y,z,t,r:r0+(r1-r0)*t,d:(x-cam.position.x)**2+(y-cam.position.y)**2+(z-cam.position.z)**2})}};const G=(x,y,z,s,c,k)=>{if(ng<220&&s>0){glow.setMatrixAt(ng,comp(x,y,z,0,0,0,s));glow.setColorAt(ng++,C.set(c).multiplyScalar(k))}},Rg=(x,z,s,c,k)=>{if(nr<60){rings.setMatrixAt(nr,comp(x,1.4,z,0,0,0,s));rings.setColorAt(nr++,C.set(c).multiplyScalar(k))}},Ch=(x,z,seed,n,sp,ag,life,c)=>{for(let q=0;q<n&&nc<420;q++){const h=hash(seed*1.31+q*78.233),h2=hash(seed*2.17+q*39.425+5),an=h*6.283,u=sp*(.4+h2),yy=17+(2.2+3*h2)*ag-.16*ag*ag;if(yy<.5)continue;chips.setMatrixAt(nc,comp(x+Math.cos(an)*u*ag,yy,z+Math.sin(an)*u*ag,ag*h,ag*h2,0,(1-ag/life)*(1+2.4*h2)));chips.setColorAt(nc++,C.set(c))}};
  const Wreck=(x,z,seed,ag,c)=>{const life=62,mix=[0,0,0,0,1,1,1,4,4,3,2];for(let q=0;q<34&&nc<420;q++){const h=hash(seed*1.31+q*78.233),h2=hash(seed*2.17+q*39.425+5),h3=hash(seed*.71+q*12.989+9),an=h*6.283,vy=1.6+2.9*h2,land=(vy+Math.sqrt(vy*vy+10.4))/.32,m=Math.min(ag,land),u=.5+1.7*h3,size=2+3.6*h3*h2+1.2*h,end=Math.min(1,(life-ag)/12);
   const w=size*(.8+h),b=size*(.35+.5*h2),d=size*(.6+.6*h3),yy=Math.max(b/2,17+vy*m-.16*m*m),flat=ag>=land;M.compose(v.set(x+Math.cos(an)*u*m,yy,z+Math.sin(an)*u*m),q2.setFromEuler(eu.set(flat?0:m*h*.6,h3*6+m*.2*h2,flat?0:m*h2*.6,'YXZ')),sc.set(w*end,b*end,d*end));chips.setMatrixAt(nc,M);chips.setColorAt(nc++,C.set(c[mix[Math.floor(h2*7919%1*mix.length)]]))}};
  for(let k=Math.max(0,i-66);k<=i;k++)for(const e of byTurn[k]){const g=i-k+t;
   if(e.k==='fire'&&g<4){const b=bots.get(e.a),cu=st.cur.find(c=>c[0]===e.a);if(!cu)continue;const d=cu[4]*R,x=cu[1]-A+Math.cos(d)*25.5,z=A-cu[2]-Math.sin(d)*25.5,f=1-g/4;for(let n=0;n<5;n++)G(x+Math.cos(d)*n*(1.5+g),18.2,z-Math.sin(d)*n*(1.5+g),(2.6-n*.42)*(.5+f)+e.p*.25,n<2?'#fff1c4':'#ff9a3c',f*.9)}
   else if((e.k==='hit'||e.k==='clash'||e.k==='bwall')&&g<25){let x=e.x-A,z=A-e.y;if(e.k==='hit'){const was=F[k].b.find(c=>c[0]===e.v),now=st.cur.find(c=>c[0]===e.v);if(was&&now){x+=now[1]-was[1];z-=now[2]-was[2]}}Pf(x,17,z,2,20,25,g);if(e.k==='hit'&&g<12)Ch(x,z,e.t+e.x,7,1.5,g,12,'#ffc27a')}
   else if(e.k==='death'&&g<66){const x=e.x-A,z=A-e.y,off=h=>20*(1-Math.sqrt(h))*(h*997%1>.5?1:-1);for(let n=0;n<15;n++){const h=q=>hash(e.v*13.7+n*4.1+q);Pf(x+(n?off(h(1)):0),15+(n?Math.abs(off(h(2))):0),z+(n?off(h(3)):0),3,30,50,g-Math.floor(h(4)*15))}if(g<62)Wreck(x,z,e.v*17,g,coloursAt(bots.get(e.v).b,k))}}
  puffList.sort((p,q)=>q.d-p.d);puffList.length=Math.min(puffList.length,PUFFS);puffList.forEach((p,n)=>{puffs.setMatrixAt(n,comp(p.x,p.y,p.z,0,0,0,p.r));const c=p.t*15,m=Math.floor(c);puffs.setColorAt(n,PC.lerpColors(FADE[m],FADE[m+1],p.t));puffA.array[n]=1-p.t});puffs.count=puffList.length;puffA.needsUpdate=true;
  glow.count=ng;chips.count=nc;rings.count=nr;for(const m of[bullets,trails,glow,chips,rings,halo,pool,puffs]){m.instanceMatrix.needsUpdate=true;if(m.instanceColor)m.instanceColor.needsUpdate=true}
  const c=st.cur.find(b=>b[0]===st.id);sel.visible=!!c&&cb.selected!==false;if(c)sel.position.set(c[1]-A,.9,A-c[2]);dbg.visible=o.debug&&!!c;
  if(dbg.visible){let best,bd=1e9;for(const e of st.cur)if(e[0]!==st.id){const d=Math.hypot(e[1]-c[1],e[2]-c[2]);if(d<bd)bd=d,best=e}if(best){dr.position.set(best[1]-A,1.1,A-best[2]);dl.position.set(c[1]-A,1.1,A-c[2]);dl.scale.set(bd,1,1);dl.rotation.y=Math.atan2(best[2]-c[2],best[1]-c[1])}else dbg.visible=false}}
 const PX=new Uint8Array(4),n0=()=>0,tp=new X.Vector3(),tt=new X.Vector3();
 return{state:st,cam,ctl,resize(){if(fixed)return;const b=canvas.parentElement.getBoundingClientRect();if(b.width<2||(b.width===W&&b.height===H))return;W=b.width;H=b.height;r.setPixelRatio(Math.min(devicePixelRatio,2));r.setSize(W,H,false);cam.aspect=W/H;cam.updateProjectionMatrix();st.jump=true},
  // Draws at a fixed number of pixels whatever the size on screen; null goes back to following the page.
  fix(z){fixed=z;W=H=1;if(z){[W,H]=z;r.setPixelRatio(1);r.setSize(W,H,false);cam.aspect=W/H;cam.updateProjectionMatrix();st.jump=true}},cut(){st.jump=true},
  // Returns when the graphics card has finished the frame, by reading one pixel back.
  wait(){const g=r.getContext();g.readPixels(0,0,1,1,g.RGBA,g.UNSIGNED_BYTE,PX)},gpu(){const g=r.getContext(),e=g.getExtension('WEBGL_debug_renderer_info');return String(g.getParameter(e?e.UNMASKED_RENDERER_WEBGL:g.RENDERER))},
  mode(m){st.mode=m;st.jump=reduce},select(id){st.id=id},opt(k,v){o[k]=v;if(k==='shadows'){sun.castShadow=v}},
  draw(pos,dt){st.pos=pos;pose(pos);const f=fit();if(f){const k=st.jump?1:1-Math.exp(-dt*(st.mode==='follow'?5:4.5));cam.position.lerp(tp.set(...f[0]),k);ctl.target.lerp(tt.set(...f[1]),k);st.jump=false}ctl.update();r.render(s,cam)},
  labels(){return st.cur.map(c=>{v.set(c[1]-A,st.mode==='top'?18:36,A-c[2]-(st.mode==='top'?25:0)).project(cam);return[c[0],(v.x+1)/2*W,(1-v.y)/2*H,c[9],v.z<1&&Math.abs(v.x)<1.1]})},info:()=>r.info.render,
  // Where a sound at arena position x,y belongs for this camera: side (-1..1) and loudness (0..1).
  hear(x,y){v.set(x-A,17,A-y);const d=v.distanceTo(cam.position);v.project(cam);const front=v.z<1;return{pan:Math.max(-.8,Math.min(.8,front?v.x*.8:-v.x*.8)),gain:st.mode==='top'||st.mode==='side'?.8:Math.max(.12,Math.min(1,190/d))}}};
}

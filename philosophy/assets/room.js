"use strict";

const travelKeys = {
  ArrowLeft:[-1,0], KeyA:[-1,0], ArrowRight:[1,0], KeyD:[1,0],
  ArrowUp:[0,-1], KeyW:[0,-1], ArrowDown:[0,1], KeyS:[0,1]
};
const houseViewHeight=260;
const candelabrumRadius=63;
const directions = [[1,0],[-1,0],[0,1],[0,-1]];

// Shared interaction geometry: measure from the visible object's footprint.
function interactionBounds(p){return p.hit??p.supportBlock??[p.x,p.y,0,0];}
function interactionDistance(p,x,y){
  const [a,b,w,h]=interactionBounds(p);
  return Math.hypot(x-Math.max(a,Math.min(a+w,x)),y-Math.max(b,Math.min(b+h,y)));
}
function interactionRange(p){return p.npc?38:p.id===6?34:p.candelabrum?17:(p.hit||p.supportBlock)?20:26;}
function inInteractionRange(p,x,y){return interactionDistance(p,x,y)<interactionRange(p);}
function walkingScene(canvas, activate, report, allowed, viewportHeight, autoDoor=()=>false) {
  const ctx=canvas.getContext("2d",{alpha:false,willReadFrequently:true}), keys=new Set();
  const reduced=matchMedia("(prefers-reduced-motion: reduce)");
  const shade=document.createElement("canvas"),shadeCtx=shade.getContext("2d",{willReadFrequently:true});
  const renderScale=1, lightScale=1;
  let heroLayer=null,heroCtx=null,thoughtLayer=null,watchdog=0,lastPaint=0,painting=false;
  let heroShadeKey="",heroShade=[0,0,0,255];
  const visibilitySamples=new Map();
  let lightKey="",lastReportKey="",lastReportTime=-Infinity;
  const viewWidth=()=>canvas.width/renderScale;
  let scene, x=0, y=0, camX=0, camY=0, enabled=false, raf=0, lastTime=0;
  let path=[], gait=0, walking=false, heading=[0,1];
  let shakeX=0,shakeY=0,shakeStrength=0;
  const tile=20, radius=6;
  const clamp=(n,min,max)=>Math.max(min,Math.min(max,n));
  function canStand(px,py) {
    if(scene.points.some(p=>p.npc&&Math.abs(px-p.x)<19&&Math.abs(py-p.y+3)<29))return false;
    return [[-radius,-radius],[radius,-radius],[-radius,radius],[radius,radius]].every(([dx,dy])=>{
      const a=px+dx,b=py+dy;
      return scene.floor.some(([left,top,w,h])=>a>=left&&a<left+w&&b>=top&&b<top+h)&&
        !scene.blocks.some(([left,top,w,h])=>a>=left&&a<left+w&&b>=top&&b<top+h);
    });
  }
  function route(tx,ty) {
    const cols=Math.ceil(scene.art.width/tile), rows=Math.ceil(scene.art.height/tile);
    const center=(col,row)=>[col*tile+tile/2,row*tile+tile/2];
    const id=(col,row)=>row*cols+col;
    const from=[Math.floor(x/tile),Math.floor(y/tile)], to=[Math.floor(tx/tile),Math.floor(ty/tile)];
    const end=id(...to);
    if(!canStand(...center(...to)))return [];
    const start=id(...from), queue=[start], visited=new Map([[start,null]]);
    for(let i=0;i<queue.length&&!visited.has(end);i++){
      const current=queue[i], col=current%cols, row=Math.floor(current/cols);
      for(const [dx,dy] of directions){
        const a=col+dx,b=row+dy,next=id(a,b);
        if(a<0||a>=cols||b<0||b>=rows||visited.has(next)||!canStand(...center(a,b)))continue;
        visited.set(next,current);queue.push(next);
      }
    }
    if(!visited.has(end))return [];
    const result=[];
    for(let n=end;n!==start;n=visited.get(n))result.push(center(n%cols,Math.floor(n/cols)));
    result.reverse();
    const startPoint=center(...from);
    if(canStand(...startPoint)&&Math.hypot(x-startPoint[0],y-startPoint[1])>1)result.unshift(startPoint);
    if(canStand(tx,ty))result.push([tx,ty]);
    return result;
  }
  function maskAlpha(px,py){
    if(!lightKey)return 255;
    const sx=Math.floor((px-camX)*lightScale),sy=Math.floor((py-camY)*lightScale);
    if(sx<0||sy<0||sx>=shade.width||sy>=shade.height)return 255;
    const key=sx+"|"+sy;
    if(!visibilitySamples.has(key))visibilitySamples.set(key,shadeCtx.getImageData(sx,sy,1,1).data[3]);
    return visibilitySamples.get(key);
  }
  function pointVisible(p){
    if(!p)return false;
    if(p.candelabrum&&!hasCandelabrum())return true;
    if(p.npc&&inInteractionRange(p,x,y))return true;
    const samples=[[p.x,p.y],[p.x,p.y-8]];
    if(p.hit||p.supportBlock){
      const [bx,by,bw,bh]=interactionBounds(p);
      samples.push([clamp(x,bx,bx+bw),by-2],[clamp(x,bx,bx+bw),by+bh+2],[bx-2,clamp(y,by,by+bh)],[bx+bw+2,clamp(y,by,by+bh)]);
    }
    return samples.some(([px,py])=>maskAlpha(px,py)<242);
  }
  function canInteract(p){return !!p&&(p.wall||p.npc||pointVisible(p));}
  function closest() {
    let nearest, best=Infinity;
    for(const point of scene.points){
      if(point.candelabrum&&hasCandelabrum())continue;
      const wall=point.wall;
      const side=wall&&Math.abs(wall.turn)===1;
      const distance=interactionDistance(point,x,y);
      if(!point.wall&&!point.npc&&!point.candelabrum&&!pointVisible(point))continue;
      const inThreshold=wall&&(side?Math.abs(x-wall.x)<44&&Math.abs(y-wall.y)<28:
        Math.abs(y-wall.y)<44&&Math.abs(x-wall.x)<28);
      if((distance<interactionRange(point)||inThreshold)&&distance<best){nearest=point;best=distance;}
    }
    return nearest;
  }
  function threshold(point) {
    if(!point?.wall||!autoDoor(point))return false;
    const wall=point.wall, side=Math.abs(wall.turn)===1;
    return side?Math.abs(x-wall.x)<=16&&Math.abs(y-wall.y)<23:Math.abs(y-wall.y)<=16&&Math.abs(x-wall.x)<23;
  }
  function doorTarget(point) {
    if(!point?.wall||!autoDoor(point))return point;
    const {x,y,turn}=point.wall;
    const normal=[[0,10],[-10,0],[0,-10],[10,0]][(turn+4)%4];
    return {x:x+normal[0],y:y+normal[1]};
  }
  function overlay(point) {
    if(!point||!pointVisible(point))return null;
    if(point.candelabrum)return {x:(point.shelfX-camX)/viewWidth()*100,y:(point.shelfY-camY-30)/viewportHeight*100};
    const anchor=point.wall??(point.hit?{x:point.hit[0]+point.hit[2]/2,y:point.hit[1]}:point);
    const top=Math.min(y-32,anchor.y-(point.npc?40:15));
    const bottom=Math.max(y+15,point.y+14);
    return {x:(anchor.x-camX)/viewWidth()*100,y:(top-camY)/viewportHeight*100,bottom:(bottom-camY)/viewportHeight*100};
  }
  function aim(itemOrPoint) {
    if(!enabled||!allowed()||!itemOrPoint)return;
    keys.clear();path=[];
    if(!itemOrPoint.wall&&(itemOrPoint.npc||itemOrPoint.hit||itemOrPoint.supportBlock)){
      if(inInteractionRange(itemOrPoint,x,y))return true;
      // Try reachable walkable grid cells around every edge, nearest first.
      const [a,b,w,h]=interactionBounds(itemOrPoint),reach=interactionRange(itemOrPoint);
      const candidates=[];
      for(let py=Math.floor((b-reach)/tile)*tile+tile/2;py<=b+h+reach;py+=tile)
        for(let px=Math.floor((a-reach)/tile)*tile+tile/2;px<=a+w+reach;px+=tile)
          if(canStand(px,py)&&inInteractionRange(itemOrPoint,px,py))candidates.push([px,py]);
      candidates.sort((a,b)=>Math.hypot(x-a[0],y-a[1])-Math.hypot(x-b[0],y-b[1]));
      for(const [px,py] of candidates){const next=route(px,py);if(next.length){path=next;return true;}}
      return false;
    }
    const point=doorTarget(itemOrPoint);
    path=route(point.x,point.y);
    return path.length>0;
  }
  function centerCamera(immediate,dt=0) {
    // Remove the previous shake before smoothing the real camera position.
    camX-=shakeX;camY-=shakeY;shakeX=0;shakeY=0;
    if(immediate)shakeStrength=0;
    const width=viewWidth(), height=viewportHeight;
    // The unlit space beyond the walls leaves room for centred speech at the edges.
    const cx=x-width/2, cy=y-height/2;
    const blend=immediate||reduced.matches?1:1-Math.exp(-14*dt);
    camX+=(cx-camX)*blend;
    camY+=(cy-camY)*blend;
    if(Math.abs(cx-camX)<.35)camX=cx;
    if(Math.abs(cy-camY)<.35)camY=cy;
  }
  function resize(repaint=true) {
    if(!enabled)return;
    const {width,height}=canvas.parentElement.getBoundingClientRect();
    if(!width||!height)return;
    const ratio=width/height;
    const nextWidth=Math.max(1,Math.round(ratio*viewportHeight*renderScale));
    const nextHeight=viewportHeight*renderScale;
    if(canvas.width===nextWidth&&canvas.height===nextHeight)return;
    canvas.width=nextWidth;canvas.height=nextHeight;
    ctx.imageSmoothingEnabled=false;
    centerCamera(true);
    if(repaint)redraw();
  }
  function drawActor(px,py,time,npc=false,color="#6d9a7e",hair,target=ctx) {
    const ctx=target;
    const direction=npc?[0,1]:heading;
    const step=!npc&&walking&&!reduced.matches?Math.sin(gait):0;
    const bob=!reduced.matches?(walking&&!npc?-Math.round(Math.abs(step)*2):Math.round(Math.sin(time/(npc?380:300))*(npc?.65:1))):0;
    const z=py+bob;
    const fill=(a,b,c,d,t)=>{ctx.fillStyle=t;ctx.fillRect(px+a,z+b,c,d);};
    ctx.fillStyle="#17132387";ctx.beginPath();ctx.ellipse(px,py+3,8,4,0,0,Math.PI*2);ctx.fill();
    const stride=Math.round(step*3), swing=Math.round(step*2);
    const leftFoot=direction[1]===0?stride:0,rightFoot=-leftFoot;
    fill(-5+leftFoot,-1,4,5+Math.max(0,stride),"#292239");fill(1+rightFoot,-1,4,5+Math.max(0,-stride),"#292239");
    fill(-7,-9,14,10,color);fill(-5,-13,10,12,color);
    fill(-8,-9+swing,3,5,color);fill(-8,-5+swing,3,3,"#e1a788");
    fill(5,-9-swing,3,5,color);fill(5,-5-swing,3,3,"#e1a788");
    fill(-6,-20,12,10,hair??(npc?"#ccb5a5":"#44303b"));
    fill(-5,-20,10,5,hair??(npc?"#e3c9aa":"#9c674e"));
    if(hair){fill(-7,-16,3,10,hair);fill(4,-16,3,10,hair);}
    const side=!npc&&Math.abs(direction[0])>Math.abs(direction[1]);
    if(side){
      const sign=Math.sign(direction[0]);
      fill(sign>0?0:-6,-16,6,6,"#dca886");
      fill(sign>0?6:-7,-13,1,2,"#dca886");
      fill(sign>0?4:-5,-15,1,2,"#3c2933");
    }else if(direction[1]>=0){
      fill(-4,-16,8,6,"#dca886");
      if(!reduced.matches&&(time%4200)>4070)fill(-3,-14,6,1,"#694b4b");
      else {fill(-3,-15,1,2,"#3c2933");fill(2,-15,1,2,"#3c2933");}
    }
    fill(-2,-10,4,5,"#ead29e");
    if(!npc){
      fill(-7,-12,14,3,"#304d52");fill(-6,-9,3,9,"#29424b");fill(3,-9,3,9,"#29424b");
      fill(-5,-1,10,2,"#473744");fill(0,-2,3,3,"#dfb76d");
      fill(-5+leftFoot,3+Math.max(0,stride),5,2,"#513b36");fill(1+rightFoot,3+Math.max(0,-stride),5,2,"#513b36");
      fill(-6,-21,10,3,"#a77356");fill(side&&direction[0]>0?-7:3,-20,4,4,"#714a41");
      fill(-6,-11,11,2,"#bd805a");fill(3,-9,2,4,"#bd805a");fill(-2,-9,2,2,"#f0cb87");
      if(side){
        const right=direction[0]>0;
        fill(right?-6:-2,-11,8,10,"#304d52");
        fill(right?-5:0,-9+swing,5,6,"#6d9a7e");
        fill(right?-4:1,-3+swing,3,2,"#e1a788");
        fill(right?-8:5,-8,3,6,"#775748");
        fill(right?-3:0,-20,4,3,"#a77356");
      }else if(direction[1]<0){
        fill(-5,-10,10,9,"#503536");fill(-4,-9,8,6,"#976348");
        fill(-3,-8,6,2,"#c68d5b");fill(-1,-6,2,2,"#f4c377");
      }else fill(-7,-6,3,5,"#775748");
    }
    return z-21;
  }
  function drawCandelabrum(px,py,time,lit,scale=1,target=ctx){
    const ctx=target;
    const fill=(a,b,w,h,color)=>{ctx.fillStyle=color;ctx.fillRect(px+Math.round(a*scale),py+Math.round(b*scale),Math.max(1,Math.round(w*scale)),Math.max(1,Math.round(h*scale)));};
    fill(-8,0,16,3,"#503b43");fill(-6,-3,12,3,"#b68a50");fill(-2,-13,4,12,"#d1a961");
    fill(-9,-12,18,3,"#c49a58");fill(-9,-16,3,7,"#a77b48");fill(6,-16,3,7,"#a77b48");
    for(const dx of [-8,0,8]){
      const top=dx===0?-23:-19;
      fill(dx-2,top,4,7,"#ead3a6");fill(dx-1,top-2,2,2,"#5d4141");
      if(lit){const flicker=Math.sin(time/130+dx)>0?1:0;fill(dx-2,top-7-flicker,4,5+flicker,"#eeb05b");fill(dx-1,top-5,2,3,"#fff1b1");}
    }
  }
  function ensureHero(){
    if(heroLayer)return;
    heroLayer=document.createElement("canvas");heroLayer.width=48;heroLayer.height=48;
    heroLayer.className="hero-sprite";heroLayer.setAttribute("aria-hidden","true");
    heroCtx=heroLayer.getContext("2d",{willReadFrequently:true});
    canvas.parentElement.appendChild(heroLayer);
    thoughtLayer=document.createElement("p");thoughtLayer.className="hero-thought";thoughtLayer.hidden=true;thoughtLayer.setAttribute("aria-live","polite");canvas.parentElement.appendChild(thoughtLayer);
  }
  function drawHeldArtifact(id,px,py){
    const fill=(a,b,w,h,color)=>{heroCtx.fillStyle=color;heroCtx.fillRect(px+a,py+b,w,h);};
    if(id===0){fill(-3,-6,6,8,"#a6c8cf");fill(-2,-5,2,4,"#e8f4e3");fill(1,-2,2,4,"#607991");}
    if(id===1){fill(-4,-6,8,7,"#efd9aa");fill(-2,-4,4,1,"#73534a");fill(-2,-2,3,1,"#73534a");}
    if(id===2){fill(-3,-5,6,6,"#d1a15e");fill(-4,-3,8,2,"#b58a54");fill(-1,-6,2,8,"#b58a54");fill(-1,-3,2,2,"#413344");}
    if(id===3){fill(-3,-7,7,6,"#adcedd");fill(-2,-6,4,3,"#d5e8df");fill(-3,-1,2,5,"#b48752");}
    if(id===4){fill(-4,-3,7,5,"#292538");fill(0,-7,3,6,"#383145");fill(2,-7,3,2,"#d6a467");}
  }
  function paintHero(time,falling){
    ensureHero();
    const t=falling?Math.max(0,Math.min(1,(time-introFall.start)/introFall.duration)):1;
    const h=falling?Math.max(0,y-camY-32)*(1-Math.pow(t,1.65)):0;
    heroCtx.setTransform(1,0,0,1,0,0);heroCtx.clearRect(0,0,48,48);
    const headY=drawActor(24,30,time,false,"#6d9a7e",undefined,heroCtx);
    if(!falling&&hasCandelabrum())drawCandelabrum(24+(heading[0]<0?-8:8),24,time,candelabrumLit(),.42,heroCtx);
    if(!falling&&heldArtifactId()!==null)drawHeldArtifact(heldArtifactId(),24+(heading[0]<0?10:-10),25);
    heroLayer.style.width=48/viewWidth()*100+"%";
    heroLayer.style.height=48/viewportHeight*100+"%";
    heroLayer.style.left=(x-camX-24)/viewWidth()*100+"%";
    heroLayer.style.top=(y-h-camY-30)/viewportHeight*100+"%";
    heroLayer.style.transform=falling?"rotate("+((1-t)*720)+"deg)":"none";
    // Sample the shadow mask at the hero's body, including shadows behind furniture.
    const sx=Math.max(0,Math.min(shade.width-1,Math.round((x-camX)*lightScale)));
    const sy=Math.max(0,Math.min(shade.height-1,Math.round((y-h-10-camY)*lightScale)));
    const sampleKey=lightKey+"|"+sx+"|"+sy;
    if(sampleKey!==heroShadeKey){
      heroShade=Array.from(shadeCtx.getImageData(sx,sy,1,1).data);
      heroShadeKey=sampleKey;
    }
    // The carried flame illuminates the carrier even when the head projects over a wall.
    // The wall clipping applies to the ground, not to the sprite above that ground.
    const ownLight=!falling&&(candelabrumLit()||hasInnerLight());
    const sa=ownLight?26:Math.min(heroShade[3],maskAlpha(x,y-h),maskAlpha(x,y-h-5));
    heroCtx.globalCompositeOperation="source-atop";
    const brightness=Math.max(.15,Math.min(1.35,preferences.brightness/100));
    if(brightness<1){
      heroCtx.fillStyle="rgba(0,0,0,"+(1-brightness)+")";heroCtx.fillRect(0,0,48,48);
    }else if(brightness>1){
      heroCtx.fillStyle="rgba(255,230,200,"+((brightness-1)*.18)+")";heroCtx.fillRect(0,0,48,48);
    }
    heroCtx.fillStyle="rgba(0,0,0,"+(sa/255)+")";
    heroCtx.fillRect(0,0,48,48);
    heroCtx.globalCompositeOperation="source-over";
    heroLayer.style.opacity="1";
    heroLayer.hidden=false;
    const line=falling?"":currentThought();
    if(thoughtLayer.textContent!==line)thoughtLayer.textContent=line;
    thoughtLayer.hidden=!line;
    if(line){
      // Same sprite origin and animated crown, including walk and idle frames.
      thoughtLayer.style.left=(x-camX)/viewWidth()*100+"%";
      thoughtLayer.style.top=(y-h-camY-30+headY)/viewportHeight*100+"%";
      thoughtLayer.style.opacity=String(thoughtOpacity());
    }else thoughtLayer.style.opacity="0";
    if(falling&&t>=1)completeIntroFall();
  }
  function schedule(){if(enabled&&!raf)raf=requestAnimationFrame(tick);}
  function redraw(){if(!enabled||!scene)return;lightKey="";heroShadeKey="";lastReportKey="";schedule();}
  function startWatchdog(){
    if(watchdog)clearInterval(watchdog);
    watchdog=setInterval(()=>{
      if(!enabled||document.hidden||painting)return;
      if(performance.now()-lastPaint>180){
        if(raf)cancelAnimationFrame(raf);raf=0;tick(performance.now());
      }
    },120);
  }
  function tick(time,paintOnly=false) {
    raf=0;if(!enabled||painting)return;
    painting=true;lastPaint=performance.now();
    try{
    const dt=lastTime?Math.min(.04,(time-lastTime)/1000):.016;lastTime=time;
    if(!paintOnly&&allowed())updatePanic(dt,!candelabrumLit()&&maskAlpha(x,y)<160);
    const oldX=x,oldY=y;
    if(!paintOnly&&allowed()){
      const vector=[...keys].map(k=>travelKeys[k]).reduce(([a,b],[dx,dy])=>[a+dx,b+dy],[0,0]);
      const length=Math.hypot(...vector);
      if(length){
        path=[];
        const nx=x+vector[0]/length*145*dt, ny=y+vector[1]/length*145*dt;
        if(canStand(nx,y))x=nx;
        if(canStand(x,ny))y=ny;
        heading=vector;
      }else if(path.length){
        const [px,py]=path[0], dx=px-x,dy=py-y,distance=Math.hypot(dx,dy);
        if(distance>0)heading=[dx,dy];
        const nx=distance<=200*dt?px:x+dx/distance*200*dt,ny=distance<=200*dt?py:y+dy/distance*200*dt;
        if(canStand(nx,ny)){x=nx;y=ny;if(distance<=200*dt)path.shift();}else path=[];
      }
    }
    walking=Math.hypot(x-oldX,y-oldY)>.01;gait=walking?gait+Math.hypot(x-oldX,y-oldY)*.18:0;
    centerCamera(false,dt);
    const shakeTarget=reduced.matches||!allowed()?0:Math.pow(Math.max(0,Math.min(1,((state.panic??0)-55)/45)),1.6)*2.1;
    shakeStrength+=(shakeTarget-shakeStrength)*(1-Math.exp(-7*Math.max(0,dt)));
    if(shakeStrength<.015)shakeStrength=0;
    shakeX=shakeStrength*(.65*Math.sin(time*.037)+.35*Math.sin(time*.061));
    shakeY=shakeStrength*(.7*Math.sin(time*.043)+.3*Math.cos(time*.071));
    camX+=shakeX;camY+=shakeY;
    ctx.setTransform(1,0,0,1,0,0);
    ctx.fillStyle="#000";ctx.fillRect(0,0,canvas.width,canvas.height);
    ctx.save();ctx.setTransform(renderScale,0,0,renderScale,0,0);
    ctx.translate(-camX,-camY);
    ctx.drawImage(scene.art,0,0);
    if(candelabrumLit()||hasInnerLight()){
      const glow=ctx.createRadialGradient(x,y-10,0,x,y-10,41);
      glow.addColorStop(0,hasInnerLight()?"#fff8b54d":"#ffb7512e");
      glow.addColorStop(1,"#fac16c00");
      ctx.fillStyle=glow;ctx.fillRect(x-41,y-51,82,82);
    }
    const at=allowed()?closest():undefined;
    // Never leave an unmasked frame on the visible canvas when crossing a doorway.
    const pendingDoor=allowed()&&(x!==oldX||y!==oldY)&&threshold(at)?at:null;
    for(const p of scene.points){
      if(p.candelabrum&&hasCandelabrum())continue;
      if(p.npc){
        if(p===at&&candelabrumLit()){
          ctx.strokeStyle="#ffe3a2";ctx.lineWidth=1;
          ctx.beginPath();ctx.ellipse(p.x,p.y-1,12,5,0,0,Math.PI*2);ctx.stroke();
        }
        drawActor(p.x,p.y-6,time,true,p.color,p.hair);
      }
      if(p.artifact){
        const bob=reduced.matches?0:Math.round(Math.sin(time/300)*2);
        ctx.fillStyle="#674b48";ctx.fillRect(p.x-8,p.y+1,16,3);
        ctx.save();ctx.translate(p.x,p.y-10+bob);
        const pixel=(a,b,w,h,c)=>{ctx.fillStyle=c;ctx.fillRect(a,b,w,h);};
        const gold="#ffd083",shade="#744133";
        if(active===0){
          for(let i=0;i<12;i++)pixel(-5+Math.floor(i/2),i-6,10-Math.floor(i*.75),1,i%6<2?"#effaff":"#88bed4");
        }else if(active===1){
          pixel(-7,-5,14,11,shade);pixel(-6,-4,12,9,"#fff0bd");
          for(const v of [-2,0,2])pixel(-4,v,v===2?5:8,1,shade);
        }else if(active===2){
          for(let i=0;i<8;i++){ctx.rotate(Math.PI/4);pixel(-2,-7,4,4,gold);}
          pixel(-4,-4,8,8,gold);pixel(-2,-2,4,4,shade);
        }else if(active===3){
          ctx.rotate(-.72);pixel(-1,1,3,9,gold);ctx.rotate(.72);
          ctx.beginPath();ctx.arc(-2,-2,5,0,Math.PI*2);ctx.fillStyle="#9bd5ea";ctx.fill();
          ctx.strokeStyle=gold;ctx.stroke();pixel(-5,-5,3,2,"white");
        }else{
          pixel(-7,0,12,5,"#16132a");pixel(2,-6,3,8,"#16132a");pixel(4,-6,4,2,gold);
          pixel(-5,1,6,2,"#5b5774");pixel(2,-6,1,1,"white");
        }
        ctx.restore();
      }
      if(p.lamp&&!p.wallFixture){
        const lit=typeof lampLit==="function"&&lampLit(p);
        ctx.fillStyle=lit?"#fff0b0":"#a88a65";ctx.fillRect(p.x-5,p.y-15,10,8);
        ctx.fillStyle=lit?"#ffcd79":"#615263";ctx.fillRect(p.x-3,p.y-18,6,4);
        ctx.fillStyle="#543a45";ctx.fillRect(p.x-6,p.y-7,12,2);
      }
      if(p===at&&!pendingDoor&&!p.npc) {
        ctx.strokeStyle="#ffe3a2";ctx.lineWidth=2;
        if(p.wall){
          const side=Math.abs(p.wall.turn)===1;
          ctx.strokeRect(p.wall.x-(side?11:27),p.wall.y-(side?27:11),side?22:54,side?54:22);
        }else if(p.hit){
          ctx.strokeRect(p.hit[0]-1,p.hit[1]-1,p.hit[2]+2,p.hit[3]+2);
        }else{
          ctx.beginPath();ctx.ellipse(p.x,p.y-9,17,10,0,0,Math.PI*2);ctx.stroke();
          ctx.fillStyle="#ffe3a2";ctx.fillRect(p.x-2,p.y-27,4,4);
        }
      }
    }
    const falling=canvas.id==="hall-world"&&introFall!==null;
    // Brighten only the underlying artwork, never the darkness mask.
    const brightness=Math.max(.15,Math.min(1.35,preferences.brightness/100));
    if(brightness>1){ctx.globalCompositeOperation="screen";ctx.fillStyle="rgba(255,230,200,"+((brightness-1)*.18)+")";ctx.fillRect(camX,camY,viewWidth(),viewportHeight);ctx.globalCompositeOperation="source-over";}
    if(!falling&&canvas.id==="hall-world"&&time>=introImpact&&time-introImpact<450){
      const t=(time-introImpact)/450;
      ctx.fillStyle="rgba(225,194,155,"+(1-t)+")";
      for(let i=0;i<8;i++){const a=i*Math.PI/4;ctx.fillRect(x+Math.cos(a)*t*28,y+Math.sin(a)*t*12,3,3);}
    }
    // Include the door frames in the mask, independently of floor collision.
    const innerLight=hasInnerLight();
    const sw=Math.max(1,Math.ceil(viewWidth()*lightScale)),sh=Math.max(1,Math.ceil(viewportHeight*lightScale));
    if(shade.width!==sw||shade.height!==sh){shade.width=sw;shade.height=sh;lightKey="";}
    const lights=scene.points.filter(p=>p.candelabrum&&!hasCandelabrum());
    const nextLightKey=[sw,sh,innerLight,Math.round(camX*2),Math.round(camY*2),(innerLight||candelabrumLit())?Math.round(x*2):"-",(innerLight||candelabrumLit())?Math.round(y*2):"-",...lights.map(p=>p.lampKey??"candle")].join("|");
    if(nextLightKey!==lightKey){
    lightKey=nextLightKey;visibilitySamples.clear();
    shadeCtx.setTransform(1,0,0,1,0,0);
    shadeCtx.globalCompositeOperation="source-over";
    shadeCtx.clearRect(0,0,shade.width,shade.height);
    shadeCtx.setTransform(lightScale,0,0,lightScale,-camX*lightScale,-camY*lightScale);
    shadeCtx.fillStyle="#000";
    shadeCtx.fillRect(camX,camY,viewWidth(),viewportHeight);
    shadeCtx.save();shadeCtx.beginPath();
    for(const [left,top,w,h] of scene.floor)shadeCtx.rect(left-8,top-8,w+16,h+16);
    for(const {wall} of scene.points)if(wall){
      const [a,b]=Math.abs(wall.turn)===1?[13,29]:[29,13];
      shadeCtx.rect(wall.x-a,wall.y-b,2*a,2*b);
    }
    shadeCtx.clip();
    // No ambient light: only real sources can remove the opaque black mask.
    shadeCtx.globalCompositeOperation="destination-out";
    function illuminate(px,py,radius){
      // Furniture keeps its movement collision but does not block light.

      const g=shadeCtx.createRadialGradient(px,py,0,px,py,radius);
      g.addColorStop(0,"rgba(0,0,0,1)");
      g.addColorStop(.55,"rgba(0,0,0,.85)");
      g.addColorStop(1,"rgba(0,0,0,0)");
      shadeCtx.fillStyle=g;shadeCtx.fillRect(px-radius,py-radius,radius*2,radius*2);
    }
    for(const p of lights){
      if(p.candelabrum&&!hasCandelabrum())illuminate(p.lightX??p.shelfX,p.lightY??(p.shelfY-21),candelabrumRadius);
    }
    if(innerLight||candelabrumLit())illuminate(x,y,innerLight?95:candelabrumRadius);
    shadeCtx.restore();shadeCtx.globalCompositeOperation="source-over";
    }
    ctx.imageSmoothingEnabled=true;ctx.drawImage(shade,camX,camY,viewWidth(),viewportHeight);ctx.imageSmoothingEnabled=false;
    // Only actual luminous sources remain visible on top of the shadow mask.
    for(const p of scene.points){
      if(p.candelabrum&&!hasCandelabrum())drawCandelabrum(p.shelfX,p.shelfY,time,true,.75);
      if(p.lamp&&lampLit(p)){const lx=p.flameX??p.x,ly=p.flameY??p.y-17;if(maskAlpha(lx,ly)<242){ctx.fillStyle="#fff0b0";ctx.fillRect(lx-2,ly,4,4);}}
    }
    ctx.restore();
    // Lower brightness after masking; higher brightness was applied before masking.
    ctx.setTransform(1,0,0,1,0,0);
    if(brightness<1){ctx.fillStyle="rgba(0,0,0,"+(1-brightness)+")";ctx.fillRect(0,0,canvas.width,canvas.height);}
    paintHero(time,falling);
    if(canvas.id==="world"&&candelabrumLit()&&scene.points.some(p=>p.npc&&Math.hypot(x-p.x,y-p.y)<75&&maskAlpha(p.x,p.y-8)<242))discoverCurrentRoom();
    if(pendingDoor){report?.(x,y,null,null);activate(pendingDoor);return;}
    const anchor=overlay(at),reportKey=[!!currentThought(),at?.name??at?.id??at?.room??at?.to??"",anchor?Math.round(anchor.x*4):"",anchor?Math.round(anchor.y*4):"",at?.lamp?lampLit(at):"",allowed()].join("|");
    if(reportKey!==lastReportKey||time-lastReportTime>150){lastReportKey=reportKey;lastReportTime=time;report?.(x,y,at,anchor);}
    }catch(error){console.error("Game frame:",error);lightKey="";}finally{painting=false;schedule();}
  }
  canvas.addEventListener("pointerdown",event=>{
    if(!enabled||!allowed())return;
    const bounds=canvas.getBoundingClientRect();
    const px=camX+(event.clientX-bounds.left)*viewWidth()/bounds.width,py=camY+(event.clientY-bounds.top)*viewportHeight/bounds.height;
    const point=scene.points.find(p=>{
      if(!pointVisible(p))return false;
      if(p.candelabrum)return !hasCandelabrum()&&(interactionDistance(p,px,py)<5||Math.abs(p.shelfX-px)<20&&Math.abs(p.shelfY-12-py)<28);
      if(p.wall){
        const side=Math.abs(p.wall.turn)===1;
        return Math.abs(p.wall.x-px)<(side?14:26)&&Math.abs(p.wall.y-py)<(side?26:14)||
          Math.abs(p.x-px)<15&&Math.abs(p.y-py)<20;
      }
      if(p.hit||p.supportBlock){
        const [left,top,w,h]=interactionBounds(p);
        return px>=left-4&&px<=left+w+4&&py>=top-4&&py<=top+h+4;
      }
      return Math.abs(p.x-px)<19&&Math.abs(p.y-py)<30;
    });
    aim(point??{x:px,y:py});
    canvas.focus({preventScroll:true});
  });
  window.addEventListener("keydown",event=>{
    if(!enabled||!allowed()||event.ctrlKey||event.metaKey||event.altKey)return;
    if(travelKeys[event.code]){
      event.preventDefault();keys.add(event.code);
    }
    if(["Enter","KeyE"].includes(event.code)&&!event.repeat&&(event.target===canvas||event.target===document.body)){
      const point=closest();if(canInteract(point)){event.preventDefault();activate(point);}
    }
  });
  window.addEventListener("keyup",event=>keys.delete(event.code));
  window.addEventListener("blur",()=>keys.clear());
  if("ResizeObserver" in window)new ResizeObserver(()=>resize(true)).observe(canvas.parentElement);
  return {
    start(next,point) {
      scene=next;shakeStrength=0;walking=false;gait=0;x=point.x;y=point.y;enabled=true;lastTime=0;lightKey="";heroShadeKey="";visibilitySamples.clear();lastReportKey="";lastReportTime=-Infinity;
      if(point.facing)heading=point.facing;
      keys.clear();path=[];
      resize(false);centerCamera(true);const near=allowed()?closest():undefined;report?.(x,y,near,overlay(near));
      if(raf)cancelAnimationFrame(raf);raf=0;ensureHero();startWatchdog();tick(performance.now(),true);
    },
    stop(){enabled=false;keys.clear();cancelAnimationFrame(raf);raf=0;clearInterval(watchdog);watchdog=0;if(heroLayer)heroLayer.hidden=true;if(thoughtLayer){thoughtLayer.hidden=true;thoughtLayer.style.opacity="0";thoughtLayer.textContent="";}},
    pause(){keys.clear();path=[];},
    aim,
    redraw,
    mapScene:()=>scene,
    nearest:()=>enabled&&scene?closest():null,
    use(){if(!enabled||!allowed())return;const item=closest();if(canInteract(item))activate(item);},
    position:()=>({x,y})
  };
}

function ArchiveRoom(canvas, inspect, report, allowed, showsKey, showsArtifact=()=>false) {
  const walker=walkingScene(canvas,p=>inspect(p.id),report,allowed,houseViewHeight,p=>p.id===3);
  let current;
  const cache=[];
  function get(id){return cache[id]??(cache[id]=paintRoom(id));}
  function sceneWithKey(base,id){
    const spot=roomKeySpots[id];
    if(!spot||!showsKey(id))return withArtifact(base,id);
    const point=placeInChamber(spot,chamberMetrics(id).offset);
    const art=document.createElement("canvas");
    art.width=base.art.width;art.height=base.art.height;
    const g=art.getContext("2d");g.drawImage(base.art,0,0);
    const [x,y]=point.hit;
    g.fillStyle="#f6cf86";g.fillRect(x,y+3,13,2);g.fillRect(x+10,y+4,2,4);
    g.strokeStyle="#fff0ac";g.strokeRect(x-2,y,6,6);
    return withArtifact({...base,art,points:[...base.points,point]},id);
  }
  function withArtifact(base,id){
    if(!showsArtifact(id))return base;
    const p={id:8,artifact:true,x:base.spawn.x-42,y:base.spawn.y,name:"Философский предмет"};
    return {...base,points:[...base.points,p]};
  }
  return {
    enter(id) {current=get(id);walker.start(sceneWithKey(current,id),current.spawn);},
    refresh(id) {walker.start(sceneWithKey(current,id),walker.position());},
    background:id=>get(id).art,
    nearest:walker.nearest,
    mapScene:walker.mapScene,
    go:walker.aim,
    position:walker.position,
    use:walker.use,
    redraw:walker.redraw,
    stop:walker.stop,
    pause:walker.pause
  };
}

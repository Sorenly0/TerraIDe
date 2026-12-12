"use strict";

const hallDoors = [
  {x:196, room:0, name:"Зеркальная", color:"#ffd096"},
  {x:591, room:1, name:"Библиотека", color:"#badd88"},
  {x:1206, room:2, name:"Часовая", color:"#ff9a74"},
  {x:1698, room:4, name:"Лаборатория", color:"#9fc7ff"},
  {x:2072, room:3, name:"Обсерватория", color:"#efb3ee"}
];
const hallFinds = [
  {x:88, name:"Корабль Тесея", icon:"boat", description:"На модели все доски съёмные. Табличка спрашивает: когда поменяешь последнюю, это будет тот же корабль? Мастер ответил: «Чек всё ещё тот же»."},
  {x:383, name:"Черепаха Зенона", icon:"turtle", description:"Улитка стоит у финиша, а черепаха всё ещё ждёт Ахиллеса. Смотритель объясняет, что Ахиллес занят подсчётом оставшихся половинок дистанции."},
  {x:755, name:"Мозг в колбе", icon:"jar", description:"На стекле записка: «Если мир — симуляция, просьба обновлять его по ночам». Мысленный эксперимент спрашивает, как мы могли бы проверить, что наши ощущения вызваны внешним миром."},
  {x:929, name:"Латунная утка Канта", icon:"duck", description:"С одной стороны игрушка напоминает утку, с другой — кролика. Кант такой рисунок не рисовал. Здесь он напоминает, что одно изображение допускает разные способы его увидеть."},
  {x:1083, name:"Часы без стрелок", icon:"clock", description:"На циферблате написано: «Ничто не происходит без достаточного основания». Ниже дописано: «Кроме переноса дедлайна»."},
  {x:1375, name:"Бритва Оккама", icon:"razor", description:"На футляре: «Если два объяснения работают одинаково хорошо, начни с того, в котором меньше лишних допущений». Коробку с тремя запасными бритвами кто-то убрал."},
  {x:1817, name:"Чёрный лебедь", icon:"swan", description:"Под статуэткой аккуратная подпись «Все лебеди белые». Кто-то добавил карандашом: «Кроме этого. Пожалуйста, исправьте каталог»."},
  {x:1960, name:"Кот на коробке", icon:"cat", description:"Кот спит прямо на закрытой коробке. Табличка предлагает сначала проверить, что именно открытие коробки способно нам сообщить. Кот предлагает оставить всё как есть."}
];
const hallLight={x:2236,name:"Световой фонарь",icon:"light"};

function HouseCorridor(canvas, activate, report, canWalk, isLit) {
  const width=2310, height=270, spawn=900;
  const scene=document.createElement("canvas");
  scene.width=width;scene.height=height;
  const b=scene.getContext("2d"), g=canvas.getContext("2d");
  const stops=[...hallDoors,...hallFinds,hallLight].sort((a,z)=>a.x-z.x);
  const keys=new Set(), reduced=matchMedia("(prefers-reduced-motion: reduce)");
  let x=spawn, camera=0, target=null, interaction=null, running=false, frame=0, last=0, face=1, beat=0, nearest;
  const clamp=(n,min,max)=>Math.max(min,Math.min(max,n));
  const floor=pos=>pos<827?218:pos<900?218-Math.floor((pos-827)/12)*3:pos<1430?200:pos<1580?200-Math.floor((pos-1430)/10)*3:155;
  const zone=pos=>pos<827?"Западное крыло":pos<1430?"Центральная галерея":"Верхнее крыло";
  function box(x,y,w,h,color){b.fillStyle=color;b.fillRect(x,y,w,h);}
  function polygon(points,color){
    b.fillStyle=color;b.beginPath();points.forEach(([x,y],i)=>i?b.lineTo(x,y):b.moveTo(x,y));b.closePath();b.fill();
  }
  function glow(x,y,r,color){
    const grad=b.createRadialGradient(x,y,0,x,y,r);
    grad.addColorStop(0,color);grad.addColorStop(1,"transparent");b.fillStyle=grad;b.fillRect(x-r,y-r,r*2,r*2);
  }
  function pixelLine(x1,y1,x2,y2,color){
    b.strokeStyle=color;b.beginPath();b.moveTo(x1,y1);b.lineTo(x2,y2);b.stroke();
  }
  let seed=8163;
  function rand(n){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return Math.floor(seed/4294967296*n);}
  const wall=b.createLinearGradient(0,0,0,height);
  wall.addColorStop(0,"#1d172b");wall.addColorStop(.51,"#574055");wall.addColorStop(1,"#312536");
  box(0,0,width,height,wall);
  for(let i=0;i<1600;i++)box(rand(width),rand(150),1+rand(5),1,"#e3a88113");
  for(let left=0;left<width;left+=65){
    const f=floor(left);
    box(left,12,2,f-12,"#21192b");box(left+2,12,1,f-12,"#8d637050");
    box(left+7,38,51,92,"#65445920");box(left+8,39,49,1,"#c4987440");
  }
  for(let left=0;left<width;left+=2){
    const y=floor(left);
    box(left,y-48,2,48,"#392937");box(left,y-49,2,2,"#916b61");box(left,y-5,2,5,"#211b2a");
    box(left,y,2,height-y,"#4d363a");
    box(left,y+1,2,1,"#a87c65");
    for(let row=1;row<18;row++){
      const yy=y+row*6;
      box(left,yy,2,1,row%2?"#835740":"#281e2d");
      if((left+row*33)%68<2)box(left,yy,1,5,"#251c28");
    }
    if(left>=828&&left<900||left>=1430&&left<1580)box(left,y-1,2,1,"#c3946d");
    if(left%7===0)box(left,y+10,2,26,"#ad657038");
  }
  box(0,7,width,3,"#81616a");box(0,10,width,2,"#332233");
  for(const left of [24,307,486,694,833,1020,1150,1327,1516,1602,1770,1898,2013,2186,2280]){
    const y=floor(left)-100;
    box(left-1,y-9,2,20,"#ae8059");
    box(left-4,y-10,8,2,"#cf9c66");
    polygon([[left-6,y+7],[left+6,y+7],[left+3,y+13],[left-3,y+13]],"#e8af6b");
    box(left-1,y+3,3,5,"#fff1b2");glow(left,y+7,56,"#e8a95250");
  }
  function windowAt(center) {
    const y=floor(center)-141;
    b.save();b.beginPath();b.moveTo(center-25,y+101);b.lineTo(center-25,y+30);
    b.arc(center,y+30,25,Math.PI,0);b.lineTo(center+25,y+101);b.closePath();b.clip();
    box(center-26,y,52,102,"#45577b");glow(center+12,y+44,38,"#b2bcee65");
    for(let i=0;i<45;i++)box(center-24+rand(48),y+7+rand(87),1,1,"#eed8adb8");
    box(center-1,y,2,102,"#292439");box(center-25,y+52,50,3,"#292439");
    b.restore();box(center-29,y+101,58,4,"#946771");
  }
  for(const center of [282,483,709,1009,1300,1600,1883,2180])windowAt(center);
  function portraitAt(center, color, bust) {
    const y=floor(center)-157;
    box(center-18,y-2,36,49,"#2b2031");
    box(center-16,y,32,45,"#bd8f69");
    box(center-14,y+2,28,41,"#65434d");
    box(center-11,y+4,22,36,"#2c253e");
    glow(center,y+21,16,color+"66");
    polygon([[center-9,y+35],[center-7,y+28],[center-3,y+25],[center+5,y+25],[center+9,y+29],[center+10,y+35]],bust);
    box(center-4,y+14,8,11,color);box(center-5,y+14,4,3,bust);box(center-7,y+16,3,10,bust);
    box(center+1,y+18,1,1,"#443549");box(center-1,y+26,5,2,"#f3d8ae");
    box(center-7,y+44,14,2,"#ead1a3");
  }
  for(const [x,color,bust] of [[97,"#d0a686","#805269"],[390,"#e3b296","#54567c"],[824,"#e2b08b","#76664c"],[939,"#d1a99a","#574f73"],[1390,"#d4b58f","#6f795b"],[1739,"#e6b6aa","#6c5077"],[1965,"#d8b4a1","#5c6383"]])portraitAt(x,color,bust);
  for(const [left,right,color] of [[284,513,"#925c65"],[912,1135,"#805966"],[1618,1928,"#685c88"]]){
    const y=floor(left)+24;
    polygon([[left,y],[right,y],[right+14,y+16],[left-13,y+16]],"#33263a");
    polygon([[left+4,y+2],[right-4,y+2],[right+7,y+14],[left-6,y+14]],color);
    for(let dx=left+10;dx<right-4;dx+=18)polygon([[dx-5,y+8],[dx,y+4],[dx+5,y+8],[dx,y+12]],"#c69782");
  }
  for(const [a,z] of [[836,900],[1438,1580]]){
    pixelLine(a,floor(a)-31,z,floor(z)-31,"#b28d75");pixelLine(a,floor(a)-27,z,floor(z)-27,"#67504f");
    for(let px=a;px<z;px+=14)box(px,floor(px)-30,3,30,"#ad8265");
  }
  for(const door of hallDoors){
    const x=door.x,y=floor(x);
    b.save();b.beginPath();b.moveTo(x-32,y);b.lineTo(x-32,y-68);b.arc(x,y-68,32,Math.PI,0);b.lineTo(x+32,y);b.closePath();b.clip();
    box(x-34,y-102,68,103,door.color);box(x-28,y-96,56,96,"#332844");box(x-24,y-89,48,89,"#513947");
    box(x-1,y-87,2,88,"#291f2f");
    for(const dx of [-20,6]){
      box(x+dx,y-73,14,26,door.color+"80");box(x+dx+2,y-71,10,22,"#2e273e");box(x+dx,y-37,14,22,door.color+"65");box(x+dx+2,y-35,10,18,"#2e273e");
    }
    box(x-7,y-45,4,4,door.color);box(x+4,y-45,4,4,door.color);
    b.restore();box(x-38,y-2,76,4,door.color+"a0");box(x-34,y+2,68,3,"#251d26");
    glow(x,y-82,37,door.color+"25");
    box(x-29,y-112,58,13,"#261c31");
    b.fillStyle=door.color;b.font="7px Arial";b.textAlign="center";b.fillText(door.name,x,y-103);
  }
  function ornament(item) {
    const x=item.x,y=floor(x)-31,c="#edc58b", s="#a27178";
    box(x-15,y+9,30,4,"#b88a65");box(x-12,y+13,24,14,"#553a42");box(x-15,y+27,30,4,"#936b5b");
    if(item.icon==="boat"){polygon([[x-14,y-1],[x+16,y-1],[x+9,y+8],[x-9,y+8]],s);box(x,y-23,1,22,c);polygon([[x-2,y-21],[x-13,y-4],[x-2,y-4]],"#ddad95");polygon([[x+2,y-18],[x+11,y-5],[x+2,y-5]],c);}
    if(item.icon==="turtle"){box(x-10,y-5,15,9,"#82945f");box(x-6,y-9,8,4,"#b7ad6f");box(x+4,y-3,8,4,"#c0b879");box(x-10,y+4,3,3,c);box(x+2,y+4,3,3,c);}
    if(item.icon==="jar"){box(x-11,y-21,22,27,"#829b9c65");box(x-11,y-22,22,3,c);box(x-11,y+5,22,2,c);box(x-5,y-12,12,9,"#dd9caa");box(x-2,y-16,6,4,"#dda0af");}
    if(item.icon==="duck"){box(x-10,y-4,22,10,c);box(x+3,y-13,8,10,c);box(x+9,y-9,6,3,"#c5835d");box(x+5,y-11,1,2,"#49364a");}
    if(item.icon==="clock"){box(x-11,y-18,22,24,c);box(x-9,y-15,18,16,"#e1c8a4");box(x-1,y-8,2,2,"#5e3e4c");box(x-2,y+1,4,6,s);}
    if(item.icon==="razor"){polygon([[x-11,y+1],[x+14,y-9],[x+13,y-3],[x-8,y+5]],"#b5c2c7");box(x-13,y+2,14,4,c);}
    if(item.icon==="swan"){box(x-14,y-4,23,9,"#211c2d");box(x+4,y-21,5,17,"#22192a");box(x+1,y-21,9,5,"#22192a");box(x-3,y-19,6,2,"#c5746a");}
    if(item.icon==="cat"){box(x-11,y,22,8,s);box(x-12,y-8,20,8,"#bd8e71");box(x+3,y-13,10,7,"#bd8e71");box(x+3,y-16,3,4,c);box(x+10,y-16,3,4,c);}
    if(item.icon==="light"){box(x-8,y-16,16,23,c);box(x-6,y-13,12,17,"#6c4964");polygon([[x-4,y-16],[x+4,y-16],[x,y-22]],c);}
  }
  [...hallFinds,hallLight].forEach(ornament);
  const sprite=[
    "     hhhh     ","    hhhhhhh   ","   hhwwwhhhh  ","   hhsssshh   ","   hssesss    ","    sssss     ",
    "   jjcscjj    ","  jjjccjjjj   ","  jkjccjkjj   ","  ssjbbjjs    ","   jjbbjj     ","   jkkbkk     ","   kkk kk     ","   kk  kk     "
  ];
  const colors={h:"#3c2d25",w:"#986648",s:"#e3b784",e:"#372e25",j:"#718a76",c:"#cfb991",b:"#9e6946",k:"#384947"};
  function actor(screenX,y,moving) {
    const bounce=moving&&!reduced.matches?Math.round(Math.sin(beat)):0;
    g.fillStyle="#1d1a2375";g.beginPath();g.ellipse(screenX,y,11,3,0,0,Math.PI*2);g.fill();
    sprite.forEach((row,j)=>[...row].forEach((letter,i)=>{
      if(letter===" ")return;
      g.fillStyle=colors[letter];g.fillRect(screenX-9+(face>0?i:13-i)*1.3,y-28+j*2+bounce,1.6,2.2);
    }));
  }
  function size() {
    if(!running)return;
    const bounds=canvas.getBoundingClientRect();
    const w=clamp(Math.round(bounds.width/Math.max(bounds.height,1)*height),150,1000);
    if(canvas.width!==w)canvas.width=w;
    camera=clamp(x-w/2,0,width-w);
  }
  function nearby(){
    return stops.find(item=>Math.abs(item.x-x)<=24);
  }
  function draw(now) {
    frame=0;
    if(!running)return;
    const dt=last?Math.min(.04,(now-last)/1000):.016;last=now;
    const old=x;
    if(canWalk()){
      const direction=Number(keys.has("ArrowRight")||keys.has("KeyD"))-Number(keys.has("ArrowLeft")||keys.has("KeyA"));
      if(direction){target=null;interaction=null;x+=direction*220*dt;}
      else if(target!==null){
        const diff=target-x, distance=290*dt;
        x+=Math.sign(diff)*Math.min(Math.abs(diff),distance);
        if(x===target){
          const at=interaction;target=null;interaction=null;
          if(at){activate(at);if(!running)return;}
        }
      }
      x=clamp(x,24,width-24);
    }
    if(x!==old){face=Math.sign(x-old);beat+=dt*18;}
    const desired=clamp(x-canvas.width/2,0,width-canvas.width);
    camera=reduced.matches?desired:camera+(desired-camera)*Math.min(dt*11,1);
    g.drawImage(scene,Math.round(camera),0,canvas.width,height,0,0,canvas.width,height);
    actor(Math.round(x-camera),floor(x)+13,x!==old);
    const at=nearby();
    if(at!==nearest){nearest=at;report(zone(x),at);}
    for(const item of stops){
      const px=Math.round(item.x-camera), py=floor(item.x) - (item.room!==undefined?120:64);
      if(px<0||px>canvas.width)continue;
      if(item===hallLight&&isLit()){
        const lamp=g.createRadialGradient(px,py+16,2,px,py+16,32);
        lamp.addColorStop(0,"#ffe3a9d0");lamp.addColorStop(1,"#ffcf8300");
        g.fillStyle=lamp;g.fillRect(px-32,py-16,64,64);
      }
      g.fillStyle=item.color??"#f5cd93";g.fillRect(px-1,py-2,3,3);
      if(at===item){g.fillRect(px-5,py+3,11,1);g.fillRect(px,py+2,1,5);}
    }
    frame=requestAnimationFrame(draw);
  }
  function go(position,item=null){
    if(!running||!canWalk())return;
    target=clamp(position,24,width-24);interaction=item;keys.clear();
  }
  canvas.addEventListener("pointerdown",e=>{
    const bounds=canvas.getBoundingClientRect();
    const px=camera+(e.clientX-bounds.left)*canvas.width/bounds.width;
    const py=(e.clientY-bounds.top)*height/bounds.height;
    const item=stops.find(stop=>Math.abs(stop.x-px)<(stop.room!==undefined?34:23)&&py>floor(stop.x)-(stop.room!==undefined?130:62)&&py<floor(stop.x)+20);
    go(item?.x??px,item??null);
    canvas.focus({preventScroll:true});
  });
  const movement=["ArrowLeft","ArrowRight","KeyA","KeyD"];
  window.addEventListener("keydown",e=>{
    if(!running||!canWalk()||e.altKey||e.metaKey||e.ctrlKey)return;
    if(movement.includes(e.code)){e.preventDefault();keys.add(e.code);}
    if(["Enter","KeyE"].includes(e.code)&&!e.repeat&&(e.target===canvas||e.target===document.body)){
      const item=nearby();
      if(item){e.preventDefault();activate(item);}
    }
  });
  window.addEventListener("keyup",e=>keys.delete(e.code));
  window.addEventListener("blur",()=>keys.clear());
  if("ResizeObserver" in window)new ResizeObserver(size).observe(canvas);
  return {
    start(position=x) {
      x=clamp(position,24,width-24);running=true;nearest=undefined;target=null;interaction=null;last=0;
      size();report(zone(x),nearby());
      if(!frame)frame=requestAnimationFrame(draw);
    },
    stop() {running=false;keys.clear();cancelAnimationFrame(frame);frame=0;},
    pause(){keys.clear();target=null;interaction=null;},
    go,
    use(){const item=nearby();if(item)activate(item);},
    reset(){x=spawn;},
    position:()=>x,
    spawn
  };
}

"use strict";

function housePainter(width,height) {
  const art=document.createElement("canvas");art.width=width;art.height=height;
  const g=art.getContext("2d");
  let seed=79;
  function rand(n){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return Math.floor(seed/4294967296*n);}
  function rect(x,y,w,h,c){g.fillStyle=c;g.fillRect(x,y,w,h);}
  function line(x,y,a,b,c){g.strokeStyle=c;g.beginPath();g.moveTo(x,y);g.lineTo(a,b);g.stroke();}
  function oval(x,y,rx,ry,c){g.fillStyle=c;g.beginPath();g.ellipse(x,y,rx,ry,0,0,Math.PI*2);g.fill();}
  function ring(x,y,r,c){g.strokeStyle=c;g.beginPath();g.arc(x,y,r,0,Math.PI*2);g.stroke();}
  function light(x,y,r,c){
    const glow=g.createRadialGradient(x,y,1,x,y,r);glow.addColorStop(0,c);glow.addColorStop(1,"transparent");
    g.fillStyle=glow;g.fillRect(x-r,y-r,r*2,r*2);
  }
  function text(x,y,value,color="#f3d1a0",size=10){
    g.fillStyle=color;g.font=size+"px Georgia";g.textAlign="center";g.fillText(value,x,y);
  }
  function boards(x,y,w,h,colors,tile=false){
    rect(x,y,w,h,colors[0]);
    for(let row=0;row<(h/10);row++){
      const top=y+row*10;
      for(let left=x;left<x+w;){
        const step=Math.min(tile?20:24+rand(37),x+w-left);
        rect(left,top,step,Math.min(10,y+h-top),colors[1+rand(colors.length-1)]);
        rect(left,top,step,1,"#281f3060");rect(left,top,1,Math.min(10,y+h-top),"#211b2860");
        if(step>12)rect(left+4,top+3,step-8,1,"#efd29c20");
        left+=step;
      }
    }
  }
  function carpet(x,y,w,h,c,edge){
    rect(x-2,y-2,w+4,h+4,"#211829");rect(x,y,w,h,c);
    g.strokeStyle=edge;g.strokeRect(x+4,y+4,w-8,h-8);g.strokeRect(x+8,y+8,w-16,h-16);
    for(let a=x+18;a<x+w-12;a+=12){
      for(let b=y+17;b<y+h-10;b+=12){
        line(a-3,b,a,b-3,edge);line(a,b-3,a+3,b,edge);line(a+3,b,a,b+3,edge);line(a,b+3,a-3,b,edge);
      }
    }
  }
  function cabinet(x,y,w,h,palette) {
    rect(x+3,y+4,w,h,"#21172998");rect(x,y,w,h,palette[0]);
    rect(x+2,y+2,w-4,h-4,palette[1]);
    rect(x+2,y+2,w-4,1,palette[2]);
    if(h>=25){
      rect(x+2,y+h-8,w-4,6,"#21162890");
      rect(x+2,y+h-9,w-4,1,palette[2]);
      for(const u of [.25,.75])rect(x+Math.round(w*u)-2,y+h-6,4,2,"#ebbf82");
    }
  }
  return {art,g,rand,rect,line,oval,ring,light,text,boards,carpet,cabinet};
}

const roomStyles=[
  {base:["#4b3542","#654953","#7a555f","#855d67"],cloth:"#734658",trim:"#f0b98b",name:"ЗЕРКАЛЬНАЯ"},
  {base:["#293c35","#39584a","#496751","#58765c"],cloth:"#304b3f",trim:"#b2ce89",name:"БИБЛИОТЕКА"},
  {base:["#483031","#62413c","#754937","#875341"],cloth:"#743e3e",trim:"#f2ac77",name:"ЧАСОВАЯ"},
  {base:["#36324a","#443c63","#554570","#634d78"],cloth:"#463a64",trim:"#edb5dd",name:"ОБСЕРВАТОРИЯ"},
  {base:["#293d52","#35526a","#40617b","#4d7389"],cloth:"#2b5064",trim:"#9dddff",name:"ЛАБОРАТОРИЯ"}
];

const chamberLayouts=[
  {width:760,height:500},
  {width:1040,height:500},
  {width:760,height:600},
  {width:1040,height:620},
  {width:820,height:460},
  {width:940,height:540}
];

function chamberMetrics(id) {
  const size=chamberLayouts[id]??chamberLayouts[0];
  return {
    size,
    offset:{
      x:Math.round((size.width-540)/2),
      y:Math.round((size.height-280)/2)
    }
  };
}
function placeInChamber(point,offset) {
  const {x,y}=offset;
  const hit=point.hit;
  return {...point,x:point.x+x,y:point.y+y,...(hit?{hit:[hit[0]+x,hit[1]+y,hit[2],hit[3]]}:{})};
}
const roomKeySpots=[
  {id:6,x:410,y:195,hit:[426,184,18,10]},
  {id:6,x:410,y:200,hit:[426,189,18,10]},
  {id:6,x:430,y:200,hit:[446,187,18,10]}
];

function chamberShell(p, base, trim, name, southEntrance, size) {
  const {width,height}=size, center=width/2;
  const y=southEntrance?height-20:20, facing=southEntrance?[0,-1]:[0,1];
  p.rect(0,0,width,height,"#1c1627");
  p.rect(13,13,width-26,height-26,trim+"75");
  p.boards(20,20,width-40,height-40,base);
  p.rect(20,20,width-40,10,base[0]);
  p.rect(20,height-30,width-40,10,base[0]);
  for(const x of [38,width-38]){
    p.rect(x-7,36,14,height-72,base[0]);
    p.line(x,40,x,height-40,trim+"70");
    for(const pos of [0.15,0.38,0.62,0.85].map(part=>Math.round(height*part))) {
      p.oval(x,pos,5,3,trim);
    }
  }
  // Inlaid frames and corner ornaments are flat wall decorations.
  for(const yy of [Math.round(height*.24),Math.round(height*.76)])for(const xx of [25,width-25]){
    p.rect(xx-3,yy-12,6,24,base[0]);p.rect(xx-2,yy-10,4,20,trim);p.rect(xx-1,yy-7,2,14,base[2]);
  }
  // Room names appear in the interface only after discovering the room.
  p.rect(center-24,y-7,48,14,"#261d2e");
  p.rect(center-18,y-4,36,8,trim);
  for(const dx of [-22,18])p.rect(center+dx,y-7,4,14,"#ac8267");
  for(let i=0;i<5;i++)p.rect(center-i,y+(southEntrance?1:-1)*(3-i),2*i+1,1,"#342438");
  return {
    art:p.art,floor:[[20,20,width-40,height-40]],blocks:[],
    points:[{id:3,x:center,y:y+facing[1]*23,wall:{x:center,y,turn:southEntrance?2:0}}],
    spawn:{x:center,y:y+facing[1]*50,facing}
  };
}

function decorateChamber(p,scene,id,size,trim,base) {
  const {width:w,height:h}=size;
  const {rect,oval,ring,line,light,carpet,cabinet,g}=p;
  const accent=["#c68b67","#a4bf80","#d8a36e","#c0a3de","#84bfd4","#e8bd7d"][id];
  const wood=["#352737",base[2],trim];
  function stand(x,y,bw,bh){cabinet(x,y,bw,bh,wood);scene.blocks.push([x,y,bw,bh]);}
  function plant(x,y) {
    oval(x+2,y+5,16,10,"#21182980");oval(x,y+3,11,8,"#a16a51");oval(x,y,10,6,"#60433e");
    for(let i=0;i<7;i++){const a=i*Math.PI*2/7,lx=x+Math.cos(a)*10,ly=y-9+Math.sin(a)*8;line(x,y,lx,ly,"#6b9561");oval(lx,ly,5,3,i%2?"#789c6b":"#9dba79");}
    scene.blocks.push([x-12,y-17,24,29]);
  }
  function candle(x,y){oval(x,y+4,6,3,"#a87d58");rect(x-3,y-5,6,9,"#76939a");rect(x-2,y-7,4,3,"#b58d67");}
  function book(x,y,color){rect(x,y,14,9,"#291f2b");rect(x+1,y+1,12,7,color);rect(x+10,y+2,3,5,"#e2ca9c");}
  function gear(x,y,r){oval(x,y,r,r,"#735440");ring(x,y,r,accent);ring(x,y,r*.54,"#e5bf80");for(let i=0;i<10;i++){const a=i*Math.PI/5;oval(x+Math.cos(a)*r,y+Math.sin(a)*r,2,2,accent);}oval(x,y,3,3,base[0]);}
  function star(x,y,r){line(x-r,y,x+r,y,accent);line(x,y-r,x,y+r,accent);oval(x,y,2,2,"#f7e3b2");}
  function display(x,y) {
    stand(x,y,54,38);
    if(id===0){oval(x+27,y+18,18,14,"#70495c");oval(x+27,y+18,15,11,"#c0a2b3");line(x+15,y+20,x+33,y+10,"#fbe1d6");line(x+21,y+25,x+36,y+17,"#e4c4ca");}
    else if(id===1){for(let i=0;i<6;i++)rect(x+5+i*7,y+6,5,24,["#c89568","#a7b67c","#bd7b78","#9997b4"][i%4]);line(x+4,y+29,x+50,y+29,accent);}
    else if(id===2){gear(x+18,y+18,10);gear(x+37,y+23,8);}
    else if(id===3){rect(x+5,y+5,44,28,"#28263b");ring(x+27,y+19,10,accent);for(const [dx,dy] of [[10,9],[18,26],[28,11],[43,19]])star(x+dx,y+dy,3);line(x+10,y+9,x+28,y+11,accent);line(x+28,y+11,x+43,y+19,accent);}
    else if(id===4){for(let i=0;i<3;i++){const px=x+12+i*15;rect(px-3,y+8,6,12,"#d4e4cb");oval(px,y+23,6,7,["#6bb7c1","#b293c6","#a7be80"][i]);oval(px,y+19,4,3,"#f3e8c0");}rect(x+5,y+31,44,3,"#c7ab8a");}
    else{oval(x+27,y+21,13,11,"#b78d59");oval(x+27,y+17,8,7,"#ffdf9a");}
  }
  const rugColor=["#693c51","#364b3c","#66403b","#40345e","#304a60","#634350"][id];
  for(const x of [75,w-119])carpet(x,Math.round(h*.32),44,Math.round(h*.36),rugColor,trim+"70");
  for(const x of [60,w-114])for(const y of [62,h-112])display(x,y);
  for(const x of [60,w-60]){plant(x,Math.round(h*.45));plant(x,Math.round(h*.67));}
  for(const cx of [Math.round(w*.29),Math.round(w*.71)]) {
    const x=cx-38,y=43;stand(x,y,76,34);
    if(id===2){gear(x+20,y+17,10);gear(x+43,y+17,12);candle(x+65,y+21);}
    else if(id===3){rect(x+5,y+5,66,24,"#242438");for(let j=0;j<7;j++)star(x+9+j*9,y+8+(j*13)%18,3);ring(x+37,y+17,10,accent);}
    else if(id===4){for(let j=0;j<4;j++){rect(x+8+j*15,y+7,5,18,"#c8d6d3");rect(x+8+j*15,y+18,5,7,["#90d9d3","#cfa5b7","#9dc88a"][j%3]);}line(x+5,y+26,x+70,y+26,accent);}
    else{book(x+7,y+8,accent);book(x+25,y+15,"#ac7965");book(x+44,y+7,"#8e9b9d");candle(x+66,y+23);}
  }
  for(const cx of [Math.round(w*.29),Math.round(w*.71)]) {
    const x=cx-35,y=h-84;stand(x,y,70,29);candle(x+12,y+16);candle(x+58,y+16);
    if(id===0){oval(x+35,y+15,13,9,"#ceafbb");ring(x+35,y+15,10,accent);}
    else if(id===2)gear(x+35,y+14,9);
    else if(id===3)star(x+35,y+14,8);
    else if(id===4){oval(x+35,y+15,9,7,"#9ed0c8");rect(x+32,y+4,6,9,"#c9e6d7");}
    else book(x+28,y+11,accent);
  }
  for(const x of [Math.round(w*.18),Math.round(w*.82)])for(const y of [Math.round(h*.28),Math.round(h*.72)]) {
    g.save();g.globalAlpha=.6;ring(x,y,12,accent);ring(x,y,17,accent);
    for(let j=0;j<4;j++){const a=j*Math.PI/2;line(x+Math.cos(a)*5,y+Math.sin(a)*5,x+Math.cos(a)*16,y+Math.sin(a)*16,accent);}g.restore();
  }
}

function paintFinalRoom() {
  const {size,offset}=chamberMetrics(5);
  const p=housePainter(size.width,size.height);
  const base=["#493a35","#685141","#795c4a","#86654f"];
  const scene=chamberShell(p,base,"#f0ba71","ЗАЛ ПРОСВЕТЛЕНИЯ",true,size);
  decorateChamber(p,scene,5,size,"#f0ba71",base);
  p.g.save();p.g.translate(offset.x,offset.y);
  p.carpet(140,62,260,170,"#624050","#c0986e");
  for(const x of [70,474])for(const y of [63,122,182,231]){
    p.oval(x,y,8,5,"#ad7954");p.oval(x,y-1,4,4,"#ffe2a0");
  }
  for(const r of [25,43,52])p.ring(270,104,r,"#f4cc83");
  for(let i=0;i<5;i++){
    const a=(i/5)*Math.PI*2-Math.PI/2;
    const x=270+42*Math.cos(a),y=104+42*Math.sin(a);
    p.oval(x,y,5,5,"#ffe1a4");
  }
  
  p.cabinet(245,88,50,34,["#2a2131","#a77962","#ffda97"]);
  p.text(270,105,"✷","#ffe4a9",16);
  p.g.restore();
  scene.blocks.push([245+offset.x,88+offset.y,50,34]);
  scene.points.push(placeInChamber({id:5,x:270,y:150,hit:[245,88,50,34]},offset));
  return scene;
}
function paintRoom(id) {
  if(id===5)return paintFinalRoom();

  const {size,offset}=chamberMetrics(id);
  const p=housePainter(size.width,size.height), {g,rect,oval,ring,light,line,text,boards,carpet,cabinet}=p;
  const {base,cloth,trim,name}=roomStyles[id];
  const scene=chamberShell(p,base,trim,name,id!==4,size);
  decorateChamber(p,scene,id,size,trim,base);
  const blocks=scene.blocks;
  g.save();g.translate(offset.x,offset.y);
  const color=["#875070","#3c3440","#a65a4e","#9373aa","#5b8ea9"][id];
  const tableTargets=[
    {x:130,y:194,hit:[40,174,80,40]},
    {x:130,y:170,hit:[40,130,80,60]},
    {x:110,y:198,hit:[40,178,60,40]},
    {x:324,y:116,hit:[230,96,80,40]},
    {x:270,y:90,hit:[160,60,100,60]}
  ];
  const points=[
    {id:0,...tableTargets[id]},
    {id:2,x:[390,410,390,410,390][id],y:[130,130,150,130,130][id],npc:true,color,hair:["#382638","#241b24","#b5a4a0","#d1b4a6","#c5afa3"][id]}
  ];
  const furniture=(x,y,w,h)=>{
    blocks.push([x+offset.x,y+offset.y,w,h]);
    cabinet(x,y,w,h,["#30243a",base[2],trim]);
  };
  if(id===0){
    carpet(137,100,260,108,cloth,trim+"80");
    for(const x of [40,120,400,460]){
      furniture(x,45,40,40);oval(x+20,62,14,11,"#9b7499");oval(x+20,61,11,8,"#d7b5bb");
      line(x+13,62,x+24,54,"#ffe5d9");
    }
    furniture(40,174,80,40);oval(74,190,22,12,"#704056");oval(74,189,21,11,"#deb076");
    oval(74,189,18,9,"#8197b6");oval(75,187,16,6,"#b1c3d8");
    line(62,190,72,182,"#fff5d9");line(67,192,78,183,"#fff5d9");
    rect(100,185,10,15,"#392139");rect(104,184,2,12,"#edc887");oval(105,184,4,3,"#cd5d4e");
    furniture(420,174,80,40);oval(459,190,24,10,"#af819d");
  }else if(id===1){
    for(const x of [40,140,240,340,440]){
      furniture(x,54,60,40);
      for(let i=0;i<8;i++)rect(x+3+i*7,61,5,19,["#d4a56b","#b6c67a","#c47a72","#9798ae"][i%4]);
    }
    carpet(186,104,167,103,cloth,trim+"80");
    furniture(40,130,80,60);furniture(420,175,80,40);
    for(const [x,y] of [[55,150],[445,191]])for(let i=0;i<4;i++)rect(x+i*8,y+i*2,15,10,"#d4bd89");
  }else if(id===2){
    carpet(154,125,216,97,cloth,trim+"80");
    for(const [x,y,r] of [[80,64,27],[150,75,22],[270,80,33],[430,75,27]]){
      furniture(Math.floor((x-r)/20)*20,40,x===270?80:60,60);ring(x,y,r*.64,trim);ring(x,y,r*.45,"#d0a979");
      for(let j=0;j<12;j++){const a=j*Math.PI/6;oval(x+Math.cos(a)*r*.57,y+Math.sin(a)*r*.57,2,2,trim);}
      line(x,y,x+r*.37,y-5,trim);line(x,y,x-5,y-r*.32,"#ffe2b7");
    }
    furniture(40,178,60,40);furniture(440,178,60,40);
    for(const xx of [52,70,88]){
      rect(xx-5,201,11,3,"#b78c60");rect(xx-1,190,3,11,"#e6c180");
      oval(xx,189,5,6,"#de9752");oval(xx,188,3,4,"#ffebaa");light(xx,189,14,"#ffc8624a");
    }
  }else if(id===3){
    carpet(160,48,228,172,cloth,trim+"78");
    for(const x of [85,194,280,360,454])for(const y of [75,123,162,203])oval(x+Math.sin(x)*11,y+Math.cos(y)*9,1,1,"#f8d3ed");
    for(const radius of [26,45,65])ring(272,117,radius,trim+"8a");
    for(let a=0;a<8;a++){const an=a*Math.PI/4;line(272,117,272+65*Math.cos(an),117+65*Math.sin(an),trim+"65");}
    furniture(230,96,80,40);
    rect(237,101,64,26,"#383756");ring(267,114,10,"#947ca4");
    for(const [a,b] of [[245,108],[260,116],[277,109],[286,120],[294,107]]){
      rect(a-2,b,5,1,"#ffeaba");rect(a,b-2,1,5,"#ffeaba");
    }
    line(248,125,298,100,"#f0c9df");line(248,128,298,103,"#ada0d4");oval(297,100,8,5,"#dba6dd");
    furniture(40,62,80,40);furniture(420,175,80,40);
  }else{
    furniture(40,60,100,60);furniture(160,60,100,60);furniture(400,60,100,60);
    for(const x of [60,180,430]){
      for(let i=0;i<3;i++){oval(x+i*16,86,6,8,"#95d9d7");oval(x+i*16,83,4,6,"#d9f1dc");}
      rect(x-9,94,52,7,"#294458");
      if(x===180)for(let i=0;i<3;i++){
        rect(x+i*16-3,75,6,4,"#bb8659");oval(x+i*16,89,5,4,["#60be91","#de9b52","#a57bd5"][i]);
        rect(x+i*16-3,85,1,5,"#f5f8ef");
      }
    }
    furniture(40,177,80,40);furniture(435,177,65,40);
    carpet(174,144,193,51,cloth,trim+"78");
  }
  for(const item of points){
    if(!item.hit){oval(item.x,item.y+3,15,8,"#20172875");ring(item.x,item.y+2,8,trim+"8a");}
  }
  g.restore();
  scene.points.push(...points.map(point=>placeInChamber(point,offset)));
  return scene;
}

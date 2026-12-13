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
      p.light(x,pos,51,trim+"45");p.oval(x,pos,5,3,trim);
    }
  }
  p.text(center,southEntrance?59:height-52,name,trim,17);
  p.rect(center-24,y-7,48,14,"#261d2e");
  p.rect(center-18,y-4,36,8,trim);
  return {
    art:p.art,floor:[[20,20,width-40,height-40]],blocks:[],
    points:[{id:3,x:center,y:y+facing[1]*23,wall:{x:center,y,turn:southEntrance?2:0}}],
    spawn:{x:center,y:y+facing[1]*50,facing}
  };
}

function bedsideLights(p) {
  p.cabinet(46,179,48,34,["#30243a","#754c40","#e6a278"]);
  for(const x of [55,70,85]){
    p.light(x,193,24,"#ffc88368");
    p.oval(x,195,6,7,"#78564b");
    p.oval(x,191,5,5,"#f0ba79");
    p.oval(x,190,3,2,"#ffe5a2");
  }
}
function paintFinalRoom() {
  const {size,offset}=chamberMetrics(5);
  const p=housePainter(size.width,size.height);
  const scene=chamberShell(p,["#493a35","#685141","#795c4a","#86654f"],"#f0ba71","ЗАЛ ПРОСВЕТЛЕНИЯ",true,size);
  p.g.save();p.g.translate(offset.x,offset.y);
  p.carpet(140,62,260,170,"#624050","#c0986e");
  for(const x of [70,474])for(const y of [63,122,182,231]){
    p.oval(x,y,8,5,"#ad7954");p.oval(x,y-1,4,4,"#ffe2a0");p.light(x,y,43,"#ffcb7778");
  }
  for(const r of [25,43,52])p.ring(270,104,r,"#f4cc83");
  for(let i=0;i<5;i++){
    const a=(i/5)*Math.PI*2-Math.PI/2;
    const x=270+42*Math.cos(a),y=104+42*Math.sin(a);
    p.oval(x,y,5,5,"#ffe1a4");
  }
  p.light(270,104,65,"#ffc77b80");
  p.cabinet(245,88,50,34,["#2a2131","#a77962","#ffda97"]);
  p.text(270,105,"✷","#ffe4a9",16);
  p.g.restore();
  scene.blocks.push([245+offset.x,88+offset.y,50,34]);
  scene.points.push(placeInChamber({id:5,x:270,y:150},offset));
  return scene;
}
function paintRoom(id) {
  if(id===5)return paintFinalRoom();

  const {size,offset}=chamberMetrics(id);
  const p=housePainter(size.width,size.height), {g,rect,oval,ring,light,line,text,boards,carpet,cabinet}=p;
  const {base,cloth,trim,name}=roomStyles[id];
  const scene=chamberShell(p,base,trim,name,id!==4,size);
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
    furniture(40,174,80,40);oval(81,190,24,10,"#af819d");line(59,189,94,179,"#efc6c8");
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
    furniture(40,178,60,40);bedsideLights(p);furniture(440,178,60,40);
  }else if(id===3){
    carpet(160,48,228,172,cloth,trim+"78");
    for(const x of [85,194,280,360,454])for(const y of [75,123,162,203])oval(x+Math.sin(x)*11,y+Math.cos(y)*9,1,1,"#f8d3ed");
    for(const radius of [26,45,65])ring(272,117,radius,trim+"8a");
    for(let a=0;a<8;a++){const an=a*Math.PI/4;line(272,117,272+65*Math.cos(an),117+65*Math.sin(an),trim+"65");}
    furniture(230,96,80,40);line(248,125,298,100,"#f0c9df");line(248,128,298,103,"#ada0d4");oval(297,100,8,5,"#dba6dd");
    furniture(40,62,80,40);furniture(420,175,80,40);
  }else{
    furniture(40,60,100,60);furniture(160,60,100,60);furniture(400,60,100,60);
    for(const x of [60,180,430]){
      for(let i=0;i<3;i++){oval(x+i*16,86,6,8,"#95d9d7");oval(x+i*16,83,4,6,"#d9f1dc");}
      rect(x-9,94,52,7,"#294458");light(x+10,92,23,"#83e9e576");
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

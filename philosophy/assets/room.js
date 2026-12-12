"use strict";
// Painted at a fixed resolution so the archive and the character share one pixel scale.
window.ArchiveRoom = function createRoom(canvas, inspect, canMove) {
  const width=544, height=284;
  const g=canvas.getContext("2d");
  const backdrop=document.createElement("canvas");
  backdrop.width=width; backdrop.height=height;
  const b=backdrop.getContext("2d");
  const stations=[
    {x:76, y:178, marker:112}, {x:174,y:176,marker:75},
    {x:346,y:178,marker:93}, {x:471,y:182,marker:120}
  ];
  let seed=8129;
  function rng(n){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return Math.floor(seed/4294967296*n);}
  function rect(x,y,w,h,color){b.fillStyle=color;b.fillRect(x,y,w,h);}
  function poly(points,color){b.fillStyle=color;b.beginPath();points.forEach(([x,y],i)=>i?b.lineTo(x,y):b.moveTo(x,y));b.closePath();b.fill();}
  function line(x,y,endX,endY,color,thick=1){
    const n=Math.max(Math.abs(endX-x),Math.abs(endY-y),1);
    for(let i=0;i<=n;i++)rect(Math.round(x+(endX-x)*i/n),Math.round(y+(endY-y)*i/n),thick,thick,color);
  }
  function disk(x,y,r,color){for(let j=-r;j<=r;j++){const h=Math.floor(Math.sqrt(r*r-j*j));rect(x-h,y+j,2*h+1,1,color);}}
  function glow(x,y,r,color){
    const v=b.createRadialGradient(x,y,0,x,y,r);v.addColorStop(0,color);v.addColorStop(1,"transparent");b.fillStyle=v;b.fillRect(x-r,y-r,2*r,2*r);
  }
  function frame(x,y,w,h,body,edge,light){
    rect(x,y,w,h,edge);rect(x+1,y+1,w-2,h-2,body);rect(x+1,y+1,w-2,1,light);rect(x+1,y+1,1,h-2,light);
  }
  const wood=["#5e3c2a","#6d4830","#7b5033","#815a3d","#6c4a34","#76513a"];
  const books=["#936c45","#a58b5d","#743f38","#5b6b56","#495f65","#a07348","#63463c","#96765a","#897951"];
  function bookcase(x,y,w,h){
    frame(x,y,w,h,"#422e25","#251e1a","#946844");
    rect(x+4,y+4,w-8,h-8,"#2b2822");
    const rows=Math.floor((h-7)/22);
    for(let j=0;j<rows;j++){
      const shelf=y+7+j*22+16;
      let bx=x+6;
      while(bx<x+w-9){
        const bw=2+rng(5),bh=8+rng(10);
        if(bx+bw>x+w-5)break;
        const c=books[rng(books.length)];
        rect(bx,shelf-bh,bw,bh,c);rect(bx,shelf-bh,1,bh,"#ffffff17");
        if(bw>3){rect(bx,shelf-bh+2,bw,1,"#d1a96c85");rect(bx,shelf-3,bw,1,"#c6a57576");}
        bx+=bw+(rng(6)===0?2:1);
      }
      rect(x+2,shelf,w-4,2,"#9d734d");rect(x+3,shelf+2,w-6,2,"#533828");
    }
    rect(x-2,y,w+4,3,"#a37b52");rect(x-1,y+3,w+2,2,"#5b402e");
    rect(x,y+5,3,h-6,"#745139");rect(x+w-4,y+5,3,h-6,"#79573d");
  }
  function windowArch(x,y,w,h){
    const r=w/2, spring=y+r;
    b.save();b.beginPath();b.moveTo(x,y+h);b.lineTo(x,spring);b.arc(x+r,spring,r,Math.PI,0);b.lineTo(x+w,y+h);b.closePath();b.clip();
    const sky=b.createLinearGradient(0,y,0,y+h);sky.addColorStop(0,"#294453");sky.addColorStop(.65,"#627d80");sky.addColorStop(1,"#b7a982");b.fillStyle=sky;b.fillRect(x,y,w,h);
    for(let n=0;n<45;n++){const xx=x+rng(w),yy=y+rng(57);rect(xx,yy,rng(5)===0?2:1,1,"#eadbb5");}
    glow(x+w*.65,y+26,21,"#eeda9842");disk(x+Math.floor(w*.65),y+26,8,"#e3cf9f");disk(x+Math.floor(w*.65)-3,y+22,7,"#3d5968");
    for(let j=0;j<8;j++){const xx=x+rng(w)-4,yy=y+24+rng(42);rect(xx,yy,7+rng(15),1,"#d1c6a23a");}
    for(let band=0;band<3;band++){
      const points=[[x-5,y+h]];
      for(let xx=-5;xx<w+9;xx+=7){points.push([x+xx,y+60+band*10+Math.round(7*Math.sin(xx*.13+band)+4*Math.cos(xx*.05))]);}
      points.push([x+w+5,y+h]);poly(points,["#51666a","#42575c","#33484b"][band]);
    }
    for(let n=0;n<40;n++){const xx=x+rng(w),yy=y+h-7+rng(6),hh=9+rng(24);
      poly([[xx-4,yy],[xx,yy-hh],[xx+4,yy]],"#2d4346");}
    for(let j=1;j<=2;j++){rect(x+Math.floor(w*j/3)-1,y,3,h,"#342e26");rect(x+Math.floor(w*j/3)+2,y,1,h,"#9a8159");}
    for(const yy of [spring+6,y+h-30]){rect(x,yy,w,3,"#42362a");rect(x,yy+3,w,1,"#b69b6b");}
    b.restore();
    for(let i=0;i<180;i++){const a=i*Math.PI/180;rect(Math.round(x+r+r*Math.cos(a))-1,Math.round(spring-r*Math.sin(a))-1,3,3,"#ac8656");}
    for(let j=0;j<7;j++){const a=j*Math.PI/6;line(x+r+(r+1)*Math.cos(a),spring-(r+1)*Math.sin(a),x+r+(r+6)*Math.cos(a),spring-(r+6)*Math.sin(a),"#927350",2);}
    rect(x-4,spring,4,h-r,"#674e36");rect(x+w,spring,4,h-r,"#785b40");rect(x-8,y+h,w+16,4,"#9b7950");rect(x-4,y+h+4,w+8,3,"#4f3d2c");
  }
  function lamp(x,y,green){
    rect(x-7,y,14,2,"#302a20");rect(x-6,y-2,12,2,"#b59050");rect(x-2,y-5,4,3,"#745a38");rect(x,y-17,2,13,"#b2985f");
    const shade=green?"#55775a":"#d4a967";
    poly([[x-11,y-15],[x-8,y-22],[x+7,y-22],[x+12,y-15]],shade);
    rect(x-9,y-17,19,1,green?"#84a876":"#eed19a");rect(x-10,y-15,21,2,"#d2ba77");rect(x-5,y-13,11,1,"#ffe9ae");glow(x,y-12,31,"#ffcf792b");
  }
  function stack(x,y,n){
    for(let i=0;i<n;i++){const xx=x+rng(4)-2,w=13+rng(6),cy=y-i*4;
      rect(xx,cy,w,3,books[rng(books.length)]);rect(xx+3,cy+1,w-4,1,"#c2af84");}
  }
  function table(x,y,w){
    poly([[x,y],[x+w-7,y],[x+w,y+8],[x-6,y+8]],"#9b7650");
    rect(x-6,y+8,w+7,4,"#6b4c32");rect(x-5,y+8,w+5,1,"#bea376");
    for(const leg of [x-2,x+w-7]){rect(leg,y+12,5,17,"#433427");rect(leg,y+12,2,17,"#755237");rect(leg-1,y+28,7,2,"#383027");}
    rect(x+3,y+12,w-14,6,"#6d4e35");rect(x+w/2-4,y+14,6,1,"#c7a76c");
  }
  function plant(x,y,h){
    for(let i=0;i<12;i++){
      const tx=x+rng(25)-12,ty=y-8-rng(h);
      line(x,y-4,tx,ty,"#747b48");poly([[tx,ty],[tx-7,ty-3],[tx-4,ty-7],[tx+1,ty-6]],["#566746","#788257","#465b40"][i%3]);
    }
    poly([[x-6,y-7],[x+7,y-7],[x+4,y+3],[x-4,y+3]],"#80513a");rect(x-7,y-8,15,3,"#a16d4b");
  }
  // Timber panelling, tall windows and a parquet floor.
  rect(0,0,width,height,"#494337");rect(0,0,width,157,"#4c493b");
  for(let x=0;x<width;x+=12){rect(x,0,1,151,"#69604b");rect(x+2,0,1,150,"#3e3d32");}
  for(let n=0;n<1100;n++){rect(rng(width),rng(155),1+rng(4),1,"#c1a57710");}
  for(let x=0;x<544;x+=107){rect(x,0,7,156,"#42392e");rect(x+1,0,2,156,"#776348");}
  rect(0,6,width,4,"#5e4d38");rect(0,10,width,1,"#957a54");
  rect(0,141,width,12,"#4b3829");rect(0,142,width,2,"#93744b");rect(0,153,width,4,"#312c24");
  for(let row=0,y=157;y<height;row++){
    const hh=Math.round(5+row*.73);let x=-((row%3)*22);
    while(x<width){const ww=60+rng(37);rect(x,y,ww,hh,wood[rng(wood.length)]);rect(x,y,ww,1,"#99704e");rect(x,y+1,1,hh-1,"#462f24");for(let j=0;j<5;j++)rect(x+rng(ww),y+2+rng(Math.max(1,hh-2)),3+rng(10),1,"#3e2e2429");x+=ww;}
    y+=hh;
  }
  windowArch(227,13,71,112);
  bookcase(9,24,112,118);bookcase(134,23,70,53);bookcase(306,24,58,66);bookcase(383,21,148,119);
  for(const x of [3,125,373,534]){rect(x,0,6,144,"#5a4430");rect(x,0,2,143,"#9b7853");}
  poly([[233,125],[281,125],[377,207],[272,207]],"#c9c79212");
  // Fringed Persian runner woven in two stepped diamonds.
  const rug=[[100,193],[425,193],[463,252],[65,252]];
  poly(rug,"#49352a");poly([[102,194],[423,194],[459,249],[68,249]],"#98664c");
  poly([[106,197],[419,197],[450,245],[77,245]],"#c09565");
  poly([[107,199],[418,199],[446,243],[81,243]],"#67554a");
  poly([[110,201],[417,201],[442,241],[85,241]],"#834e40");
  for(let i=0;i<10;i++){const x=106+i*34;
    poly([[x-9,221],[x+4,209],[x+18,221],[x+3,232]],"#ae7855");
    poly([[x-4,221],[x+4,214],[x+12,221],[x+3,227]],"#596154");
    rect(x+2,220,3,3,"#d0ac72");
  }
  for(let x=82;x<452;x+=5){line(x,250,x-2,253,"#c29c72");}
  for(let x=106;x<420;x+=7){rect(x,195,3,1,"#cdb386");rect(x,243,3,1,"#bd9067");}
  // The archivist's writing desk.
  table(25,139,92);stack(31,143,3);lamp(55,141,true);
  poly([[70,138],[86,137],[95,142],[80,145]],"#d5c59f");line(75,139,85,138,"#918365");rect(83,141,3,2,"#ae844b");
  rect(100,136,5,5,"#373930");line(101,137,108,124,"#d2bf98");line(107,125,111,121,"#a99a78",2);
  // A 12-drawer oak cabinet with brass pulls and catalogue labels.
  frame(142,84,65,75,"#805b3c","#493325","#bc9460");rect(139,81,71,4,"#a67e52");rect(141,85,67,2,"#695137");
  for(let j=0;j<4;j++)for(let i=0;i<3;i++){
    const x=146+i*19,y=89+j*16;frame(x,y,18,14,"#7d583c","#503b2b","#a57c50");
    rect(x+5,y+3,8,4,"#bba47a");rect(x+6,y+4,6,1,"#817762");rect(x+7,y+9,5,2,"#c3a36a");}
  rect(143,155,64,5,"#61452e");rect(143,160,6,4,"#483726");rect(199,160,6,4,"#483726");stack(147,80,2);
  // Descartes's desk and the door into the catalogue wing.
  table(311,143,82);stack(374,144,3);lamp(324,143,true);
  poly([[337,140],[350,137],[374,141],[359,145]],"#e0d0a2");
  frame(449,54,60,103,"#644734","#30271f","#ab8854");
  for(const x of [453,476,500])rect(x,61,2,88,"#a48055");
  rect(453,84,51,3,"#453124");rect(453,128,51,3,"#453124");
  rect(495,114,5,3,"#d2af73");rect(445,155,67,4,"#a07c52");
  lamp(519,145,false);plant(530,157,25);stack(218,150,3);stack(224,154,2);
  // Pendant lights, picture frame and foreground shelving.
  for(const x of [79,343]){rect(x,0,1,19,"#292921");rect(x-3,18,7,3,"#8d7752");poly([[x-3,21],[x+3,21],[x+12,29],[x-12,29]],"#775d3c");rect(x-11,28,22,2,"#c2a26c");rect(x-6,30,12,2,"#f1d191");glow(x,33,45,"#ffd68138");}
  plant(17,250,42);stack(21,253,4);stack(40,260,5);stack(16,261,2);
  table(485,241,65);stack(492,244,3);stack(515,242,5);
  const shade=b.createRadialGradient(267,149,92,267,145,317);shade.addColorStop(0,"#0a1a1c00");shade.addColorStop(.72,"#0a15131b");shade.addColorStop(1,"#07151088");b.fillStyle=shade;b.fillRect(0,0,width,height);
  const backgrounds=[backdrop];
  let wing=0;
  const pos={x:248,y:216}, keys=new Set();let target=null, pending=null, face=1, walk=0, last=0;
  let raf=0, motion=window.matchMedia("(prefers-reduced-motion: reduce)").matches;
  const sprite=[
    "     hhhh     ","    hhhhhhh   ","   hhwwwhhhh  ","   hhsssshh   ","   hssesss    ","    sssss     ",
    "   jjcscjj    ","  jjjccjjjj   ","  jkjccjkjj   ","  ssjbbjjs    ","   jjbbjj     ","   jkkbkk     ","   kkk kk     ","   kk  kk     "
  ];
  const colors={h:"#3c2d25",w:"#986648",s:"#e3b784",e:"#372e25",j:"#718a76",c:"#cfb991",b:"#9e6946",k:"#384947"};
  function avatar(time,moving){
    const x=Math.round(pos.x),y=Math.round(pos.y);
    g.fillStyle="#171e1c66";g.beginPath();g.ellipse(x,y,10,3,0,0,Math.PI*2);g.fill();
    const bounce=moving&&!motion?Math.round(Math.sin(walk)*.8):0;
    sprite.forEach((row,j)=>[...row].forEach((letter,i)=>{
      if(letter===" ")return;g.fillStyle=colors[letter];const xx=face>0?i:13-i;
      const foot=moving&&j>11&&!motion?Math.round(Math.sin(walk)*(i<7?1:-1)):0;
      g.fillRect(x-8+xx,y-22+j*1.5+bounce+foot,1.3,1.8);
    }));
    g.fillStyle="#302c23";g.fillRect(x-5,y-2+bounce,4,2);g.fillRect(x+1,y-2+bounce,4,2);
  }
  const philosophers=[
    ["#44332a","#bd8c69","#4b4745","#ead7b0"],
    ["#342a24","#ccac7f","#6e704a","#debf7d"],
    ["#b8ada0","#d0a181","#7c5049","#f0cca3"],
    ["#c9beb2","#deb089","#465868","#ccdbd5"],
    ["#ede1cc","#e6b99d","#765681","#e7be9b"]
  ];
  function philosopher(time) {
    const [hair,skin,coat,trim]=philosophers[wing];
    const x=365,y=179, offset=motion?0:Math.sin(time/430+wing)>0.45?-1:0;
    const blink=!motion&&(time+wing*870)%4600>4470;
    const paint=(dx,dy,w,h,color)=>{g.fillStyle=color;g.fillRect(x+dx,y+dy+offset,w,h);};
    g.fillStyle="#171c1975";g.beginPath();g.ellipse(x,y,11,3,0,0,Math.PI*2);g.fill();
    paint(-6,-4,12,4,"#292722");paint(-5,-13,10,10,coat);
    paint(-8,-18,16,9,coat);paint(-9,-15,3,5,skin);paint(6,-15,3,5,skin);
    paint(-4,-19,8,7,trim);paint(-1,-18,2,6,coat);
    paint(-6,-30,12,12,hair);paint(-4,-27,8,9,skin);
    if(wing!==3){paint(-7,-26,3,10,hair);paint(4,-26,3,10,hair);}
    if(wing===0)paint(-2,-22,5,1,hair);
    if(wing===3){paint(-4,-25,8,1,"#3b3a32");paint(-4,-24,1,2,"#3b3a32");paint(3,-24,1,2,"#3b3a32");}
    paint(-2,-24,1,blink?1:2,"#342e29");paint(2,-24,1,blink?1:2,"#342e29");
  }
  function moveTo(x,y,id=null){
    if(!canMove())return;
    target={x:Math.max(28,Math.min(513,x)),y:Math.max(174,Math.min(246,y))};pending=id;keys.clear();start();
  }
  function nearStation(){let nearest=0;stations.forEach((s,i)=>{if(Math.hypot(s.x-pos.x,s.y-pos.y)<Math.hypot(stations[nearest].x-pos.x,stations[nearest].y-pos.y))nearest=i;});return nearest;}
  function start(){if(!raf)raf=requestAnimationFrame(draw);}
  function draw(time){
    raf=0;const dt=Math.min(.04,(time-last)/1000||.016);last=time;
    let dx=0,dy=0,moving=false,arrived=null;
    if(canMove()){
      if(keys.has("ArrowLeft")||keys.has("KeyA"))dx--;if(keys.has("ArrowRight")||keys.has("KeyD"))dx++;
      if(keys.has("ArrowUp")||keys.has("KeyW"))dy--;if(keys.has("ArrowDown")||keys.has("KeyS"))dy++;
      if(dx||dy){target=null;pending=null;const l=Math.hypot(dx,dy);pos.x+=dx/l*dt*130;pos.y+=dy/l*dt*115;moving=true;}
      else if(target){
        const vx=target.x-pos.x,vy=target.y-pos.y,len=Math.hypot(vx,vy),dist=dt*205;
        if(len<=dist||motion){pos.x=target.x;pos.y=target.y;arrived=pending;target=null;pending=null;}
        else{dx=vx;pos.x+=vx/len*dist;pos.y+=vy/len*dist;moving=true;}
      }
      pos.x=Math.max(28,Math.min(513,pos.x));pos.y=Math.max(174,Math.min(246,pos.y));
    }
    if(dx)face=Math.sign(dx);if(moving)walk+=dt*14;
    g.clearRect(0,0,width,height);g.drawImage(backgrounds[wing],0,0);
    if(!motion)for(let i=0;i<14;i++){const x=(55+i*117+Math.sin(time/4600+i)*4)%width,y=28+(i*29+time*.003)%113;g.fillStyle="#ecd69b45";g.fillRect(Math.floor(x),Math.floor(y),1,1);}
    if(target&&!motion){g.strokeStyle="#f2d794a0";g.beginPath();g.ellipse(target.x,target.y,5,2,0,0,Math.PI*2);g.stroke();}
    if(pos.y>=179){philosopher(time);avatar(time,moving);}
    else{avatar(time,moving);philosopher(time);}
    if(arrived!==null)inspect(arrived);
    if(!document.hidden&&(!motion||target||keys.size))start();
  }
  canvas.addEventListener("pointerdown",e=>{
    const r=canvas.getBoundingClientRect(),x=(e.clientX-r.left)/r.width*width,y=(e.clientY-r.top)/r.height*height;
    if(Math.abs(x-365)<13&&y>=149&&y<=179){go(2);return;}
    if(y>=168){moveTo(x,y);canvas.focus({preventScroll:true});}
    else {const id=stations.findIndex(s=>Math.abs(s.x-x)<40&&y>=s.marker-8&&y<=s.y);if(id!==-1)go(id);}
  });
  const dir=["ArrowLeft","ArrowRight","ArrowUp","ArrowDown","KeyA","KeyD","KeyW","KeyS"];
  window.addEventListener("keydown",e=>{
    if(!canMove()||e.altKey||e.ctrlKey||e.metaKey)return;
    if(dir.includes(e.code)){e.preventDefault();keys.add(e.code);start();}
    if((e.code==="Enter"||e.code==="KeyE")&&(e.target===canvas||e.target===document.body)&&!e.repeat){e.preventDefault();go(nearStation());}
  });
  window.addEventListener("keyup",e=>keys.delete(e.code));window.addEventListener("blur",()=>keys.clear());
  document.addEventListener("visibilitychange",()=>{keys.clear();if(!document.hidden)start();});
  function go(id){moveTo(stations[id].x,stations[id].y,id);}
  function background(index) {
    if(!backgrounds[index]){
      const scene=document.createElement("canvas");
      scene.width=width;scene.height=height;
      paintWing(scene.getContext("2d"),index===3?4:index===4?3:index);
      backgrounds[index]=scene;
    }
    return backgrounds[index];
  }
  function enter(index) {
    if(index===wing)return;
    background(index);wing=index;pos.x=248;pos.y=226;
    keys.clear();target=null;pending=null;start();
  }
  start();
  return {stations,go,enter,background,stop(){keys.clear();target=null;pending=null;}};
};

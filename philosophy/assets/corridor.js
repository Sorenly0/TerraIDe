"use strict";

// Each door has a wall threshold and a separate walkable landing.
const hallDoors = [
  {stage:0,x:210,y:350,wall:{x:210,y:320,turn:0},room:0,name:"Зеркальная",color:"#ffd096"},
  {stage:0,x:410,y:350,wall:{x:410,y:320,turn:0},room:1,name:"Библиотека",color:"#badd88"},
  {stage:0,x:610,y:350,wall:{x:610,y:320,turn:0},room:2,name:"Часовая",color:"#ff9a74"},
  {stage:1,x:340,y:290,wall:{x:340,y:260,turn:0},room:3,name:"Обсерватория",color:"#efb3ee"},
  {stage:1,x:600,y:390,wall:{x:600,y:420,turn:2},room:4,name:"Лаборатория",color:"#9fc7ff"}
];
const transitions=[
  {stage:0,x:870,y:370,wall:{x:900,y:370,turn:1},to:1,name:"Дверь под ключ",color:"#e5b76b"},
  {stage:1,x:170,y:350,wall:{x:140,y:350,turn:-1},to:0,name:"К началу",color:"#a19cbe"},
  {stage:1,x:790,y:350,wall:{x:820,y:350,turn:1},to:2,name:"Порог понимания",color:"#ffe0a2"},
  {stage:2,x:490,y:510,wall:{x:490,y:540,turn:2},to:1,name:"Назад к проверке",color:"#a19cbe"},
  {stage:2,x:490,y:150,wall:{x:490,y:120,turn:0},room:5,name:"Зал просветления",color:"#f3d78a"}
];
const stages=[
  {name:"Коридор основ",label:"I",floor:[[80,320,820,120]],spawn:{x:200,y:390},color:["#513847","#6a4b55","#77535d","#835d69"]},
  {name:"Коридор проверки",label:"II",floor:[[140,260,680,160]],spawn:{x:170,y:350},color:["#30354e","#454361","#514d71","#5e537c"]},
  {name:"Финальная галерея",label:"III",floor:[[420,120,140,420]],spawn:{x:490,y:510},color:["#514134","#66513e","#755d47","#83644b"]}
];
const hallFinds = [
  {stage:0,x:130,y:410, name:"Корабль Тесея", icon:"boat", description:"Если заменить на корабле каждую доску, останется ли он тем же кораблём? А если из старых досок собрать второй корабль, какой из них подлинный? Парадокс заставляет спросить, что сохраняет тождество вещи: материал, форма, непрерывность или история."},
  {stage:0,x:290,y:410, name:"Черепаха Зенона", icon:"turtle", description:"Ахиллес догоняет черепаху, но сначала должен пройти половину расстояния, затем половину оставшегося и так далее. Парадокс Зенона показывает напряжение между бесконечной делимостью пути и тем, что движение всё же происходит."},
  {stage:0,x:490,y:410, name:"Мозг в колбе", icon:"jar", description:"Представь, что мозг получает сигналы от компьютера и переживает искусственный мир. Как отличить такой опыт от обычного? Это мысленный эксперимент о границах чувственного свидетельства и о том, что вообще может считаться доказательством внешнего мира."},
  {stage:0,x:690,y:410, name:"Латунная утка Канта", icon:"duck", description:"Одна и та же фигура может восприниматься то как утка, то как кролик. Это пример неоднозначного изображения, который обсуждал Витгенштейн: иногда меняются не сами данные зрения, а способ, которым мы видим их как осмысленное целое."},
  {stage:0,x:770,y:350, name:"Часы без стрелок", icon:"clock", description:"Надпись напоминает принцип достаточного основания Лейбница: если факт существует, следует искать, почему он таков, а не иной. Но всегда ли объяснение можно найти — и означает ли отсутствие известной причины, что причины нет?"},
  {stage:1,x:230,y:300, name:"Бритва Оккама", icon:"razor", description:"Бритва Оккама советует не умножать сущности без необходимости. Это не правило «самое простое объяснение всегда истинно»: простота помогает выбирать между объяснениями, но не заменяет проверку фактами."},
  {stage:1,x:500,y:310, name:"Чёрный лебедь", icon:"swan", description:"Универсальное утверждение «все лебеди белые» может быть опровергнуто одним достоверно наблюдаемым чёрным лебедем. Пример показывает асимметрию: множество подтверждений не гарантирует всеобщий закон, а контрпример способен поставить его под вопрос."},
  {stage:2,x:510,y:290, name:"Кот Шрёдингера", icon:"cat", description:"Мысленный эксперимент Шрёдингера доводит до парадокса применение квантового описания к макроскопическому объекту. Он не утверждает, что кот буквально переживает бытовое состояние «и жив, и мёртв», а заставляет спросить, как соотносятся квантовая суперпозиция, измерение и наблюдаемый результат."},
  {stage:0,x:370,y:410, name:"Пещера Платона", icon:"cave", description:"В аллегории Платона узники принимают тени на стене за всю реальность, потому что никогда не видели источника света. Освобождение означает болезненный поворот от видимости к причинам и основаниям. Вопрос не только в том, что мы видим, но и в том, что делает наше видение ограниченным."},
  {stage:1,x:690,y:310, name:"Проблема индукции Юма", icon:"induction", description:"Из того, что солнце вставало каждый день в прошлом, логически не следует, что оно обязательно взойдёт завтра. Ожидание регулярности опирается на привычку и опыт, но не превращается в строгую дедукцию. Как обосновать переход от наблюдавшихся случаев к ещё не наблюдавшимся?"},
  {stage:2,x:510,y:365, name:"Завеса неведения", icon:"veil", description:"Ролз предлагает выбирать принципы справедливого общества, не зная заранее, какое место займёшь в нём сам: богатого или бедного, сильного или уязвимого. Такая мысленная позиция должна ослабить личную предвзятость. Какие правила ты выбрал бы, не зная, кем окажешься?"}
];
const corridorClock={stage:0,x:330,y:354,hit:[314,320,32,22],name:"Часы",timepiece:true,hour:2,minute:17};

function corridorArt(index) {
  const p=housePainter(960,700),{g,rect,ring,oval,light,line,text,boards,carpet,cabinet,rand}=p;
  const stage=stages[index];
  const points=[...hallDoors,...transitions,...hallFinds].filter(item=>item.stage===index);
  if(index===0)points.push(corridorClock);
  if(index===0)points.push({stage:0,x:111,y:365,shelfX:111,shelfY:344,lightX:111,lightY:323,supportBlock:[95,320,32,29],candelabrum:true,name:"Канделябр"});
  rect(0,0,960,700,"#201827");
  for(let i=0;i<3200;i++){
    const x=rand(960),y=rand(700);
    rect(x,y,2+rand(3),1,i%4?"#a27a9a18":"#d6b9a82b");
  }
  for(const [x,y,w,h] of stage.floor){
    rect(x-8,y-8,w+16,h+16,"#80596c");rect(x-5,y-5,w+10,h+10,"#493144");
    boards(x,y,w,h,stage.color);
  }
  if(index===0)carpet(161,367,665,29,"#634057","#c0907e");
  if(index===1)carpet(210,328,535,40,"#4d4269","#c193b5");
  if(index===2)carpet(451,180,78,291,"#755347","#edc285");
  const blocks=[];
  if(index===0){
    oval(111,350,16,5,"#211728a8");
    cabinet(97,320,28,29,["#302333","#765044","#c39976"]);
    rect(95,341,32,4,"#bf9472");rect(98,345,26,2,"#493040");
    blocks.push([95,320,32,29]);
    // A readable clock on a solid cabinet along the upper wall.
    cabinet(314,320,32,22,["#302333","#765044","#c39976"]);
    oval(330,340,16,5,"#211728a8");
    rect(318,322,24,17,"#44303a");
    rect(321,320,18,3,"#b78d59");
    oval(330,330,10,10,"#b78d59");
    oval(330,330,8,8,"#e8d4a9");
    for(let i=0;i<12;i++){
      const a=i*Math.PI/6;rect(Math.round(330+Math.sin(a)*6),Math.round(330-Math.cos(a)*6),1,1,"#73534a");
    }
    const ha=(corridorClock.hour+corridorClock.minute/60)*Math.PI/6,ma=corridorClock.minute*Math.PI/30;
    line(330,330,Math.round(330+Math.sin(ha)*4),Math.round(330-Math.cos(ha)*4),"#49323b");
    line(330,330,Math.round(330+Math.sin(ma)*6),Math.round(330-Math.cos(ma)*6),"#49323b");
    rect(329,329,2,2,"#49323b");
    blocks.push([314,320,32,22]);
  }
  const lampPalette=[
    ["#2c2031","#674438","#c38d60"],
    ["#28253b","#514366","#b99acb"],
    ["#302536","#70513e","#d4a36b"]
  ][index];
  for(const door of points.filter(item=>item.wall)){
    const {x,y,turn}=door.wall;
    g.save();g.translate(x,y);g.rotate(turn*Math.PI/2);
    rect(-26,-10,52,22,"#231b30");
    rect(-22,-7,44,16,"#604351");
    rect(-21,-6,42,3,door.color);
    rect(-24,-8,4,18,"#b28b7b");rect(20,-8,4,18,"#b28b7b");
    rect(-17,0,34,5,door.color+"b0");
    line(0,-5,0,6,"#402936");
    rect(-4,2,2,2,door.color);rect(2,2,2,2,door.color);
    g.restore();

  }
  const propColors=["#d8bd89","#adc679","#e0a2b2","#efc68c","#d9bc98","#b7cbd5","#b1a2ce","#deb893","#c9b0db","#9ebbd1","#e4c18e"];
  hallFinds.forEach((item,i)=>{
    if(item.stage!==index)return;
    const x=item.x,y=item.y-14,c=propColors[i];
    item.hit=[x-11,y-3,22,10];
    blocks.push(item.hit);
    oval(x,y+6,11,7,"#261e34");oval(x,y+4,9,5,"#8c606d");
    if(item.icon==="boat"){line(x-6,y+3,x+6,y+3,c);line(x,y+1,x,y-8,c);line(x,y-8,x-5,y,c);}
    else if(item.icon==="clock"){ring(x,y-2,6,c);line(x,y-2,x+3,y-3,c);line(x,y-2,x,y-6,c);}
    else if(item.icon==="razor"){line(x-6,y+3,x+6,y-4,c);line(x-4,y+5,x+7,y-2,c);}
    else if(item.icon==="cave"){ring(x,y-2,7,c);line(x-7,y+5,x-7,y-2,c);line(x+7,y+5,x+7,y-2,c);}
    else if(item.icon==="induction"){rect(x-7,y-5,3,10,c);rect(x-2,y-2,3,7,c);rect(x+3,y-7,3,12,c);line(x-8,y+6,x+9,y+6,c);}
    else if(item.icon==="veil"){line(x-8,y-5,x,y+5,c);line(x,y+5,x+8,y-5,c);line(x-8,y-5,x+8,y-5,c);ring(x,y-1,3,c);}
    else{oval(x,y-1,7,4,c);oval(x+4,y-4,3,4,c);rect(x+5,y-5,3,2,"#bd896e");}
  });
  // Furniture is placed along the perimeter; reserved door and interaction zones stay clear.
  const [fx,fy,fw,fh]=stage.floor[0];
  const decorCandidates=index===0?
    [[260,322],[458,322],[660,322],[802,322],[210,414],[425,414],[570,414],[780,414],[94,402]]:
    index===1?[[175,264],[390,264],[470,264],[550,264],[710,264],[250,392],[350,392],[470,392],[700,392]]:
    [[425,160],[425,248],[425,332],[425,468],[533,220],[533,390],[533,470]];
  function canDecor(b){
    const [x,y,w,h]=b;
    return x>=fx&&y>=fy&&x+w<=fx+fw&&y+h<=fy+fh&&
      !blocks.some(([a,c,d,e])=>x<a+d+8&&x+w+8>a&&y<c+e+8&&y+h+8>c)&&
      !points.some(q=>Math.hypot(q.x-Math.max(x,Math.min(x+w,q.x)),q.y-Math.max(y,Math.min(y+h,q.y)))<17)&&
      Math.hypot(stage.spawn.x-Math.max(x,Math.min(x+w,stage.spawn.x)),stage.spawn.y-Math.max(y,Math.min(y+h,stage.spawn.y)))>19;
  }
  decorCandidates.forEach(([x,y],i)=>{
    const kind=i%5,w=kind===1?18:kind===3?26:24,h=kind===3?19:20;
    const b=[x,y,w,h];if(!canDecor(b))return;
    blocks.push(b);
    const cx=x+w/2,cy=y+h/2;
    oval(cx+2,cy+6,w/2+2,7,"#21182990");
    if(kind===0){
      cabinet(x,y,w,h,lampPalette);for(let j=0;j<4;j++)rect(x+3+j*5,y+5,4,10,["#bd8e65","#9aaf7b","#b67e91","#8298ae"][j]);line(x+2,y+16,x+w-2,y+16,"#d4af87");
    }else if(kind===1){
      oval(cx,cy+4,8,7,"#9f6b55");oval(cx,cy+1,7,5,"#5d4140");for(let j=0;j<5;j++){const a=j*Math.PI*2/5;line(cx,cy,cx+Math.cos(a)*7,cy-5+Math.sin(a)*6,"#82a275");oval(cx+Math.cos(a)*7,cy-5+Math.sin(a)*6,4,3,"#a4b67f");}
    }else if(kind===2){
      cabinet(x,y,w,h,lampPalette);oval(cx,cy,9,7,"#725267");oval(cx,cy-2,7,5,"#b5a0bc");line(cx-4,cy,cx+4,cy-4,"#f0d9c5");
    }else if(kind===3){
      cabinet(x,y,w,h,lampPalette);rect(x+3,y+6,w-6,9,"#574353");line(x+3,y+7,x+w-3,y+7,"#c8a47a");rect(cx-2,y+7,4,5,"#e1ba7d");
    }else{
      cabinet(x,y,w,h,lampPalette);oval(cx,cy,9,8,"#9e7a54");ring(cx,cy,7,"#e2bf8c");line(cx,cy,cx+4,cy-4,"#f5d9ae");line(cx,cy,cx-3,cy-2,"#f5d9ae");
    }
  });
  // Small wall inlays and carpet end ornaments add detail without collision clutter.
  if(index<2){
    for(let x=fx+28;x<fx+fw-20;x+=48){
      if(!points.some(q=>q.wall&&Math.abs(q.wall.x-x)<31)){rect(x-9,fy,18,3,"#b38b76");rect(x-3,fy+3,6,2,"#d6b38d");}
      rect(x-7,fy+fh-4,14,2,"#a77b72");
    }
  }else for(let y=fy+40;y<fy+fh-32;y+=45){rect(fx, y,3,14,"#bd956c");rect(fx+fw-3,y,3,14,"#bd956c");}
  return {art:p.art,floor:stage.floor,blocks,points};
}
function HouseCorridor(canvas, activate, report, allowed, autoDoor) {
  const scenes=[];
  let stage=0, position=stages[0].spawn;
  const walker=walkingScene(canvas,activate,(x,y,item,anchor)=>{position={x,y};report(stage,item,anchor);},allowed,houseViewHeight,autoDoor);
  return {
    start(index,point){
      if(index!==stage&&!point)point=stages[index].spawn;
      stage=index;
      scenes[index]??=corridorArt(index);
      walker.start(scenes[index],point??position);
    },
    stop:walker.stop,
    mapScene:index=>scenes[index]??(scenes[index]=corridorArt(index)),
    nearest:walker.nearest,
    reset(){stage=0;position=stages[0].spawn;},
    pause:walker.pause,
    redraw:walker.redraw,
    go:item=>item?.stage===stage&&walker.aim(item),
    use:walker.use,
    position:walker.position
  };
}

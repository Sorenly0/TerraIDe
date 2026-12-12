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
  {name:"Коридор основ",label:"I",floor:[[80,320,820,120]],spawn:{x:130,y:380},color:["#513847","#6a4b55","#77535d","#835d69"]},
  {name:"Коридор проверки",label:"II",floor:[[140,260,680,160]],spawn:{x:170,y:350},color:["#30354e","#454361","#514d71","#5e537c"]},
  {name:"Финальная галерея",label:"III",floor:[[420,120,140,420]],spawn:{x:490,y:510},color:["#514134","#66513e","#755d47","#83644b"]}
];
const hallFinds = [
  {stage:0,x:130,y:410, name:"Корабль Тесея", icon:"boat", description:"На модели все доски съёмные. Табличка спрашивает: когда поменяешь последнюю, это будет тот же корабль? Мастер ответил: «Чек всё ещё тот же»."},
  {stage:0,x:290,y:410, name:"Черепаха Зенона", icon:"turtle", description:"Улитка стоит у финиша, а черепаха всё ещё ждёт Ахиллеса. Смотритель объясняет, что Ахиллес занят подсчётом оставшихся половинок дистанции."},
  {stage:0,x:490,y:410, name:"Мозг в колбе", icon:"jar", description:"На стекле записка: «Если мир — симуляция, просьба обновлять его по ночам». Мысленный эксперимент спрашивает, как мы могли бы проверить, что наши ощущения вызваны внешним миром."},
  {stage:0,x:690,y:410, name:"Латунная утка Канта", icon:"duck", description:"С одной стороны игрушка напоминает утку, с другой — кролика. Кант такой рисунок не рисовал. Здесь он напоминает, что одно изображение допускает разные способы его увидеть."},
  {stage:0,x:770,y:350, name:"Часы без стрелок", icon:"clock", description:"На циферблате написано: «Ничто не происходит без достаточного основания». Ниже дописано: «Кроме переноса дедлайна»."},
  {stage:1,x:230,y:300, name:"Бритва Оккама", icon:"razor", description:"На футляре: «Если два объяснения работают одинаково хорошо, начни с того, в котором меньше лишних допущений». Коробку с тремя запасными бритвами кто-то убрал."},
  {stage:1,x:500,y:310, name:"Чёрный лебедь", icon:"swan", description:"Под статуэткой аккуратная подпись «Все лебеди белые». Кто-то добавил карандашом: «Кроме этого. Пожалуйста, исправьте каталог»."},
  {stage:2,x:510,y:290, name:"Кот на коробке", icon:"cat", description:"Кот спит прямо на закрытой коробке. Табличка предлагает сначала проверить, что именно открытие коробки способно нам сообщить. Кот предлагает оставить всё как есть."}
];
function corridorArt(index) {
  const p=housePainter(960,700),{g,rect,ring,oval,light,line,text,boards,carpet,cabinet,rand}=p;
  const stage=stages[index];
  const points=[...hallDoors,...transitions,...hallFinds].filter(item=>item.stage===index);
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
  const fixtures=[
    [[145,338],[315,422],[500,338],[685,422],[820,338]],
    [[220,278],[400,402],[580,278],[760,402]],
    [[438,185],[542,300],[438,420]]
  ][index];
  const blocks=[];
  const lampColor=["#ffc584","#c8b6ed","#f2ca8d"][index];
  const lampPalette=[
    ["#2c2031","#674438","#c38d60"],
    ["#28253b","#514366","#b99acb"],
    ["#302536","#70513e","#d4a36b"]
  ][index];
  for(const [x,y] of fixtures){
    light(x,y-15,58,lampColor+"66");
    oval(x,y+11,21,8,"#211728a8");
    cabinet(x-17,y-12,34,24,lampPalette);
    rect(x-11,y+3,22,7,"#3b2938");
    rect(x-2,y+5,4,2,lampColor);
    oval(x,y-4,5,3,"#d4ac7c");
    line(x,y-5,x,y-11,"#d7b181");
    g.fillStyle=lampColor;
    g.beginPath();
    g.moveTo(x-7,y-10);g.lineTo(x-5,y-20);g.lineTo(x+5,y-20);g.lineTo(x+7,y-10);
    g.closePath();g.fill();
    rect(x-7,y-11,14,2,"#ffe0a3");
    light(x,y-16,30,lampColor+"70");
    oval(x,y-17,3,2,"#fff0bf");
    blocks.push([x-17,y-12,34,24]);
  }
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
    light(0,10,31,door.color+"47");g.restore();

    // Labels sit in the hall and mark where the hero waits to enter.
    if(door.stage===0&&door.to===1)text(door.x-12,door.y+25,"НУЖЕН КЛЮЧ",door.color,8);
  }
  const propColors=["#d8bd89","#adc679","#e0a2b2","#efc68c","#d9bc98","#b7cbd5","#b1a2ce","#deb893"];
  hallFinds.forEach((item,i)=>{
    if(item.stage!==index)return;
    const x=item.x,y=item.y-14,c=propColors[i];
    oval(x,y+6,11,7,"#261e34");oval(x,y+4,9,5,"#8c606d");
    if(item.icon==="boat"){line(x-6,y+3,x+6,y+3,c);line(x,y+1,x,y-8,c);line(x,y-8,x-5,y,c);}
    else if(item.icon==="clock"){ring(x,y-2,6,c);line(x,y-2,x+3,y-3,c);line(x,y-2,x,y-6,c);}
    else if(item.icon==="razor"){line(x-6,y+3,x+6,y-4,c);line(x-4,y+5,x+7,y-2,c);}
    else{oval(x,y-1,7,4,c);oval(x+4,y-4,3,4,c);rect(x+5,y-5,3,2,"#bd896e");}
  });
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
    reset(){stage=0;position=stages[0].spawn;},
    pause:walker.pause,
    go:item=>item?.stage===stage&&walker.aim(item),
    use:walker.use,
    position:()=>position
  };
}

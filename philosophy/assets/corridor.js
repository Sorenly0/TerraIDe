"use strict";

// Each door has a wall threshold and a separate walkable landing.
const hallDoors = [
  {x:110,y:150, wall:{x:80,y:150,turn:-1}, room:0, name:"Зеркальная", color:"#ffd096"},
  {x:290,y:570, wall:{x:290,y:600,turn:2}, room:1, name:"Библиотека", color:"#badd88"},
  {x:490,y:110, wall:{x:490,y:80,turn:0}, room:2, name:"Часовая", color:"#ff9a74"},
  {x:850,y:230, wall:{x:850,y:200,turn:0}, room:4, name:"Лаборатория", color:"#9fc7ff"},
  {x:830,y:610, wall:{x:860,y:610,turn:1}, room:3, name:"Обсерватория", color:"#efb3ee"}
];
const hallFinds = [
  {x:170,y:190, name:"Корабль Тесея", icon:"boat", description:"На модели все доски съёмные. Табличка спрашивает: когда поменяешь последнюю, это будет тот же корабль? Мастер ответил: «Чек всё ещё тот же»."},
  {x:190,y:350, name:"Черепаха Зенона", icon:"turtle", description:"Улитка стоит у финиша, а черепаха всё ещё ждёт Ахиллеса. Смотритель объясняет, что Ахиллес занят подсчётом оставшихся половинок дистанции."},
  {x:310,y:410, name:"Мозг в колбе", icon:"jar", description:"На стекле записка: «Если мир — симуляция, просьба обновлять его по ночам». Мысленный эксперимент спрашивает, как мы могли бы проверить, что наши ощущения вызваны внешним миром."},
  {x:490,y:350, name:"Латунная утка Канта", icon:"duck", description:"С одной стороны игрушка напоминает утку, с другой — кролика. Кант такой рисунок не рисовал. Здесь он напоминает, что одно изображение допускает разные способы его увидеть."},
  {x:570,y:410, name:"Часы без стрелок", icon:"clock", description:"На циферблате написано: «Ничто не происходит без достаточного основания». Ниже дописано: «Кроме переноса дедлайна»."},
  {x:630,y:510, name:"Бритва Оккама", icon:"razor", description:"На футляре: «Если два объяснения работают одинаково хорошо, начни с того, в котором меньше лишних допущений». Коробку с тремя запасными бритвами кто-то убрал."},
  {x:790,y:390, name:"Чёрный лебедь", icon:"swan", description:"Под статуэткой аккуратная подпись «Все лебеди белые». Кто-то добавил карандашом: «Кроме этого. Пожалуйста, исправьте каталог»."},
  {x:690,y:610, name:"Кот на коробке", icon:"cat", description:"Кот спит прямо на закрытой коробке. Табличка предлагает сначала проверить, что именно открытие коробки способно нам сообщить. Кот предлагает оставить всё как есть."}
];
const hallLight={x:530,y:150,name:"Световой фонарь",icon:"light"};

const hallFloor=[
  [80,120,120,100], [80,200,80,200], [120,320,300,100],
  [240,400,100,200], [380,300,260,160], [460,80,100,240],
  [620,340,240,100], [780,200,120,160], [580,440,100,200],
  [660,560,200,80]
];
const hallSpawn={x:490,y:390};
function hallZone(x,y) {
  if(y<300&&x>390&&x<590)return "Северный переход";
  if(x<380)return "Западное крыло";
  if(x>680&&y<460)return "Восточное крыло";
  if(y>460)return "Южная галерея";
  return "Центральный холл";
}
function corridorArt() {
  const p=housePainter(960,700),{g,rect,ring,oval,light,line,text,boards,carpet,cabinet,rand}=p;
  const floors=["#433339","#624652","#74505c","#6a4854"];
  rect(0,0,960,700,"#201827");
  for(let i=0;i<3200;i++){
    const x=rand(960),y=rand(700);
    rect(x,y,2+rand(3),1,i%4?"#a27a9a18":"#d6b9a82b");
  }
  for(const [x,y,w,h] of hallFloor){rect(x-8,y-8,w+16,h+16,"#80596c");rect(x-5,y-5,w+10,h+10,"#493144");}
  for(const [x,y,w,h] of hallFloor)boards(x,y,w,h,floors);
  carpet(408,324,204,109,"#634057","#c0907e");
  carpet(141,344,100,46,"#634755","#a57970");
  carpet(704,363,120,48,"#604261","#ba8fa9");
  carpet(594,464,54,65,"#604261","#ba8fa9");
  carpet(700,575,134,47,"#4b4a70","#ba8fa9");
  carpet(474,185,71,90,"#744b56","#bf9480");
  for(const [x,y] of [[111,205],[146,309],[246,325],[251,448],[330,554],[465,200],[555,259],[413,310],[596,437],[664,487],[733,345],[890,289],[792,553]]){
    light(x,y,38,"#ffc58475");oval(x,y,7,4,"#544055");oval(x,y-1,4,3,"#ffe1a0");
  }
  for(const [x,y] of [[96,259],[145,301],[367,328],[333,482],[641,541],[787,260],[882,250],[845,381],[672,565]]){
    oval(x,y,8,6,"#39283d");oval(x-2,y-4,7,5,"#747d58");oval(x+4,y-3,6,4,"#566951");
  }
  for(const door of hallDoors){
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
    text(door.x,door.y+16,door.name,door.color,9);
  }
  const propColors=["#d8bd89","#adc679","#e0a2b2","#efc68c","#d9bc98","#b7cbd5","#b1a2ce","#deb893"];
  hallFinds.forEach((item,i)=>{
    const x=item.x,y=item.y-14,c=propColors[i];
    oval(x,y+6,11,7,"#261e34");oval(x,y+4,9,5,"#8c606d");
    if(item.icon==="boat"){line(x-6,y+3,x+6,y+3,c);line(x,y+1,x,y-8,c);line(x,y-8,x-5,y,c);}
    else if(item.icon==="clock"){ring(x,y-2,6,c);line(x,y-2,x+3,y-3,c);line(x,y-2,x,y-6,c);}
    else if(item.icon==="razor"){line(x-6,y+3,x+6,y-4,c);line(x-4,y+5,x+7,y-2,c);}
    else{oval(x,y-1,7,4,c);oval(x+4,y-4,3,4,c);rect(x+5,y-5,3,2,"#bd896e");}
  });
  ring(hallLight.x,hallLight.y-13,9,"#dba168");oval(hallLight.x,hallLight.y-13,4,5,"#f0cd8d");
  text(hallLight.x,hallLight.y+16,"ФОНАРЬ","#e4bc91",8);
  g.strokeStyle="#d3a4a53b";g.strokeRect(386,305,247,150);
  return {art:p.art,floor:hallFloor,blocks:[],points:[...hallDoors,...hallFinds,hallLight]};
}
function HouseCorridor(canvas, activate, report, allowed) {
  const scene=corridorArt();
  let position=hallSpawn;
  const walker=walkingScene(canvas,activate,(x,y,item)=>{position={x,y};report(hallZone(x,y),item);},allowed,414);
  return {
    start(point){walker.start(scene,point??position);},
    stop:walker.stop,
    reset(){position=hallSpawn;},
    pause:walker.pause,
    go:item=>walker.aim(item,true),
    use:walker.use,
    step:walker.step
  };
}

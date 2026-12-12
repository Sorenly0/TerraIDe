"use strict";

const wings = [
  {
    name:"Читальный зал", area:"Северное крыло", symbol:"☾", color:"#d8ae70",
    places:["Лампа у окна","Ящик хранителя","Стол Декарта","Дверь в каталог"],
    clues:[
      ["Угол падения света","Под лампой лежит инструкция реставратора. Рельеф ищут боковым светом. Положение «скользящий свет» отмечено между 68 и 94 на регуляторе."],
      ["Замок футляра","На замке три диска. На крышке выбито «Окно, корешок, полка». На старой фотографии видны символы в этих местах: луна на окне, перо на корешке, солнце на полке."]
    ],
    puzzle:"Футляр рукописи", directions:"Поверните три диска в порядке, выбитом на крышке.",
    tiles:["☾","☼","✒","◇"], solution:[0,2,1], tool:"Рукопись в футляре"
  },
  {
    name:"Зал картотеки", area:"Восточная галерея", symbol:"◇", color:"#b9cb91",
    places:["Схема шкафов","Книга поступлений","Стол Спинозы","Дверь в мастерскую"],
    clues:[
      ["Схема шкафов","Номера с буквой R относятся к рукописям. Производителей бумаги ищут по номеру партии, который стоит в записи о поставке. Карточки исправлений лежат в отдельном шкафу."],
      ["Книга поступлений","Рукопись R-17 внесли в основной каталог. Номер партии привязан к дате первой поставки. Более поздние записи относятся к переплёту."]
    ],
    puzzle:"Направляющие каталога", directions:"Соедините сведения в порядке поиска. Сначала то, что известно по обложке, затем запись, по которой можно установить поставщика.",
    tiles:["Поставщик","Переплётчик","Рукопись","Партия"], solution:[2,3,0], tool:"Кассета с карточками"
  },
  {
    name:"Печатная мастерская", area:"Западное крыло", symbol:"☼", color:"#e5a075",
    places:["Медный шкаф","Журнал пресса","Стол Лейбница","Дверь в лабораторию"],
    clues:[
      ["Набор печатей","В шкафу четыре штампа. У архивного солнца сколот нижний луч. У солнечной печати мельницы все лучи целые."],
      ["Смена мастера","Для тонкой бумаги мастер использовал средний нажим. Плотную кальку сначала снимали, иначе она скрывала след на листе."]
    ],
    puzzle:"Настройка пресса", directions:"Выберите печать, силу нажима и состояние станины. Сравните настройку с записью мастера.",
    tiles:[["Целое солнце","Солнце со сколом","Полумесяц"],["Слабый","Средний","Сильный"],["С калькой","Без кальки"]], solution:[1,1,1], tool:"Подготовленный пресс"
  },
  {
    name:"Лаборатория бумаги", area:"Под стеклянной крышей", symbol:"◉", color:"#a9cada",
    places:["Контрольные листы","Реестр образцов","Стол Поппера","Доска дела"],
    clues:[
      ["Контрольные листы","Образец Р-2 с Речной мельницы даёт видимый знак. Лампу сначала проверяют на нём. Лист Л-4 оставлен для основного опыта."],
      ["Реестр образцов","Л-4 — подтверждённая бумага Лунной мельницы. На ярлыке Л-7 происхождение не установлено. Результат с Л-7 не годится для проверки правила хранителя."]
    ],
    puzzle:"Отбор образцов", directions:"Установите порядок опыта. Сначала поставьте известный контроль в рамку, затем выберите надёжно атрибутированный лист для проверки правила.",
    tiles:["Л-4","Л-7","Р-2"], solution:[2,0], tool:"Лампа проверена"
  }
];

function paintWing(g, index) {
  const themes = [
    null,
    ["#283a31","#3e5643","#213229","#5e7350","#8c9c6a","#c3b17a"],
    ["#432b29","#624039","#302322","#8e5037","#ae7853","#ecc486"],
    ["#273c46","#3f5c66","#203036","#527988","#83a5a6","#c6dec9"]
  ];
  const [dark, wall, black, wood, edge, glow] = themes[index];
  let seed = 4903 + index;
  function rand(max) { seed=(Math.imul(seed,1664525)+1013904223)>>>0; return Math.floor(seed/4294967296*max); }
  function r(x,y,w,h,color) {g.fillStyle=color;g.fillRect(x,y,w,h);}
  function polygon(points,color) {
    g.fillStyle=color;g.beginPath();
    points.forEach(([x,y],i)=>i?g.lineTo(x,y):g.moveTo(x,y));
    g.closePath();g.fill();
  }
  function light(x,y,radius,color) {
    const a=g.createRadialGradient(x,y,0,x,y,radius);
    a.addColorStop(0,color);a.addColorStop(1,"transparent");
    g.fillStyle=a;g.fillRect(x-radius,y-radius,radius*2,radius*2);
  }
  function cabinet(x,y,w,h,cols,rows) {
    r(x-3,y-3,w+6,h+6,black);r(x,y,w,h,wood);r(x,y,w,2,edge);
    const cw=Math.floor((w-5)/cols), ch=Math.floor((h-5)/rows);
    for(let a=0;a<cols;a++)for(let b=0;b<rows;b++){
      const dx=x+3+a*cw,dy=y+3+b*ch;
      r(dx,dy,cw-2,ch-2,dark);r(dx+1,dy+1,cw-4,ch-4,wall);
      r(dx+3,dy+2,cw-7,1,edge);r(dx+cw/2-3,dy+ch/2-3,6,4,glow);
      r(dx+cw/2-2,dy+ch/2+4,5,1,edge);
    }
  }
  function desk(x,y,w) {
    polygon([[x,y],[x+w,y],[x+w+7,y+10],[x-7,y+10]],edge);
    r(x-7,y+10,w+14,4,wood);
    for(const xx of [x-2,x+w-5]){r(xx,y+14,6,25,black);r(xx,y+14,2,24,edge);}
  }
  function pages(x,y,color) {
    polygon([[x,y],[x+23,y-2],[x+33,y+6],[x+8,y+9]],color);
    for(let i=0;i<3;i++)r(x+9+i*2,y+2+i*2,15-i*2,1,wood);
  }
  function lamp(x,y) {
    r(x-7,y,14,2,edge);r(x,y-21,2,22,glow);
    polygon([[x-10,y-18],[x-6,y-28],[x+7,y-28],[x+11,y-18]],edge);
    r(x-8,y-18,17,1,glow);light(x,y-16,36,glow+"48");
  }
  function arch(x,y,w,h,glass) {
    g.save();g.beginPath();g.moveTo(x,y+h);g.lineTo(x,y+w/2);
    g.arc(x+w/2,y+w/2,w/2,Math.PI,0);g.lineTo(x+w,y+h);g.closePath();g.clip();
    r(x,y,w,h,black);r(x+4,y,w-8,h-5,glass?wall:wood);
    for(let i=0;i<55;i++)r(x+rand(w),y+rand(h),1,1,glass?"#e2f0cd":"#292519");
    for(let i=0;i<w;i+=Math.max(9,Math.floor(w/4)))r(x+i,y,2,h,edge);
    r(x,y+h/2,w,2,edge);r(x,y+h-10,w,2,edge);g.restore();
    r(x-5,y+h,w+10,4,edge);
  }
  r(0,0,544,284,dark);r(0,0,544,159,wall);
  for(let y=10;y<156;y+=12){
    r(0,y,544,1,black);
    for(let x=-(y%24)*3;x<544;x+=37)r(x,y,1,12,dark);
  }
  for(let i=0;i<1200;i++)r(rand(544),rand(154),1+rand(5),1,"#ffffff08");
  for(let y=155;y<284;y+=9){
    r(0,y,544,9,(y%2)?wood:dark);
    for(let x=-(y%6)*13;x<544;x+=39){r(x,y,1,9,black);r(x,y,38,1,edge+"a0");}
  }
  r(0,152,544,4,edge);r(0,156,544,2,black);
  if(index===1){
    cabinet(18,29,118,122,5,7);cabinet(149,46,69,102,3,6);
    arch(243,16,69,126,true);cabinet(323,28,78,120,4,7);
    desk(143,137,66);pages(151,135,"#e0ce9c");lamp(192,137);
    desk(304,145,93);pages(323,142,"#e9dcac");lamp(370,144);
    r(187,198,206,32,black);r(193,202,193,24,wood);
    for(let x=198;x<380;x+=13)r(x,210,7,6,edge);
  }else if(index===2){
    cabinet(21,43,107,109,3,5);arch(204,19,96,128,true);cabinet(373,39,47,106,2,5);
    desk(138,143,76);pages(147,141,"#eed8aa");lamp(198,143);
    desk(306,142,103);
    for(const x of [311,380]){r(x,86,7,57,black);r(x,87,2,55,edge);}
    r(308,84,82,8,edge);r(345,70,8,65,glow);
    for(let y=77;y<123;y+=4)r(344,y,10,1,black);
    r(331,132,36,6,black);r(334,129,29,4,edge);
    r(327,76,44,3,glow);light(351,113,52,"#ffc17f54");
    for(let x=18;x<428;x+=44){r(x,230,23,1,edge);r(x+4,235,18,1,dark);}
  }else{
    for(const x of [8,116,224,332])arch(x,11,83,110,true);
    desk(21,138,104);desk(133,145,75);desk(296,142,117);
    for(const x of [29,62,96,167]){
      r(x,114,7,25,black);r(x+1,117,5,21,"#8cb49a");r(x+2,117,1,17,glow);
    }
    pages(171,144,"#d3d6ad");
    polygon([[313,139],[324,120],[390,120],[398,139]],edge);
    polygon([[318,137],[325,123],[388,123],[392,137]],glow);
    light(354,129,48,"#d7f6c753");lamp(403,142);
    for(let x=20;x<420;x+=17)r(x,200,2+rand(8),1,edge);
  }
  if(index<3){
    arch(438,40,70,113,false);r(442,67,62,4,edge);
    r(443,151,62,7,black);r(449,146,54,3,glow);
    r(493,116,5,4,glow);lamp(521,148);
  }else{
    cabinet(438,45,75,104,1,1);r(444,51,62,91,"#465248");
    pages(449,62,"#d5be89");pages(472,86,"#e7d6a3");pages(448,112,"#c3b49b");
    g.strokeStyle="#ceaa71";g.beginPath();g.moveTo(462,66);g.lineTo(484,91);g.lineTo(461,117);g.stroke();
  }
  const shade=g.createRadialGradient(265,146,72,270,145,320);
  shade.addColorStop(0,"#111e1900");shade.addColorStop(1,"#0b1516a0");g.fillStyle=shade;g.fillRect(0,0,544,284);
}

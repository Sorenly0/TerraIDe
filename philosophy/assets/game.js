"use strict";
const caseFile = [
  {
    name:"Рене Декарт", method:"Методическое сомнение", place:"Письменный стол", icon:"✦", loot:"Шифр R-17",
    intro:"Мне однажды снилось, что я сижу у огня. Во сне я был уверен, что это происходит наяву. Начнём с того, что можно проверить.",
    question:"На обложке видно солнце. Как начнём осмотр?",
    routes:["Повернём обложку под лампой", "Запишем, что бумага с Солнечной мельницы"], correct:0,
    scene:["Декарт подвигает лампу. Проведите полосой света по нижнему краю обложки.", "Декарт просит подписать запись. Под косым светом он замечает ещё одну метку. Поверните обложку, чтобы прочесть её."],
    evidence:"Солнце остаётся на поверхности. Под косым светом проступает шифр R-17. Отложим вывод о мельнице, пока не найдём запись.",
    takeaway:"Первое впечатление можно подвергнуть сомнению и проверить независимо."
  },
  {
    name:"Бенедикт Спиноза", method:"Дедукция", place:"Каталог", icon:"◇", loot:"Запись о поставке",
    intro:"В «Этике» я связываю каждое положение с его основаниями. Попробуем так же восстановить запись о поставке.",
    question:"Перед нами несколько записей. За какую возьмёмся первой?",
    routes:["Начнём с похожего рисунка солнца", "Найдём цепочку по шифру R-17"], correct:1,
    scene:["Из ящика выпали полоски. Соберите цепочку от номера рукописи до происхождения бумаги.", "Рисунок ведёт к карточке переплётной мастерской. Там описан переплёт. Соберите по номерам цепочку, которая проследит саму бумагу."],
    evidence:"Рукопись R-17 сделана из партии Л-4. В описи Л-4 отмечена как поставка Лунной мельницы. Откуда тогда взялось солнце?",
    takeaway:"Дедукция требует, чтобы каждая посылка обосновывала следующий шаг."
  },
  {
    name:"Готфрид Лейбниц", method:"Достаточное основание", place:"Печатный пресс", icon:"☼", loot:"Пробный оттиск",
    intro:"Мы знаем, откуда бумага. Теперь нужно понять, почему на ней оказался именно этот след. Объяснение должно учитывать, как он возник.",
    question:"Как проверим, могло ли солнце появиться уже в архиве?",
    routes:["Сравним пробу с оттиском архивной печати", "Сравним рисунки на двух обложках"], correct:0,
    scene:["В архиве сохранилась латунная печать. Положите пробный лист и опустите пресс, чтобы сравнить следы.", "У рисунков одинаковые лучи, но это пока только сходство. Установите печать и проверьте, какой след она оставляет."],
    evidence:"Оттиск архива повторяет солнце и скол на нижнем луче. Журнал пресса фиксирует тиснение обложки R-17 после поступления партии Л-4.",
    takeaway:"Причину следа объясняют совпавший отпечаток и запись о применении печати."
  },
  {
    name:"Карл Поппер", method:"Проверка гипотезы", place:"Световой стол", icon:"◉", loot:"Лист без знака",
    intro:"Даже удачная догадка может оказаться ошибочной. Скажем заранее, какое наблюдение заставит нас её пересмотреть.",
    question:"Хранитель уверен, что каждый лист Лунной мельницы имеет водяной знак. Где проверим его правило?",
    routes:["Проверим для начала лист другой мельницы", "Возьмём лист Л-4 с подтверждённым происхождением"], correct:1,
    scene:["Включите подсветку и сдвиньте лист Л-4 в центр рамки. На просвет видна вся область, где ожидался знак.", "На чужом листе видно клеймо, но правило касается Лунной мельницы. Возьмите лист Л-4, включите свет и выровняйте его в рамке."],
    evidence:"На листе партии Л-4 водяного знака нет. Он изготовлен на Лунной мельнице и служит контрпримером к правилу хранителя.",
    takeaway:"Один надёжный контрпример опровергает утверждение обо всех листах."
  }
];
const slips = ["Л-4 — поставка Лунной мельницы", "R-17 — рукопись из партии Л-4", "На обложке читается R-17"];
const order = [2,1,0];
const key = "noctua.sun.v1";
const empty = () => ({solved:[], route:null, closed:false, wing:0, clues:[0,0,0,0], tools:[false,false,false,false]});
function load() {
  try {
    const stored = JSON.parse(localStorage.getItem(key));
    if (stored && Array.isArray(stored.solved) && stored.solved.length <= caseFile.length &&
      stored.solved.every(choice => choice === 0 || choice === 1) &&
      [null,0,1].includes(stored.route) && typeof stored.closed === "boolean" && (stored.detour === undefined || typeof stored.detour === "boolean") &&
      (!stored.closed || stored.solved.length === caseFile.length)) {
      const initial=empty();
      return {...stored,
        wing:Number.isInteger(stored.wing)&&stored.wing>=0&&stored.wing<=Math.min(3,stored.solved.length)?stored.wing:Math.min(3,stored.solved.length),
        clues:initial.clues.map((_,i)=>i<stored.solved.length?3:([0,1,2,3].includes(stored.clues?.[i])?stored.clues[i]:0)),
        tools:initial.tools.map((_,i)=>i<stored.solved.length||stored.tools?.[i]===true||i===stored.solved.length&&stored.route!==null)
      };
    }
  } catch {}
  return empty();
}
let state = load();
let view = "";
let kit = [], board = [];
let active = 0;
let angle = 12, sequence = [], press = 0, lit = false, sample = {x:-2,y:1};
let sound = false, audio, noticeTimeout;
const $ = id => document.getElementById(id);
const modal = $("modal");
const room = ArchiveRoom($("world"), inspect, () => !modal.open);
const step = () => state.solved.length;
const detours = [
  ["Черновая этикетка", "Вы подписали этикетку как «Солнечная мельница». Пока это предположение. Декарт переворачивает рукопись и находит у края короткую насечку.", "Поднести лампу к краю"],
  ["Карточка переплётчика", "Солнце стоит на карточке мастерской, которая переплетала рукопись. На обороте есть графа «Партия бумаги», но она осталась пустой.", "Открыть каталог поставок"],
  ["Обложка с соседней полки", "Солнца на двух обложках похожи. У одного нижний луч целый, у другого край неровный. Рядом на прессе лежит латунная печать.", "Взять печать для пробы"],
  ["Лист другой мельницы", "На этом листе хорошо виден водяной знак. В журнале рядом с образцом указана Речная мельница.", "Достать лист Л-4 из сумки"]
];
const sceneNames = ["Осмотр обложки", "Карточки поставки", "Пробный оттиск", "Проверка листа"];
function currentObjective() {
  const i=state.wing;
  if(i<step())return i===3?"Сопоставьте улики на доске дела.":"Улика собрана. Дверь в следующий зал открыта.";
  if(state.clues[i]!==3)return "Осмотрите два предмета в зале. Их записи помогут подготовить проверку.";
  if(!state.tools[i])return "Записи собраны. Подготовьте опыт у стола философа.";
  return "Поговорите с философом и завершите проверку.";
}
function save() { try { localStorage.setItem(key, JSON.stringify(state)); } catch {} }
function button(action, text, style="outline", attrs="") {
  return '<button class="'+style+'" data-action="'+action+'" '+attrs+'>'+text+'</button>';
}
function ping() {
  if (!sound) return;
  try {
    audio ??= new (window.AudioContext || window.webkitAudioContext)();
    const osc=audio.createOscillator(), level=audio.createGain(), time=audio.currentTime;
    osc.type="sine";osc.frequency.setValueAtTime(580,time);osc.frequency.exponentialRampToValueAtTime(350,time+.14);
    level.gain.setValueAtTime(.08,time);level.gain.exponentialRampToValueAtTime(.001,time+.2);
    osc.connect(level);level.connect(audio.destination);osc.start();osc.stop(time+.21);
  } catch {}
}
function notice(text) {
  clearTimeout(noticeTimeout);
  $("notice").textContent=text;
  noticeTimeout=setTimeout(() => {$("notice").textContent="";},3000);
}
function render() {
  const pos=step(), i=state.wing, wing=wings[i], done=i<pos;
  room.enter(i);
  $("wing-name").textContent=wing.name;
  $("wing-area").textContent=wing.area;
  $("field").style.setProperty("--wing-accent",wing.color);
  $("objective").textContent=state.closed?"Каталожная запись исправлена.":currentObjective();
  const target = state.closed ? "Открыть итог" : done ? wing.places[3] :
    state.clues[i]!==3 ? wing.places[state.clues[i]&1?1:0] : wing.places[2];
  $("advance").innerHTML=target+' <b aria-hidden="true">→</b>';
  $("bag-count").textContent=pos+" / "+caseFile.length+" улик";
  $("wings").innerHTML=wings.map((w,j)=>button("wing",
    '<span class="wing-symbol" aria-hidden="true">'+w.symbol+'</span><span>'+w.name+'</span>',
    "wing-tab"+(i===j?" selected":""),'data-index="'+j+'" '+(j>pos?"disabled":i===j?'aria-current="location"':""))).join("");
  const inspected = [Boolean(state.clues[i]&1),Boolean(state.clues[i]&2),done,false];
  const nextSpot = done?3:state.clues[i]!==3?(state.clues[i]&1?1:0):2;
  $("markers").innerHTML=room.stations.map((station,j)=>
    button("place",inspected[j]?"✓":["•","•","✦","→"][j],"marker"+(nextSpot===j?" active":inspected[j]?" finished":""),
      'data-index="'+j+'" aria-label="'+wing.places[j]+' на карте" style="left:'+station.x/544*100+'%;top:'+station.marker/284*100+'%"')
  ).join("");
  $("places").innerHTML=wing.places.map((place,j)=>button("place",'<span class="place-icon" aria-hidden="true">'+
    (inspected[j]?"✓":["✧","◇","✦","→"][j])+'</span>'+place,"place"+(nextSpot===j?" current":""),'data-index="'+j+'"')).join("");
  $("items").innerHTML=caseFile.map((c,i)=>button("item",'<span class="loot" aria-hidden="true">'+(i<pos?c.icon:"·")+'</span><span><small>Улика '+(i+1)+'</small><strong>'+(i<pos?c.loot:"Ещё не найдена")+'</strong></span>',"item"+(i<pos?" found":""),'data-index="'+i+'" '+(i>=pos?"disabled":""))).join("");
}
function show(kind, label, html, replayAnimation=true) {
  view=kind;
  $("modal-kicker").textContent=label;
  $("modal-content").innerHTML=html;
  if (replayAnimation && modal.open) {
    const sheet=$("modal-content").firstElementChild;
    if (!matchMedia("(prefers-reduced-motion: reduce)").matches) sheet.animate([{opacity:.2,transform:"translateY(6px)"},{opacity:1,transform:"translateY(0)"}],{duration:220,easing:"ease-out"});
  }
  if (!modal.open) {room.stop();modal.showModal();}
  $("modal-title").focus({preventScroll:true});
}
function title(text) { return '<h2 id="modal-title" tabindex="-1">'+text+'</h2>'; }
function sheet(text) { return '<section class="sheet">'+text+'</section>'; }
function portrait(index) {
  const canvas=$("portrait");
  if (!canvas) return;
  const g=canvas.getContext("2d");
  const palettes=[["#694b39","#302624","#302a23","#c7a27c"],["#516253","#362d28","#423127","#d2b08b"],["#5f5262","#352a33","#c0aaa0","#cea58f"],["#465961","#252e32","#cfc5ae","#d7af8c"]];
  const [bg,coat,hair,skin]=palettes[index];
  const rect=(x,y,w,h,color)=>{g.fillStyle=color;g.fillRect(x,y,w,h);};
  rect(0,0,68,70,bg);rect(3,3,62,64,"#151d1970");
  for(let y=7;y<66;y+=4)for(let x=8+(y%3);x<63;x+=5)rect(x,y,1,1,"#e4c89426");
  rect(17,54,37,13,coat);rect(11,60,48,7,coat);rect(26,48,18,12,skin);
  if(index!==3){rect(19,17,34,32,hair);rect(16,26,10,27,hair);rect(46,25,10,27,hair);rect(22,13,26,9,hair);}
  else{rect(24,17,25,31,skin);rect(23,15,27,10,hair);rect(21,20,5,15,hair);rect(46,20,6,15,hair);}
  rect(25,24,24,21,skin);rect(28,44,16,6,skin);rect(32,30,3,3,"#42332e");rect(43,30,3,3,"#42332e");
  rect(38,31,3,8,"#ae8568");rect(33,42,10,1,"#764e44");
  if(index===0){rect(31,39,13,2,hair);rect(35,44,6,4,hair);}
  if(index===3){rect(27,28,11,7,"#3a3931");rect(39,28,11,7,"#3a3931");rect(29,30,7,3,skin);rect(41,30,7,3,skin);rect(37,30,4,2,"#3a3931");}
  rect(24,51,10,7,"#e6d1a8");rect(39,51,10,7,"#e6d1a8");rect(34,55,5,10,"#937a50");
}
function talk(index, question=false) {
  const c=caseFile[index];
  const content='<div class="conversation"><canvas id="portrait" width="68" height="70" aria-hidden="true"></canvas><div><div class="label">'+c.method+'</div>'+title(c.name)+'<p class="speech">'+(question?c.question:c.intro)+'</p></div></div>';
  const actions=question
    ?'<div class="routes">'+c.routes.map((r,i)=>button("route",r+" <span aria-hidden='true'>↗</span>","outline",'data-index="'+i+'"')).join("")+'</div>'
    :'<div class="controls">'+button("question","Продолжить разговор →","gold")+'</div>';
  show(question?"question":"talk",c.place,sheet(content+actions));
  portrait(index);
}
function enterWing(index) {
  if(index>step())return;
  state.wing=index;save();kit=[];render();ping();
  if(modal.open)modal.close();
}
function inspect(index) {
  active=state.wing;
  const wing=wings[active];
  if(index<2){
    const [heading,description]=wing.clues[index];
    show("clue",wing.name,sheet(title(heading)+'<div class="note-paper">'+description+'</div><div class="controls">'+
      button("clue",state.clues[active]&(1<<index)?"Вернуться в зал":"Занести в журнал","gold",'data-index="'+index+'"')+'</div>'));
    return;
  }
  if(index===3){
    if(active>=step()){
      show("locked",wing.name,sheet(title("Проход закрыт")+'<p class="intro">Сначала закончите проверку в этом зале.</p>'));
      return;
    }
    if(active===3){if(state.closed)final();else evidenceBoard();return;}
    enterWing(active+1);
    return;
  }
  if(active<step()){journal(active);return;}
  if(state.clues[active]!==3&&!state.tools[active]){
    show("locked",wing.name,sheet('<div class="conversation"><canvas id="portrait" width="68" height="70" aria-hidden="true"></canvas><div>'+title(caseFile[active].name)+
      '<p class="speech">Осмотрите два места в зале и запишите, что найдёте. Тогда у нас будет с чего начать.</p></div></div>'));
    portrait(active);
    return;
  }
  if(!state.tools[active]){kit=[];setup();return;}
  if(state.route===null)talk(active);
  else followRoute();
}
function setup(message="") {
  const wing=wings[active];
  const dials=active===0||active===2;
  const groups=active===2?wing.tiles:wing.solution.map(()=>wing.tiles);
  const controls=dials?'<div class="dial-list">'+groups.map((values,i)=>
    button("dial",'<small>'+["I","II","III"][i]+'</small><strong>'+values[kit[i]??0]+'</strong>','dial','data-index="'+i+'"')).join("")+'</div>':
    '<div class="slips">'+wing.tiles.map((label,i)=>button("kit-add",label,"slip",'data-index="'+i+'" '+(kit.includes(i)||kit.length>=wing.solution.length?"disabled":""))).join("")+
    '</div><div class="rack">'+wing.solution.map((_,i)=>button("kit-remove",wing.tiles[kit[i]]??"Пусто","slot",'data-index="'+i+'" '+(i>=kit.length?"disabled":""))).join("")+'</div>';
  show("setup",wing.name,sheet(title(wing.puzzle)+'<p class="intro">'+wing.directions+'</p><div class="panel">'+controls+'</div>'+
    '<p class="response" role="status">'+message+'</p><details class="notes"><summary>Свериться с записками</summary>'+
    wing.clues.map(([heading,text])=>'<p><b>'+heading+'</b> · '+text+'</p>').join("")+'</details><div class="controls">'+
    button("confirm-kit","Проверить настройку","gold")+'</div>'),false);
}
function recordTool() {
  const wing=wings[active];
  if(!wing.solution.every((value,i)=>value===(kit[i]??(active===0||active===2?0:-1)))){
    setup("Проверка не сошлась. Сверьте порядок и значения с записками.");
    return;
  }
  state.tools[active]=true;save();render();ping();
  show("ready",wing.name,sheet(title(wing.tool)+'<p class="intro">Можно начинать проверку.</p><div class="controls">'+button("meet","Позвать философа →","gold")+'</div>'));
}
const conclusions=[
  ["Откуда бумага рукописи? ",1],
  ["Откуда солнце на обложке? ",2],
  ["Что опровергает правило о водяном знаке? ",3]
];
function evidenceBoard(message="") {
  const cards=caseFile.map((c,i)=>button("board-card",c.loot,"outline"+(board.includes(i)?" selected":""),'data-index="'+i+'" aria-pressed="'+board.includes(i)+'"')).join("");
  const slots=conclusions.map(([question],i)=>'<div class="board-row"><span>'+question+'</span>'+
    button("board-remove",caseFile[board[i]]?.loot??"Место для улики","slot",'data-index="'+i+'" '+(board[i]===undefined?"disabled":""))+'</div>').join("");
  show("board","Дело № 01",sheet(title("Доска дела")+'<p class="intro">Выберите улики по порядку. Если нужно изменить выбор, нажмите на заполненное место.</p>'+
    '<div class="controls">'+cards+'</div><div class="panel">'+slots+'</div><p class="response" role="status">'+message+'</p><div class="controls">'+
    button("publish","Исправить карточку","gold",'id="publish" '+(board.length!==3?"disabled":""))+'</div>'),false);
}
function followRoute() {
  const c=caseFile[active];
  if(state.route===c.correct||state.detour){work(true);return;}
  const [heading,description,action]=detours[active];
  show("detour",c.name,sheet(title(heading)+'<p class="intro">'+description+'</p><div class="controls">'+button("detour",action+" →","gold")+'</div>'));
}
function work(animate=false) {
  const c=caseFile[active], alternative=state.route!==c.correct;
  let panel, action;
  if(active===0){
    panel='<div class="panel"><div class="folio paper"><span class="seal" aria-hidden="true">☼</span><span class="code" id="code"></span><span class="glare" id="glare"></span></div><label class="range-row"><span>Угол света</span><input id="angle" type="range" min="0" max="100" value="'+angle+'"></label><p class="signals" id="angle-status"></p></div>';
    action=button("finish","Записать шифр","gold",'id="finish"');
  }else if(active===1){
    panel='<div class="panel"><div class="panel-label">Карточки</div><div class="slips">'+slips.map((text,i)=>button("slip",text,"slip",'data-index="'+i+'" '+(sequence.includes(i)?"disabled":""))).join("")+'</div><div class="panel-label">Цепочка в каталоге</div><div class="rack">'+slips.map((_,i)=>button("remove",'<span class="slot-number">'+(i+1)+'</span>'+(slips[sequence[i]]??"Пусто"),"slot"+(sequence.length>i?" populated":""),'data-index="'+i+'" '+(sequence.length<=i?"disabled":""))).join("")+'</div></div>';
    action=button("finish","Сверить цепочку","gold",'id="finish" '+(sequence.length!==3?"disabled":""));
  }else if(active===2){
    panel='<div class="panel"><div class="press-bed"><div><div class="press-die">☼</div><div class="panel-label">Печать архива</div></div><div><div class="sample '+(press?"paper":"blank")+'">'+(press===3?"☼":press?"":"Пустая станина")+'</div><div class="panel-label">'+["На столе","Лист под печатью","Пресс опущен","Пробный оттиск"][press]+'</div></div></div><div class="bench-controls">'+["Положить лист","Опустить пресс","Поднять пресс"].map((t,i)=>button("press",t,press===i?"emph":"",'data-index="'+i+'" '+(press!==i?"disabled":""))).join("")+'</div></div>';
    action=button("finish","Сверить оттиски","gold",'id="finish" '+(press!==3?"disabled":""));
  }else{
    panel='<div class="panel"><div class="light-bed"><div class="lightbox" id="lightbox" aria-label="Лист Л-4. Перетащите в рамку или используйте кнопки со стрелками."><canvas id="light-canvas" width="350" height="135"></canvas></div><div class="dpad" aria-label="Сдвинуть лист">'+["Вверх","Влево","Вниз","Вправо"].map((t,i)=>button("nudge",["↑","←","↓","→"][i],"",'data-index="'+i+'" aria-label="'+t+'"')).join("")+'</div></div><div id="register" class="register"></div><div class="bench-controls">'+button("light",lit?"Погасить свет":"Включить свет")+'</div></div>';
    action=button("finish","Записать наблюдение","gold",'id="finish"');
  }
  show("work",c.name,sheet(title(sceneNames[active])+'<p class="intro">'+c.scene[Number(alternative)]+'</p>'+panel+
    '<p class="response" id="response" role="status"></p><div class="controls">'+action+
    '<details class="notes hint"><summary>Подсказка</summary><p>'+[
      "Доведите полосу света почти до правого края. Шифр станет различим.",
      "Начните с наблюдения на обложке, затем найдите номер партии и откуда она поступила.",
      "Нужны три действия. Бумага, нажим, затем осмотр результата.",
      "Включите лампу и доведите лист стрелками до центра пунктирной рамки."
    ][active]+'</p></details></div>'),animate);
  if(active===0)updateAngle();
  if(active===3){updateLight();enableDrag();}
}
function updateAngle() {
  const seen=angle>=68&&angle<=94;
  $("glare").style.left=(angle-19)+"%";
  $("code").textContent=seen?"R-17":"····";
  $("angle-status").textContent=seen?"Шифр читается":"Свет скользит по обложке";
  $("finish").disabled=!seen;
}
function updateLight() {
  const centered=sample.x===0&&sample.y===0;
  $("lightbox").classList.toggle("lit",lit);$("finish").disabled=!(lit&&centered);
  $("register").textContent=lit&&centered?"Лист в рамке · водяного знака не видно":lit?"Совместите края листа с рамкой":"Лампа погашена";
  const el=$("light-canvas"),g=el.getContext("2d");
  g.clearRect(0,0,350,135);
  g.setLineDash([5,4]);g.lineWidth=2;g.strokeStyle="#6b593b";g.strokeRect(108,29,134,76);g.setLineDash([]);
  const x=108+sample.x*19,y=29+sample.y*12;
  g.fillStyle=lit?"#f2e4b7":"#c0ad81";g.fillRect(x,y,134,76);g.strokeStyle="#9a8054";g.strokeRect(x,y,134,76);
  g.strokeStyle="#a8935f88";for(let j=0;j<7;j++){g.beginPath();g.moveTo(x+12,y+13+j*7);g.lineTo(x+122,y+13+j*7);g.stroke();}
  g.fillStyle="#635138";g.font="bold 14px monospace";g.fillText("Л-4",x+15,y+64);
}
function enableDrag() {
  const node=$("lightbox");let origin=null;
  node.addEventListener("pointerdown",e=>{node.setPointerCapture(e.pointerId);origin={x:e.clientX,y:e.clientY,sx:sample.x,sy:sample.y};});
  node.addEventListener("pointermove",e=>{
    if(!origin)return;
    const r=node.getBoundingClientRect();
    sample.x=clamp(origin.sx+Math.round((e.clientX-origin.x)/r.width*350/19));
    sample.y=clamp(origin.sy+Math.round((e.clientY-origin.y)/r.height*135/12));
    updateLight();
  });
  node.addEventListener("lostpointercapture",()=>{origin=null;});
}
const clamp = n => Math.min(3,Math.max(-3,n));
function resetPuzzle() {angle=12;sequence=[];press=0;lit=false;sample={x:-2,y:1};}
function finish() {
  if(active!==step()||state.route===null||$("finish").disabled)return;
  if(active===1 && !sequence.every((v,i)=>v===order[i])){
    $("response").textContent="Цепочка обрывается. Нажмите на карточку в нижнем ряду, чтобы переместить её.";
    return;
  }
  const c=caseFile[active];
  state.solved.push(state.route);state.route=null;state.detour=false;save();render();resetPuzzle();ping();
  show("evidence",c.name,sheet('<div class="label">В сумку добавлена улика</div>'+title(c.loot)+'<p class="intro">'+c.evidence+'</p><div class="notes"><p>'+c.takeaway+'</p></div><div class="controls">'+
    button("close","Вернуться в зал","gold")+'</div>'));
}
function journal(index) {
  const found=state.solved.map((choice,i)=>({i,choice,c:caseFile[i]}));
  const clueEntries=index===undefined?wings.map((wing,j)=>wing.clues.map(([heading,text],k)=>
    state.clues[j]&(1<<k)?'<article class="journal-entry"><div class="label">'+wing.name+'</div><h3>'+heading+'</h3><p>'+text+'</p></article>':"").join("")).join(""):"";
  const entries=(index===undefined?found:found.filter(item=>item.i===index)).map(({c,choice})=>
    '<article class="journal-entry"><div class="label">'+c.name+'</div><h3>'+c.loot+'</h3><p>'+c.evidence+'</p><p>Выбранный ход — '+c.routes[choice].toLowerCase()+'.</p></article>').join("");
  show("journal","Записи архивиста",sheet(title("Журнал расследования")+((entries+clueEntries)||'<p class="intro">Пока здесь пусто. Осмотрите предметы в зале.</p>')+'<div class="controls">'+button("close","К залу","gold")+'</div>'));
}
function final() {
  if(step()!==caseFile.length)return;
  state.closed=true;save();render();ping();
  const score=state.solved.filter((choice,i)=>choice===caseFile[i].correct).length;
  show("final","Дело закрыто",sheet('<div class="end-seal" aria-hidden="true">☼</div>'+title("Запись исправлена")+
    '<p class="intro">Утром хранитель снимет старую этикетку. Рукопись возвращается на полку с новой записью.</p>'+
    '<div class="result-card"><div class="label">Карточка R-17</div><strong>Бумага Лунной мельницы</strong><p>Солнце на обложке — печать архива. Источник бумаги подтверждён описью, а происхождение оттиска — журналом пресса и пробой.</p></div>'+
    '<p class="response">Собрано улик: 4 из 4. Точные первые ходы: '+score+' из 4.</p><div class="controls">'+button("journal","Открыть журнал","gold")+button("restart-check","Начать заново")+'</div>'));
}
document.addEventListener("input",e=>{if(e.target.id==="angle"){angle=Number(e.target.value);updateAngle();}});
document.addEventListener("click",e=>{
  const node=e.target.closest("[data-action]");
  if(!node)return;
  e.preventDefault();
  const index=Number(node.dataset.index);
  switch(node.dataset.action){
    case "map":
    case "close": if(modal.open)modal.close();break;
    case "sound": sound=!sound;node.textContent=sound?"Звук вкл.":"Звук выкл.";node.setAttribute("aria-pressed",String(sound));ping();break;
    case "place": room.go(index);break;
    case "wing": enterWing(index);break;
    case "advance":
      if(state.closed)final();
      else if(state.wing<step())room.go(3);
      else if(state.clues[state.wing]!==3)room.go(state.clues[state.wing]&1?1:0);
      else room.go(2);
      break;
    case "clue": state.clues[active]|=1<<index;save();render();ping();modal.close();break;
    case "dial": {
      const wing=wings[active];
      const values=active===2?wing.tiles[index]:wing.tiles;
      kit[index]=((kit[index]??0)+1)%values.length;setup();break;
    }
    case "kit-add": kit.push(index);setup();break;
    case "kit-remove": kit.splice(index,1);setup();break;
    case "confirm-kit": recordTool();break;
    case "meet": talk(active);break;
    case "board-card": {
      const previous=board.indexOf(index);
      if(previous>=0)board.splice(previous,1);
      else if(board.length<conclusions.length)board.push(index);
      evidenceBoard();break;
    }
    case "board-remove": board.splice(index,1);evidenceBoard();break;
    case "publish":
      if(conclusions.every(([,expected],i)=>board[i]===expected))final();
      else evidenceBoard("Одна из улик отвечает на другой вопрос. Сверьте выводы с журналом.");
      break;
    case "item": journal(index);break;
    case "journal": journal();break;
    case "help":
      show("help","Управление",sheet(title("Как играть")+
        '<ol class="help-list"><li>Перемещайтесь стрелками, нажимайте на пол или выбирайте место на карте. Нажмите Enter, чтобы осмотреть ближайшее место.</li><li>Сначала осмотрите два места в зале и используйте записи для настройки прибора. Затем поговорите с философом и проведите проверку.</li><li>Улика открывает следующую дверь. В конце сопоставьте находки на доске дела. Записи и прогресс сохраняются в браузере.</li></ol><div class="controls">'+button("close","Вернуться в зал","gold")+'</div>'));break;
    case "question": if(view==="talk")talk(active,true);break;
    case "route": if(view==="question"&&state.route===null){state.route=index;save();resetPuzzle();ping();followRoute();}break;
    case "detour": if(view==="detour"){state.detour=true;save();work(true);}break;
    case "slip": sequence.push(index);work();break;
    case "remove": sequence.splice(index,1);work();break;
    case "press": if(index===press){press++;ping();work();}break;
    case "light": lit=!lit;work();break;
    case "nudge":
      if(index===0)sample.y=clamp(sample.y-1);
      if(index===1)sample.x=clamp(sample.x-1);
      if(index===2)sample.y=clamp(sample.y+1);
      if(index===3)sample.x=clamp(sample.x+1);
      updateLight();break;
    case "finish": finish();break;
    case "final": final();break;
    case "restart-check":
      show("restart","Солнечный оттиск",sheet(title("Начать расследование заново?")+
        '<p class="intro">Сумка и журнал будут очищены.</p><div class="controls">'+button("restart","Очистить дело","gold")+button("final","К итогу")+'</div>'));break;
    case "restart": state=empty();kit=[];board=[];save();resetPuzzle();modal.close();room.reset();render();notice("Начато новое расследование");break;
  }
});
render();

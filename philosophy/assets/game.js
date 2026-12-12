"use strict";
const rooms = [
  {
    name:"Рене Декарт", short:"Декарт", room:"Зеркальная", color:"#ffd096", symbol:"◈", method:"Методическое сомнение", mode:"mirror", source:3,
    intro:"Сон бывает таким же убедительным, как явь. Попробуй найти то, что выдержит даже сомнение в собственных глазах.",
    observation:"В зеркале отражается пламя. За стеклом есть рычаг, который меняет то, что ты видишь.",
    changed:"Линза Канта обнаруживает скрытый экран. Теперь ты знаешь, что пламя можно показать и без огня.",
    question:["Что остаётся достоверным, даже если отражение обмануло тебя?","Что ты можешь утверждать с уверенностью, пока сомневаешься в изображении?"],
    options:[["За стеклом горит свеча","Сейчас я мыслю","Зеркало показывает весь дом"],["На экране настоящий огонь","Линза показывает всё как есть","Я существую, пока мыслю"]],
    solution:[[1],[2]], hint:"Чтобы усомниться в самом мышлении, уже нужно мыслить.",
    reward:"Искра сомнения", opening:"Из зеркала выпала первая искра. Ты перестал доверять всем отражениям в доме.",
    ending:["Свет сомнения","Ты оставляешь одну свечу перед зеркалом. Её отражение множится по дому. На раме ты вырезаешь вопрос «Откуда я это знаю?» — с него начнётся путь следующего посетителя."]
  },
  {
    name:"Бенедикт Спиноза", short:"Спиноза", room:"Библиотека", color:"#badd88", symbol:"◇", method:"Геометрический метод", mode:"order", source:0,
    intro:"Я выстраиваю рассуждение как в геометрии. Разложи карточки так, чтобы было видно, какие посылки поддерживают вывод.",
    observation:"На столе три полоски. Две — посылки, третья — вывод. Цепочка начнётся с общего правила.",
    changed:"В свете искры Декарта на полке обнаружилась вторая колода. Она проверяет, что можно заключить по фотографии двери.",
    question:["Как связать три карточки в доказательство?","Где заканчивается вывод, если снимок показывает закрытую дверь?"],
    options:[["Значит, контур печати круглый","Это круглая печать","У круглых печатей круглый контур"],["На снимке дверь закрыта","Снимок показывает один момент","Дверь была закрыта в момент снимка"]],
    solution:[[2,1,0],[1,0,2]], hint:"Сначала правило, затем конкретный случай, после него вывод.",
    reward:"Искра доказательства", opening:"Первая искра появилась над цепочкой посылок. Между комнатами проступили соединительные линии.",
    ending:["Свет доказательства","Ты соединяешь пять ламп медными проводами. На плане остаётся видна вся цепь. Если погаснет лампа, каждый сможет проследить, где оборвалось соединение."]
  },
  {
    name:"Готфрид Лейбниц", short:"Лейбниц", room:"Часовая", color:"#ff9a74", symbol:"❖", method:"Достаточное основание", mode:"switches", source:1,
    intro:"Фонарь может гореть по разным причинам. Найди условия, которые вместе объяснят именно этот случай.",
    observation:"Предохранитель цел. Для этой цепи нужны ток и замкнутый контакт. Медный звонок подключён отдельно.",
    changed:"Цепочка Спинозы проявила вторую схему. Ток уже подаётся, но выгорел предохранитель.",
    question:["Замкни цепь и зажги пробный фонарь.","Восстанови цепь, в которой ток уже есть."],
    options:[["Подать ток","Включить звонок","Замкнуть контакт"],["Замкнуть контакт","Заменить предохранитель","Включить звонок"]],
    solution:[[0,2],[0,1]], hint:"Сверься с табличкой. Звонок работает в другой цепи.",
    reward:"Искра основания", opening:"Дом впервые отозвался коротким гудением. Ты запомнил, какие условия заставили фонарь загореться.",
    ending:["Свет основания","Ты восстанавливаешь главный механизм дома. Лампы загораются одна за другой. Под каждой ты оставляешь записку о том, что приводит её в действие."]
  },
  {
    name:"Иммануил Кант", short:"Кант", room:"Обсерватория", color:"#efb3ee", symbol:"✦", method:"Опыт и устройство познания", mode:"align", source:2,
    intro:"Опыт даёт нам наблюдения. Чтобы связать их в одно событие, мы располагаем их во времени и пространстве. Посмотри на записи наблюдателя.",
    observation:"На карточке указано: звезда двигалась с востока к западу. На востоке её отметили раньше, на западе — позже.",
    changed:"Исправленные часы Лейбница помогли проверить время. Запись уточнена: сначала звезда была на западе, затем на востоке.",
    question:["Вставь наблюдения в рамку времени.","Исправь схему по часам Лейбница."],
    options:[["Восток","Запад"],["Восток","Запад"]],
    solution:[[0,1],[1,0]], hint:"Сначала установи направление в ячейке «Раньше», затем в ячейке «Позже».",
    reward:"Искра опыта", opening:"С первой искрой звёздная карта развернулась в потолке. Дом больше не казался замкнутым.",
    ending:["Свет опыта","Ты поднимаешь фонарь к стеклянной крыше. Его луч соединяет карту с настоящим небом. На столе остаются карта и место для новых наблюдений."]
  },
  {
    name:"Карл Поппер", short:"Поппер", room:"Лаборатория", color:"#9fc7ff", symbol:"◎", method:"Критический рационализм", mode:"experiment", source:3,
    intro:"У гипотезы должен быть риск оказаться ошибочной. Заранее назови результат, при котором от неё придётся отказаться.",
    observation:"Гипотеза утверждает, что каждый солнечный лист даёт светлое пятно. Источник света проверен. Три образца подписаны.",
    changed:"Обсерватория дала эталонную метку. Теперь проверяем конкретное обещание: все лунные листы имеют такую метку.",
    question:["Какой образец может опровергнуть гипотезу о солнечных листах?","Какой образец может опровергнуть правило о лунных листах?"],
    options:[["Солнечный лист со светлым пятном","Лунный лист без пятна","Солнечный лист без пятна"],["Лунный лист без метки","Солнечный лист без метки","Лунный лист с меткой"]],
    solution:[[2],[0]], hint:"Ищи случай, который входит в заявленную группу и нарушает её правило.",
    reward:"Искра проверки", opening:"Лампа мигнула над контрпримером. Ты понял, что даже правила этого дома можно испытывать.",
    ending:["Свет проверки","Ты оставляешь главную лампу у дверей лаборатории. Рядом лежит журнал проверок. Каждый новый посетитель сможет проверить, при каких условиях свет снова погаснет."]
  }
];
const key="philosophy.house.v1";
const fresh=()=>({path:[],variants:{},ending:false,finds:[]});
function load() {
  try {
    const data=JSON.parse(localStorage.getItem(key));
    if(data&&Array.isArray(data.path)&&data.path.every(id=>Number.isInteger(id)&&rooms[id])&&
      new Set(data.path).size===data.path.length&&data.variants&&typeof data.variants==="object"&&
      typeof data.ending==="boolean"&&(!data.ending||data.path.length===rooms.length))return {...data,
      finds:Array.isArray(data.finds)?[...new Set(data.finds.filter(i=>Number.isInteger(i)&&hallFinds[i]))]:[]
    };
  }catch{}
  return fresh();
}
let state=load(), active=null, view="", picks=[], mirror=false;
const $=id=>document.getElementById(id);
const modal=$("modal");
const room=ArchiveRoom($("world"),inspect,()=>active!==null&&!modal.open);
const corridor=HouseCorridor($("hall-world"),hallInteract,hallReport,()=>!modal.open,()=>state.path.length===rooms.length);
const accents=rooms.map(x=>x.color);
function save(){try{localStorage.setItem(key,JSON.stringify(state));}catch{}}
function button(action,text,style="outline",attributes=""){
  return '<button data-action="'+action+'" class="'+style+'" '+attributes+'>'+text+'</button>';
}
function landscape() {
  const g=$("landscape").getContext("2d"),w=960,h=550;
  const sky=g.createLinearGradient(0,0,0,h);sky.addColorStop(0,"#161428");sky.addColorStop(.62,"#48415f");sky.addColorStop(1,"#1c202f");
  g.fillStyle=sky;g.fillRect(0,0,w,h);
  const light=g.createRadialGradient(723,108,12,723,108,220);
  light.addColorStop(0,"#e4c08a45");light.addColorStop(1,"transparent");g.fillStyle=light;g.fillRect(490,0,460,350);
  let seed=300;
  function rnd(n){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296*n;}
  for(let i=0;i<340;i++){
    const x=rnd(w),y=rnd(h*.67),size=i%19===0?2.2:1;
    g.fillStyle=i%4?"#f3dab095":"#fae6da50";g.fillRect(x,y,size,size);
  }
  for(let j=0;j<4;j++){
    g.beginPath();g.moveTo(0,h);
    for(let x=0;x<=w;x+=5)g.lineTo(x,305+45*j+31*Math.sin(x*.007+j)+23*Math.cos(x*.014-j));
    g.lineTo(w,h);g.fillStyle=["#544362","#42364f","#332a43","#242335"][j];g.fill();
  }
  for(let i=0;i<75;i++){
    const x=rnd(w),y=414+rnd(97),t=7+rnd(46);
    g.fillStyle=i%3?"#252237":"#31263f";g.beginPath();
    g.moveTo(x-t*.22,y);g.lineTo(x,y-t);g.lineTo(x+t*.22,y);g.fill();
  }
}
function renderHouse() {
  const count=state.path.length;
  $("score").textContent=count+" / 5";
  $("sparks").innerHTML=rooms.map((r,i)=>'<i class="'+(i<count?"lit":"")+'"></i>').join("");
  const finalRoom=state.ending?rooms[state.path.at(-1)]:null;
  $("home").classList.toggle("enlightened",Boolean(finalRoom));
  $("home").style.setProperty("--ending-tint",finalRoom?.color??"#f2be78");
  $("roof-light").textContent=finalRoom?.symbol??"✷";
  $("roof-light").classList.toggle("ready",count===5);
  $("house-status").textContent=finalRoom?finalRoom.ending[0]+" · Путь завершён.":count===5?"Все искры собраны. На крыше зажглось окно.":count?rooms[state.path[0]].opening:"";
  $("house-route").textContent=count?state.path.map(i=>rooms[i].short).join(" → "):"";
  const primary=$("primary");
  primary.dataset.action=count===5?"seek-light":"hall";
  primary.innerHTML=(count===5?"Подняться к свету":count?"Вернуться в коридор":"Войти в дом")+' <span aria-hidden="true">→</span>';
  $("modules").innerHTML=rooms.map((r,i)=>{
    const n=state.path.indexOf(i);
    return button("seek",'<canvas width="272" height="142" aria-hidden="true"></canvas><span class="module-state" aria-hidden="true">'+(n===-1?r.symbol:n+1)+'</span><span class="module-label"><strong>'+r.room+'</strong><small>'+r.short+'</small></span>',"module"+(n!==-1?" done":""),'data-id="'+i+'" style="--accent:'+r.color+'"');
  }).join("");
  $("modules").querySelectorAll("canvas").forEach((c,i)=>c.getContext("2d").drawImage(room.background(i),0,0,c.width,c.height));
}
function enter(index) {
  if(!rooms[index])return;
  if(modal.open)modal.close();
  corridor.stop();active=index;picks=[];mirror=false;
  $("home").hidden=true;$("corridor").hidden=true;$("interior").hidden=false;
  $("interior").style.setProperty("--accent",accents[index]);
  room.enter(index);
  const r=rooms[index];
  $("room-tag").textContent=r.name;
  $("method").textContent=r.method;
  $("room-name").textContent=r.room;
  $("room-line").textContent=state.path.includes(index)?"Искра уже собрана. Здесь можно перечитать запись.":"Осмотри предметы или подойди к философу.";
  $("meet").textContent=state.path.includes(index)?"Посмотреть запись":"Поговорить с "+["Декартом","Спинозой","Лейбницем","Кантом","Поппером"][index];
  $("markers").innerHTML=[0,2,3].map((s,i)=>{
    const marker=room.stations[s];
    return button("move",["Предметы",r.short,"Дверь"][i],"marker",'data-id="'+s+'" style="left:'+marker.x/544*100+'%;top:'+marker.marker/284*100+'%"');
  }).join("");
  $("world").focus({preventScroll:true});window.scrollTo(0,0);
}
function walkHall(destination) {
  if(modal.open)modal.close();
  const fromRoom=hallDoors.find(door=>door.room===active);
  room.stop();active=null;
  $("home").hidden=true;$("interior").hidden=true;$("corridor").hidden=false;
  corridor.start(fromRoom?.x);
  if(destination)corridor.go(destination.x,destination);
  $("hall-world").focus({preventScroll:true});window.scrollTo(0,0);
}
function hallReport(zone,item) {
  $("hall-zone").textContent=zone;
  $("hall-title").textContent=item?.name??"Коридор";
  $("hall-hint").textContent=item?.room!==undefined?"Нажми Enter, чтобы открыть дверь.":
    item?"Нажми Enter, чтобы осмотреть.":"Стрелки или A и D · идти. Можно нажать на дверь или предмет.";
  const use=$("hall-use");
  use.disabled=!item;
  use.textContent=item?.room!==undefined?"Войти":"Осмотреть";
}
function hallInteract(item) {
  if(item.room!==undefined){enter(item.room);return;}
  if(item===hallLight){
    if(state.path.length===rooms.length)ending();
    else show("lantern","Верхнее крыло",item.name,'<p>В фонаре пять гнёзд. Свет появится, когда герой соберёт все искры.</p>');
    return;
  }
  const index=hallFinds.indexOf(item);
  if(!state.finds.includes(index)){state.finds.push(index);save();}
  show("find","Находки в доме",item.name,'<div class="paper"><p>'+item.description+'</p></div><div class="actions">'+button("close","Продолжить прогулку","gold")+'</div>');
}
function plan() {
  const sections=["Западное крыло","Центральная галерея","Верхнее крыло"];
  const cards=sections.map((label,i)=>{
    const doors=hallDoors.filter(d=>i===0?d.x<827:i===1?d.x>=827&&d.x<1430:d.x>=1430);
    return '<section class="plan-wing"><h3>'+label+'</h3>'+doors.map(d=>button("seek",'<strong>'+d.name+'</strong><span>'+rooms[d.room].name+(state.path.includes(d.room)?" · ✓":"")+'</span>',"plan-door",'data-id="'+d.room+'" style="--accent:'+d.color+'"')).join("")+
      (i===2?button("seek-light","Световой фонарь","plan-door"):"")+'</section>';
  }).join("");
  show("plan","Дом философии","План дома",'<p>Выбери дверь. Герой пройдёт к ней по коридору и войдёт в комнату.</p><div class="plan-grid">'+cards+'</div>');
}
function stepHall(direction) {
  const x=corridor.position(), stops=direction<0?[...hallDoors].reverse():hallDoors;
  const stop=stops.find(door=>direction*(door.x-x)>25);
  if(stop)corridor.go(stop.x);
  else if(direction>0)corridor.go(hallLight.x);
}
function home() {
  if(modal.open)modal.close();
  room.stop();corridor.stop();active=null;
  $("corridor").hidden=true;$("interior").hidden=true;$("home").hidden=false;renderHouse();
  $("primary").focus({preventScroll:true});window.scrollTo(0,0);
}
function variant(id) {
  return Number(state.path.includes(id)?state.variants[id]===1:state.path.includes(rooms[id].source));
}
function show(kind,kicker,title,body) {
  view=kind;
  $("modal-kicker").textContent=kicker;
  $("modal-content").innerHTML='<section class="sheet"><h2 id="modal-title" tabindex="-1">'+title+'</h2>'+body+'</section>';
  if(!modal.open){room.stop();corridor.pause();modal.showModal();}
  $("modal-title").focus({preventScroll:true});
}
function portrait(id) {
  const canvas=$("portrait");
  const ctx=canvas.getContext("2d");
  const hair=["#463138","#2d2531","#c4aa9f","#e1c6b0","#d4c6b9"][id];
  const coat=["#57405a","#657b49","#944b48","#7d5386","#476188"][id];
  const paper=["#7e535b","#61744f","#8e524b","#64446d","#425d87"][id];
  const fill=(x,y,w,h,color)=>{ctx.fillStyle=color;ctx.fillRect(x,y,w,h);};
  fill(0,0,45,47,paper);fill(3,3,39,42,"#221b2a60");
  fill(9,37,27,10,coat);fill(6,41,33,6,coat);fill(18,30,9,10,"#d0a07e");
  fill(13,11,20,22,hair);fill(16,16,15,14,"#e2b18e");fill(18,30,11,4,"#e2b18e");
  if(id<3) {fill(11,19,5,15,hair);fill(31,19,4,14,hair);}
  fill(19,22,2,2,"#392a31");fill(27,22,2,2,"#392a31");
  fill(22,25,3,2,"#b68071");fill(20,29,8,1,"#92645c");
  if(id===0)fill(19,27,10,1,hair);
  if(id===4){fill(17,21,15,1,"#403339");fill(17,22,1,3,"#403339");fill(31,22,1,3,"#403339");}
  fill(15,36,7,4,"#efcb99");fill(24,36,7,4,"#efcb99");
}
function inspect(spot) {
  if(active===null)return;
  if(spot===3){walkHall();return;}
  if(spot===2){talk();return;}
  const r=rooms[active];
  show("observe",r.room,"На столе",'<div class="paper"><p>'+(variant(active)?r.changed:r.observation)+'</p></div><div class="actions">'+button("talk","Поговорить →","gold")+'</div>');
}
function talk() {
  if(active===null)return;
  const r=rooms[active], done=state.path.includes(active);
  const text=done?'<p>Искру ты уже взял. Можешь вернуться к записи и вспомнить, как она появилась.</p>':'<p>'+r.intro+'</p>';
  show("talk",r.method,r.name,'<div class="speaker" style="--accent:'+r.color+'"><canvas id="portrait" width="45" height="47" aria-hidden="true"></canvas><div>'+text+(variant(active)?'<p>'+r.changed+'</p>':'')+'</div></div><div class="actions">'+button(done?"journal":"puzzle",done?"Открыть журнал":"Принять испытание →","gold")+'</div>');
  portrait(active);
}
function puzzle(feedback="") {
  const r=rooms[active], v=variant(active), labels=r.options[v], answer=r.solution[v];
  const multi=r.mode==="order"||r.mode==="align";
  const checked=r.mode==="switches"?picks.length>0:multi?picks.length===answer.length:picks.length===1;
  const options='<div class="tiles">'+labels.map((label,i)=>button("pick",label,picks.includes(i)?"selected":"",'data-id="'+i+'" aria-pressed="'+picks.includes(i)+'" '+(r.mode==="mirror"&&!mirror||multi&&picks.length===answer.length&&!picks.includes(i)?"disabled":""))).join("")+'</div>';
  let play=options;
  if(r.mode==="mirror")play='<div class="device"><div class="device-icon mirror'+(mirror?" dim":"")+'" aria-hidden="true">'+(mirror?"·":"✧")+'</div><span>'+(mirror?"Изображение погасло. Ты продолжаешь держать рычаг.":"В зеркале горит свеча.")+'</span></div><div class="actions">'+button("mirror","Потянуть рычаг","outline",mirror?"disabled":"")+'</div>'+options;
  if(multi)play+='<div class="tiles">'+answer.map((_,i)=>button("remove",((r.mode==="align"?["Раньше","Позже"][i]:(i+1))+"  ·  "+(labels[picks[i]]??"Пусто")),"slot",'data-id="'+i+'" '+(i>=picks.length?"disabled":""))).join("")+'</div>';
  if(r.mode==="switches") {
    const lit=picks.length===answer.length&&answer.every(i=>picks.includes(i));
    play+='<div class="device"><div class="device-icon bulb'+(lit?" glowing":"")+'" aria-hidden="true">☼</div><span role="status">'+(lit?"Пробный фонарь горит.":"Пробный фонарь погашен.")+'</span></div>';
  }
  if(r.mode==="experiment")play+='<div class="device"><div class="device-icon sample'+(picks.length?" glowing":"")+'" aria-hidden="true">'+(picks.length?"▤":"▱")+'</div><span>'+(picks.length?"Образец установлен. Лампа готова к проверке.":"Стол свободен. Выбери образец.")+'</span></div>';
  show("puzzle",r.name,"Испытание",
    '<div class="paper"><p>'+(v?r.changed:r.observation)+'</p></div><p class="question">'+r.question[v]+'</p>'+play+
    '<p class="feedback" role="status">'+feedback+'</p><details><summary>Подсказка</summary><p>'+r.hint+'</p></details><div class="actions">'+
    button("check",r.mode==="experiment"?"Испытать образец":"Проверить", "gold",checked?"":"disabled")+'</div>');
}
function select(id) {
  const mode=rooms[active].mode;
  if(["mirror","experiment"].includes(mode))picks=[id];
  else if(picks.includes(id))picks=picks.filter(x=>x!==id);
  else picks.push(id);
  puzzle();
}
function check() {
  if(view!=="puzzle"||state.path.includes(active))return;
  const r=rooms[active], v=variant(active), answer=r.solution[v];
  const values=r.mode==="switches"?[...picks].sort((a,b)=>a-b):picks;
  if(values.length!==answer.length||!answer.every((id,i)=>values[i]===id)){
    puzzle(r.mode==="experiment"?"Этот образец не опровергает правило. Проверь его происхождение и результат.":"Проверка не сошлась. Перечитай наблюдение и попробуй ещё раз.");
    return;
  }
  state.variants[active]=v;state.path.push(active);save();renderHouse();
  const affected=rooms.filter((other,i)=>other.source===active&&!state.path.includes(i));
  const influence=affected.length?"Искра изменила детали в комнате «"+affected[0].room+"».":"";
  show("spark",r.name,r.reward,'<div class="final-art" aria-hidden="true">'+r.symbol+'</div><p>'+r.hint+'</p>'+
    (influence?'<p>'+influence+'</p>':'')+'<div class="actions">'+button("hall",state.path.length===5?"В коридор к фонарю →":"Вернуться в коридор →","gold")+'</div>');
}
function journal() {
  const entries=state.path.map((id,i)=>{
    const r=rooms[id];
    return '<article class="entry"><div class="eyebrow">'+(i+1)+'. '+r.name+'</div><h3>'+r.reward+'</h3><p>'+(variant(id)?r.changed:r.observation)+'</p></article>';
  }).join("");
  const finds=state.finds.map(i=>hallFinds[i]).map(item=>'<article class="entry"><h3>'+item.name+'</h3><p>'+item.description+'</p></article>').join("");
  show("journal","Записи героя","Журнал",(entries||'<p>Пока искр нет. Загляни в одну из комнат.</p>')+(finds?'<details><summary>Находки в доме · '+state.finds.length+' / '+hallFinds.length+'</summary>'+finds+'</details>':""));
}
function ending() {
  if(state.path.length!==rooms.length)return;
  state.ending=true;save();renderHouse();
  const first=rooms[state.path[0]], last=rooms[state.path.at(-1)];
  show("ending","Просветление · 5 из 5",last.ending[0],'<div class="final-art" aria-hidden="true">'+last.symbol+'</div><p>'+first.opening+'</p><p>'+last.ending[1]+
    '</p><div class="actions">'+button("journal","Открыть журнал")+button("restart-question","Начать новый путь","gold")+'</div>');
}
document.addEventListener("click",event=>{
  const target=event.target.closest("[data-action]");
  if(!target||target.disabled)return;
  const id=Number(target.dataset.id);
  switch(target.dataset.action){
    case "plan":plan();break;
    case "hall":walkHall();break;
    case "seek":walkHall(hallDoors.find(d=>d.room===id));break;
    case "seek-light":walkHall(hallLight);break;
    case "hall-use":corridor.use();break;
    case "hall-step":stepHall(id);break;
    case "close":modal.close();break;
    case "move":room.go(id);break;
    case "observe":inspect(0);break;
    case "talk":talk();break;
    case "puzzle":picks=[];mirror=false;puzzle();break;
    case "mirror":mirror=true;puzzle();break;
    case "pick":select(id);break;
    case "remove":picks.splice(id,1);puzzle();break;
    case "check":check();break;
    case "journal":journal();break;
    case "ending":ending();break;
    case "restart-question":show("restart","Дом философии","Начать новый путь?",'<p>Пять искр и порядок посещения будут сброшены.</p><div class="actions">'+button("restart","Начать заново","gold")+button("ending","К концовке")+'</div>');break;
    case "restart": state=fresh();save();corridor.reset();home();break;
    case "guide":show("guide","Управление","Как играть",'<p>В коридоре стрелки или A и D двигают героя. Нажми на пол или дверь, чтобы подойти к ней. Enter открывает ближайшую дверь или осматривает предмет. План помогает найти дорогу.</p><p>В комнатах поговори с философами и собери искры. Находки в коридоре можно перечитать в журнале. Порядок искр влияет на испытания и концовку. Прогресс сохраняется в браузере.</p>');break;
  }
});
landscape();
renderHouse();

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
    question:["Зажги на тумбочке светильники, отмечающие нужные условия.","Ток уже подаётся. Зажги светильники для двух оставшихся условий."],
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
const philosophicalNotes=[
  {
    name:"Рене Декарт",method:"Методическое сомнение",
    idea:"Декарт предлагает временно усомниться во всём, что может оказаться ненадёжным: свидетельствах чувств, привычных убеждениях и даже математических рассуждениях. Цель сомнения — не отрицание ради отрицания, а поиск основания, которое выдержит проверку. В «cogito» он обнаруживает: пока я мыслю, невозможно отрицать сам факт происходящего мышления.",
    distinction:"«Я мыслю, следовательно, существую» удостоверяет существование мыслящего субъекта в момент мышления. Само по себе это ещё не доказывает, что внешний мир устроен именно так, как он нам представляется.",
    reflection:"Если чувства иногда обманывают, какие способы проверки помогают отличить ошибку от знания?"
  },
  {
    name:"Бенедикт Спиноза",method:"Геометрический метод",
    idea:"В «Этике» Спиноза строит изложение через определения, аксиомы, положения и доказательства. Он стремится показать связность мира и человеческой жизни, а не просто перечислить мнения. Его рационализм связан с представлением о единой бесконечной субстанции — Боге, или Природе (Deus sive Natura).",
    distinction:"Свобода у Спинозы — не произвольность и не отсутствие причин. Она связана с пониманием необходимости, собственных аффектов и причин, которые определяют наши поступки.",
    reflection:"Можно ли считать человека свободным, если его желания и поступки имеют причины?"
  },
  {
    name:"Готфрид Вильгельм Лейбниц",method:"Принцип достаточного основания",
    idea:"Принцип достаточного основания требует искать объяснение каждого факта: почему он существует именно так, а не иначе. Для Лейбница это не только правило бытового поиска причин, но и фундаментальный принцип рационального устройства мира. Он также различает истины разума и истины факта.",
    distinction:"Наличие основания не означает, что человек всегда способен его узнать. Объяснить ближайшую причину события и ответить, почему мир в целом устроен именно так, — вопросы разного уровня.",
    reflection:"Всегда ли у каждого события есть объяснение, даже если мы не можем его обнаружить?"
  },
  {
    name:"Иммануил Кант",method:"Условия возможности познания",
    idea:"Кант спрашивает не только, что мы знаем, но и при каких условиях опыт вообще становится возможным. Пространство и время выступают априорными формами чувственного созерцания, а категории рассудка помогают мыслить данные опыта как связное целое. Познание активно организует материал ощущений.",
    distinction:"Мы познаём явления — вещи такими, какими они даны в человеческом опыте. Вещь сама по себе не становится предметом теоретического знания простым устранением всех условий нашего восприятия и мышления.",
    reflection:"Можем ли мы выйти за пределы собственных способов воспринимать и мыслить мир?"
  },
  {
    name:"Карл Поппер",method:"Критический рационализм",
    idea:"Научная гипотеза должна допускать риск опровержения: необходимо заранее понимать, какое наблюдение или эксперимент вступит с ней в противоречие. Развитие знания происходит через выдвижение смелых предположений и их критическую проверку, а не через накопление только удобных подтверждений.",
    distinction:"Множество успешных проверок не превращает теорию в окончательно доказанную истину: она лишь выдержала эти проверки. Но неудачный результат тоже требует анализа измерений, приборов и вспомогательных предположений.",
    reflection:"Когда опровержение действительно разрушает теорию, а когда оно указывает на ошибку измерения или условий опыта?"
  },
  {
    name:"Ханс-Георг Гадамер",method:"Философская герменевтика",
    idea:"Гадамер рассматривает понимание как диалог между читателем и текстом, собеседником или традицией. Мы никогда не начинаем с абсолютной пустоты: у нас уже есть язык, опыт и предварительные ожидания. Встреча с другим смыслом может изменить наш собственный горизонт понимания.",
    distinction:"Предварительное суждение не всегда является простой ошибкой: оно может быть исходной точкой понимания. Но его необходимо проверять в диалоге, позволяя самому тексту поставить под вопрос наши ожидания.",
    reflection:"Может ли человек понять текст, совсем не привнося в него собственный опыт, или понимание возникает именно во встрече разных горизонтов?"
  }
];
const discussions=[
  [
    {
      "prompt": "Если отражение выглядит убедительно, что ты считаешь лучшим основанием для уверенности?",
      "options": [
        {
          "approach": 0,
          "text": "Сначала усомнюсь во всём, что может обмануть.",
          "reply": "Именно так начинается мой метод. Сомнение освобождает место для того, что нельзя отрицать."
        },
        {
          "approach": 3,
          "text": "Сравню отражение с другими наблюдениями.",
          "reply": "Сравнение полезно, но все наблюдения всё ещё могут зависеть от чувств. Надёжность опыта тоже нуждается в обосновании."
        },
        {
          "approach": 4,
          "text": "Попробую найти случай, в котором отражение окажется ложным.",
          "reply": "Это плодотворная проверка. Но мой вопрос ещё радикальнее: что останется достоверным, даже если проверка обманет?"
        }
      ]
    },
    {
      "prompt": "Допустим, ты уверен, что мыслишь. Как теперь обосновывать остальные знания?",
      "options": [
        {
          "approach": 0,
          "text": "Начну с несомненного и буду проверять каждое новое утверждение.",
          "reply": "Ты сохраняешь исходный принцип: не принимать за достоверное то, что ещё не обосновано."
        },
        {
          "approach": 1,
          "text": "Построю последовательное доказательство из ясных посылок.",
          "reply": "Дедукция поможет двигаться от простого к сложному, если исходные посылки действительно надёжны."
        },
        {
          "approach": 3,
          "text": "Буду сопоставлять разумные выводы с опытом.",
          "reply": "Опыт помогает исследовать мир, хотя достоверность мышления не зависит от отдельного наблюдения."
        }
      ]
    }
  ],
  [
    {
      "prompt": "Что для тебя важнее всего, когда ты оцениваешь рассуждение?",
      "options": [
        {
          "approach": 1,
          "text": "Чтобы вывод строго следовал из определений и посылок.",
          "reply": "Это основа геометрического метода: каждый переход должен быть обоснован."
        },
        {
          "approach": 2,
          "text": "Чтобы были понятны причины, по которым всё происходит.",
          "reply": "Поиск причин близок моей философии: понять вещь — значит понять её место в необходимом порядке природы."
        },
        {
          "approach": 4,
          "text": "Чтобы аргумент можно было подвергнуть критике.",
          "reply": "Критика полезна: она обнаруживает скрытые предпосылки. Но нужно отличать ошибку вывода от недостатка его оснований."
        }
      ]
    },
    {
      "prompt": "Что, по-твоему, делает человека свободнее?",
      "options": [
        {
          "approach": 1,
          "text": "Понимание логических связей и необходимости происходящего.",
          "reply": "Свобода связана с адекватным пониманием необходимости, а не с произвольным нарушением законов природы."
        },
        {
          "approach": 2,
          "text": "Понимание причин собственных желаний и поступков.",
          "reply": "Осознание причин помогает не оставаться пассивным заложником аффектов."
        },
        {
          "approach": 0,
          "text": "Сомнение в убеждениях, которые я привык считать своими.",
          "reply": "Это может стать началом исследования себя. Однако после сомнения необходимо стремиться к адекватному знанию."
        }
      ]
    }
  ],
  [
    {
      "prompt": "Фонарь загорелся. Что ты сделаешь прежде всего?",
      "options": [
        {
          "approach": 2,
          "text": "Выясню, какие условия объясняют именно этот результат.",
          "reply": "Это и есть поиск достаточного основания: важно объяснить, почему произошло именно это."
        },
        {
          "approach": 3,
          "text": "Запишу наблюдения и сравню их с другими случаями.",
          "reply": "Наблюдения дают материал для объяснения, но сама регулярность ещё не раскрывает его основания."
        },
        {
          "approach": 1,
          "text": "Выведу результат из правил работы цепи.",
          "reply": "Последовательный вывод полезен, если правила описывают действительные условия этой цепи."
        }
      ]
    },
    {
      "prompt": "Если достаточное основание факта пока неизвестно, как следует поступить?",
      "options": [
        {
          "approach": 2,
          "text": "Продолжать искать объяснение, не объявляя событие беспричинным.",
          "reply": "Отсутствие известного основания не равнозначно отсутствию основания вообще."
        },
        {
          "approach": 4,
          "text": "Выдвигать разные объяснения и пытаться их опровергнуть.",
          "reply": "Так можно исключать слабые гипотезы, не выдавая предположение за найденное основание."
        },
        {
          "approach": 0,
          "text": "Воздержаться от уверенного суждения до появления оснований.",
          "reply": "Осторожность оправданна. Наше незнание ещё не доказывает невозможность объяснения."
        }
      ]
    }
  ],
  [
    {
      "prompt": "Наблюдатели видят одну звезду. Что необходимо, чтобы их записи стали знанием?",
      "options": [
        {
          "approach": 3,
          "text": "Связать наблюдения во времени и пространстве.",
          "reply": "Да. Чувственный материал должен быть упорядочен, чтобы мы получили связный опыт."
        },
        {
          "approach": 2,
          "text": "Выяснить причину наблюдаемого движения.",
          "reply": "Причинность важна для рассудка, но сначала нужно определить само явление во времени и пространстве."
        },
        {
          "approach": 0,
          "text": "Проверить, не вводят ли нас в заблуждение чувства.",
          "reply": "Сомнение защищает от поспешного вывода, однако нужно также исследовать условия, при которых опыт вообще возможен."
        }
      ]
    },
    {
      "prompt": "Можем ли мы узнать мир совершенно независимо от условий нашего познания?",
      "options": [
        {
          "approach": 3,
          "text": "Нет, знание о явлениях зависит от того, как устроено познание.",
          "reply": "Это ключевое различие моей философии: явления доступны опыту, вещи сами по себе не даны в нём непосредственно."
        },
        {
          "approach": 1,
          "text": "Разум может установить необходимые логические связи.",
          "reply": "Да, но следует различать логическую необходимость и возможность знания о предметах за пределами опыта."
        },
        {
          "approach": 4,
          "text": "Буду проверять выводы, помня об ограничениях наблюдения.",
          "reply": "Критическая проверка важна, а исследование условий познания помогает понять пределы таких проверок."
        }
      ]
    }
  ],
  [
    {
      "prompt": "У гипотезы много подтверждений. Что ты считаешь следующим шагом?",
      "options": [
        {
          "approach": 4,
          "text": "Постараюсь найти наблюдение, способное её опровергнуть.",
          "reply": "Именно риск опровержения делает научную гипотезу проверяемой."
        },
        {
          "approach": 3,
          "text": "Соберу ещё наблюдения в разных условиях.",
          "reply": "Это полезно, особенно если условия позволяют отличить предсказания конкурирующих гипотез."
        },
        {
          "approach": 1,
          "text": "Проверю логическую непротиворечивость её выводов.",
          "reply": "Логическая согласованность необходима, но для эмпирической теории её недостаточно."
        }
      ]
    },
    {
      "prompt": "Эксперимент не подтвердил ожидаемый результат. Что ты сделаешь?",
      "options": [
        {
          "approach": 4,
          "text": "Проверю условия опыта и пересмотрю гипотезу, если противоречие подтвердится.",
          "reply": "Это критическая позиция: не защищать теорию любой ценой, но и не путать ошибку измерения с опровержением."
        },
        {
          "approach": 2,
          "text": "Выясню причину расхождения и проверю вспомогательные условия.",
          "reply": "Это важно: иногда результат ставит под вопрос не саму гипотезу, а предпосылки эксперимента."
        },
        {
          "approach": 0,
          "text": "Поставлю под сомнение свою прежнюю уверенность в гипотезе.",
          "reply": "Готовность признать ошибку необходима. Следующий шаг — конкретная проверка того, в чём она состояла."
        }
      ]
    }
  ]
];
const key="philosophy.house.v1";
const fresh=()=>({path:[],variants:{},ending:false,finds:[],unlocked:false,finalOpen:false,keyFound:false,stage:0,reflections:{},choices:{},lit:{},visited:[],discovered:[],introDone:false,inventory:[],heldArtifact:null,artifactEvidence:{},panic:0,finalProof:false,metPhilosophers:[],candelabrum:false,candlePicked:false,candleOn:false});
const foundations=[0,1,2];
const allFoundations=()=>foundations.every(id=>state.path.includes(id));
const hasKey=()=>state.keyFound;
const keyRoom=()=>state.path.find(id=>foundations.includes(id));
const keyPlaces=["на правом туалетном столике Зеркальной","на правом столе Библиотеки","на правом верстаке Часовой"];
const hasAll=()=>state.path.length===rooms.length;
const routeEnding=()=>{
  const first=state.path.find(id=>foundations.includes(id))??0;
  const last=state.path.filter(id=>id>=3).at(-1);
  return last===4?[4,1,2][first]:first===0?0:3;
};
function cleanChoices(value){
  const result={};
  for(let roomId=0;roomId<discussions.length;roomId++){
    const saved=value?.[roomId];
    if(!Array.isArray(saved))continue;
    const picks=discussions[roomId].map((q,i)=>Number.isInteger(saved[i])&&q.options[saved[i]]?saved[i]:null);
    if(picks.some(i=>i!==null))result[roomId]=picks;
  }
  return result;
}
function choiceResult(path,choices){
  const scores=rooms.map(()=>0), history=[];
  for(const id of path){
    for(let i=0;i<discussions[id].length;i++){
      const answer=discussions[id][i].options[choices?.[id]?.[i]];
      if(answer){scores[answer.approach]++;history.push(answer.approach);}
    }
  }
  const best=Math.max(...scores);
  return {scores,total:history.length,winner:best?history.slice().reverse().find(id=>scores[id]===best):null};
}
const currentEnding=()=>{
  if(state.ending&&Number.isInteger(state.endingId)&&rooms[state.endingId])return state.endingId;
  return choiceResult(state.path,state.choices).winner??routeEnding();
};
function load() {
  try {
    const data=JSON.parse(localStorage.getItem(key));
    if(data&&Array.isArray(data.path)&&data.path.every(id=>Number.isInteger(id)&&rooms[id])&&
      new Set(data.path).size===data.path.length&&data.variants&&typeof data.variants==="object"&&
      typeof data.ending==="boolean"&&(!data.ending||data.path.length===rooms.length))return {...data,
      choices:cleanChoices(data.choices),
      lit:data.lit&&typeof data.lit==="object"?data.lit:Object.fromEntries(data.path.map(id=>["room-"+id,true])),
      visited:Array.isArray(data.visited)?data.visited:[...data.path],
      discovered:Array.isArray(data.discovered)?data.discovered:[...data.path],
      introDone:data.introDone===true||data.path.length>0||data.keyFound===true,
      panic:Math.max(0,Math.min(100,Number(data.panic)||0)),
      finalProof:data.finalProof===true||data.ending===true,
      metPhilosophers:Array.isArray(data.metPhilosophers)?data.metPhilosophers.filter(i=>Number.isInteger(i)&&i>=0&&i<5):[...data.path],
      candelabrum:data.candlePicked===true||(data.candelabrum===true&&(data.stage>0||data.path.length>0)),
      candlePicked:data.candlePicked===true||(data.candelabrum===true&&(data.stage>0||data.path.length>0)),
      candleOn:data.candleOn===true,
      inventory:[...new Set((Array.isArray(data.inventory)?data.inventory:data.path).filter(id=>Number.isInteger(id)&&id>=0&&id<5))],
      heldArtifact:Number.isInteger(data.heldArtifact)&&(data.inventory??data.path).includes(data.heldArtifact)?data.heldArtifact:null,
      artifactEvidence:Object.fromEntries(Object.entries(data.artifactEvidence??{}).filter(([id,ids])=>rooms[id]&&Array.isArray(ids)).map(([id,ids])=>[id,[...new Set(ids.filter(i=>Number.isInteger(i)&&i>=0&&i<5))]])),
      finds:Array.isArray(data.finds)?[...new Set(data.finds.filter(i=>Number.isInteger(i)&&hallFinds[i]))]:[],
      reflections:Object.fromEntries(philosophicalNotes.map((_,i)=>[i,typeof data.reflections?.[i]==="string"?data.reflections[i].slice(0,1200):""])),
      keyFound:data.keyFound===true||data.unlocked===true||data.ending,
      unlocked:(data.unlocked===true||data.ending)&&foundations.every(id=>data.path.includes(id)),
      finalOpen:(data.finalOpen===true||data.ending)&&data.path.length===rooms.length,
      stage:Math.min(data.finalOpen||data.ending?2:data.unlocked?1:0,Number.isInteger(data.stage)?Math.max(0,data.stage):0),
      endingId:data.ending?(data.endingId??data.path.at(-1)):undefined
    };
  }catch{}
  return fresh();
}
let state=load(), active=null, view="", picks=[], mirror=false, advanced=false;
let dialogue=[], dialogueIndex=0;
let preferences={music:true,brightness:100};
try{
  const saved=JSON.parse(localStorage.getItem("philosophy.settings"));
  if(saved)preferences={music:saved.music!==false,brightness:Math.min(135,Math.max(15,Number(saved.brightness)||100))};
}catch{}
let audio,musicClock,beat=0,musicTheme="",musicNotes=new Set();
const themes={
  home:{tempo:680,type:"sine",notes:[48,55,60,63,55,60,58,55,46,53,58,62,53,58,55,53]},
  hall0:{tempo:620,type:"sine",notes:[45,52,57,60,52,57,55,52,43,50,55,59,50,55,53,50]},
  hall1:{tempo:500,type:"triangle",notes:[50,57,62,65,57,62,64,57,48,55,60,64,55,60,62,55]},
  hall2:{tempo:720,type:"sine",notes:[48,55,60,67,64,60,55,60,53,60,65,69,67,65,60,65]},
  room0:{tempo:630,type:"triangle",notes:[57,64,69,72,64,69,67,64,53,60,65,69,60,65,64,60]},
  room1:{tempo:540,type:"sine",notes:[48,52,55,60,55,52,57,60,50,53,57,62,57,53,59,62]},
  room2:{tempo:390,type:"triangle",notes:[50,57,62,57,53,60,65,60,52,59,64,59,48,55,60,55]},
  room3:{tempo:750,type:"sine",notes:[48,60,67,72,74,67,60,67,45,57,64,69,72,64,57,64]},
  room4:{tempo:440,type:"triangle",notes:[45,52,57,64,59,57,52,55,47,54,59,66,61,59,54,57]},
  room5:{tempo:780,type:"sine",notes:[48,55,60,64,67,64,60,55,53,60,65,69,72,69,65,60]}
};
function stopTheme(){
  clearInterval(musicClock);musicClock=null;
  for(const tone of musicNotes){try{tone.stop();}catch{}}
  musicNotes.clear();
}
function syncMusic(){
  if(!preferences.music||document.hidden||!$("exit-screen").hidden){
    stopTheme();if(audio?.state==="running")audio.suspend().catch(()=>{});return;
  }
  if(!audio)return;
  const name=!$("home").hidden?"home":active===null?"hall"+state.stage:"room"+active;
  if(musicClock&&name===musicTheme)return;
  stopTheme();musicTheme=name;beat=0;audio.resume().catch(()=>{});
  const theme=themes[name]??themes.home;
  function note(){
    const now=audio.currentTime, midi=theme.notes[beat%theme.notes.length];
    const tone=audio.createOscillator(),gain=audio.createGain(),length=theme.tempo/1000*2.7;
    tone.type=theme.type;tone.frequency.value=440*Math.pow(2,(midi-69)/12);
    gain.gain.setValueAtTime(.0001,now);gain.gain.exponentialRampToValueAtTime(.026,now+.07);
    gain.gain.exponentialRampToValueAtTime(.0001,now+length);
    tone.connect(gain);gain.connect(audio.destination);musicNotes.add(tone);tone.onended=()=>musicNotes.delete(tone);
    tone.start(now);tone.stop(now+length+.02);beat++;
  }
  note();musicClock=setInterval(note,theme.tempo);
}
function beginMusic() {
  if(!preferences.music)return;
  try{audio??=new (window.AudioContext||window.webkitAudioContext)();syncMusic();}catch{}
}
function saveSettings() {
  document.documentElement.style.setProperty("--game-brightness",preferences.brightness/100);
  try{localStorage.setItem("philosophy.settings",JSON.stringify(preferences));}catch{}
}
function settings() {
  show("settings","Дом философии","Настройки",
    '<label class="setting-row"><span>Фоновая музыка</span><input id="setting-music" type="checkbox" '+(preferences.music?"checked":"")+'></label>'+
    '<label class="setting-row"><span>Яркость</span><input id="setting-brightness" type="range" min="15" max="135" value="'+preferences.brightness+'"><output id="brightness-value">'+preferences.brightness+'%</output></label>'+
    '<div class="actions">'+button("close","Готово","gold")+'</div>');
}

const $=id=>document.getElementById(id);
const modal=$("modal");
const room=ArchiveRoom($("world"),inspect,roomReport,()=>active!==null&&!modal.open&&!introLocked&&!transitioning,id=>allFoundations()&&!hasKey()&&keyRoom()===id,id=>state.path.includes(id)&&!state.inventory.includes(id));
const corridor=HouseCorridor($("hall-world"),hallInteract,hallReport,()=>!modal.open&&!introLocked&&!transitioning,isOpenDoor);
const accents=rooms.map(x=>x.color);
let introFall=null,introImpact=-Infinity,introTimer=0,monologueQueue=[],introLocked=false,transitioning=false,transitionTimer=0,transitionLayer=null,transitionEpoch=0;
const artifacts=[
  ["◈","Осколок зеркала","Сомневайся в изображении: спроси, что останется истинным, даже если чувства обманывают."],
  ["▤","Карточка аксиом","Начни с правила, добавь частный случай, затем выведи следствие."],
  ["⚙","Шестерёнка","Найди достаточные условия события. Не путай причину с соседним явлением."],
  ["✦","Линза","Различай сами наблюдения и порядок, который им придаёт рассудок."],
  ["◎","Чёрный лебедь","Ищи достоверный контрпример, а не только подтверждения."]
];
const roomDiscover=id=>state.discovered.includes(id);
function hasCandelabrum(){return state.candelabrum===true&&state.candlePicked===true;}
function candelabrumLit(){return hasCandelabrum()&&state.candleOn===true;}
function redrawCurrent(){if(!$("corridor").hidden)corridor.redraw();else if(!$("interior").hidden)room.redraw();}
function toggleCandelabrum(){if(!hasCandelabrum()||introLocked||transitioning)return;state.candleOn=!state.candleOn;save();renderInventory();redrawCurrent();if(!modal.open)$(active===null?"hall-world":"world").focus({preventScroll:true});}
// The only real light is the portable candelabrum.
function lampLit(){return false;}
function sceneLit(){return false;}
let calmCooldown=0,panicThoughtTime=0,panicThought="",lastPanicBand=-1,lastPanicRender=-1;
let finalTrial=null,focusTime=0;
const fearLines=[
  "Ничего не вижу. Но пол под ногами всё ещё есть.",
  "Сердце колотится. Это чувство, а не доказательство опасности.",
  "Не буду додумывать, что прячется во мраке. Сначала соберу факты.",
  "Я могу ошибаться в своих догадках. Достаточно сделать следующий шаг."
];
const reasoningLines=[
  "Я сомневаюсь, значит, мыслю. По крайней мере в этом я уверен.",
  "Что мне известно? Пол существует, я стою на нём. Начну с этих посылок.",
  "У страха есть причина: я не вижу окружения. Это не значит, что мне что-то угрожает.",
  "Темнота ограничивает мой опыт, но не уничтожает сам мир.",
  "Моя догадка об опасности — гипотеза. Пока у меня нет подтверждения."
];
function currentThought(){
  return !modal.open&&!introLocked&&!transitioning&&panicThoughtTime>0?panicThought:"";
}
const thoughtFadeSeconds=.7;
function thoughtOpacity(){return Math.max(0,Math.min(1,panicThoughtTime/thoughtFadeSeconds));}
function clearThought(){panicThought="";panicThoughtTime=0;}
function sayThought(line,seconds=5){panicThought=line;panicThoughtTime=Math.max(0,seconds)+thoughtFadeSeconds;}
function renderPanic(){
  const el=$("panic-hud");if(!el)return;
  el.hidden=!$("home").hidden||introLocked||transitioning;
  const n=Math.round(state.panic??0);
  if(n!==lastPanicRender){$("panic-value").textContent=n+"%";$("panic-meter").value=n;lastPanicRender=n;}
  const button=$("calm-button");
  button.disabled=calmCooldown>0||(n===0&&!(finalTrial&&active===5&&!candelabrumLit()))||modal.open;
  const label=calmCooldown>0?"Сосредоточиться · "+Math.ceil(calmCooldown)+" с":"Сосредоточиться · Q";
  if(button.textContent!==label)button.textContent=label;
  const status=$("trial-status");
  const trial=active===5?finalTrial:null;
  status.hidden=!trial;
  const line=!trial?"":candelabrumLit()?"Испытание разума: погасить канделябр":trial.elapsed<8?"В темноте: "+Math.min(8,Math.floor(trial.elapsed))+" / 8 с":!trial.reasoned?"Сосредоточиться и обдумать ощущение":state.panic>35?"Удержать самообладание (тревога ≤ 35%)":"Рассуждение готово";
  if(status.textContent!==line)status.textContent=line;
}
function updatePanic(dt,nearLight=false){
  if(introLocked||transitioning||modal.open||!$("home").hidden)return;
  calmCooldown=Math.max(0,calmCooldown-dt);focusTime=Math.max(0,focusTime-dt);panicThoughtTime=Math.max(0,panicThoughtTime-dt);
  const known=state.path.length,lit=candelabrumLit(),safeLight=lit||nearLight;
  // Deliberate reasoning temporarily slows anxious escalation; it does not erase fear.
  const growth=(12-known*.8)*(focusTime>0?.35:1);
  state.panic=Math.max(0,Math.min(100,(state.panic??0)+(safeLight?-22:growth)*dt));
  const band=safeLight?-1:Math.min(3,Math.floor(state.panic/25));
  if(band>lastPanicBand&&state.panic>=10&&!safeLight){
    if(panicThoughtTime<=0)sayThought(fearLines[band]);
    lastPanicBand=band;
  }else if(band<lastPanicBand)lastPanicBand=band;
  if(finalTrial&&active===5){
    const pos=room.position();
    if(Math.hypot(pos.x-finalTrial.x,pos.y-finalTrial.y)>28){
      finalTrial=null;sayThought("Лучше вернусь к знакомому месту, прежде чем продолжать испытание.");
    }else if(lit){
      finalTrial.elapsed=0;finalTrial.reasoned=false;
    }else{
      finalTrial.elapsed=Math.min(8,finalTrial.elapsed+dt);
      if(finalTrial.elapsed>=8&&finalTrial.reasoned&&state.panic<=35){
        finalQuestion();
      }
    }
  }
  renderPanic();
}
function calmHero(){
  if(introLocked||transitioning||modal.open||calmCooldown>0||!$("home").hidden)return;
  const trial=finalTrial&&active===5&&!candelabrumLit();
  if(state.panic<=0&&!trial)return;
  const known=state.path.length,lesson=state.path.at(-1);
  state.panic=Math.max(0,state.panic-22-known*3);calmCooldown=5;focusTime=5;
  if(trial){
    finalTrial.reasoned=true;
    sayThought("Я знаю, где стою. Пламя погасло, но это не доказывает, что здесь появилась опасность.",6);
  }else sayThought(Number.isInteger(lesson)?reasoningLines[lesson]:"Страх — это ощущение, а не доказательство. Я могу двигаться осторожно и проверять свои догадки.");
  lastPanicBand=Math.min(3,Math.floor(state.panic/25));
  save();renderPanic();$(active===null?"hall-world":"world").focus({preventScroll:true});
}
function beginFinalTrial(){
  if(!hasAll()||active!==5)return;
  if(state.finalProof||state.ending){ending();return;}
  if(!candelabrumLit()){
    monologue("Сначала осмотрюсь при свете. Не хочу делать выводы о месте, которого ещё не знаю.");return;
  }
  const pos=room.position();
  finalTrial={x:pos.x,y:pos.y,elapsed:0,reasoned:false};
  calmCooldown=0;focusTime=0;renderPanic();
  monologue(["Я уже стоял здесь при свете. Пол и окружающие предметы мне знакомы.",
    "В начале пути я боялся темноты. Теперь попробую погасить свечи и рассудить, что действительно изменилось. Останусь на месте, которое уже проверил."]);
}
function finalQuestion(feedback=""){
  if(!finalTrial||active!==5||candelabrumLit()||finalTrial.elapsed<8||!finalTrial.reasoned||state.panic>35)return;
  show("final-proof","Последнее испытание","Что я могу утверждать в темноте?",
    '<p>Я ощущаю тревогу, но зрительных сведений стало меньше. Что из этого следует?</p>'+
    (feedback?'<p class="feedback">'+escapeHTML(feedback)+'</p>':"")+
    '<div class="dialog-answers">'+
    button("final-answer","Если я испытываю страх, значит, рядом обязательно есть опасность.","dialog-answer",'data-id="0"')+
    button("final-answer","Я знаю, что боюсь; но без дополнительных оснований не могу утверждать ни наличие опасности, ни её отсутствие.","dialog-answer",'data-id="1"')+
    button("final-answer","Если я ничего не вижу, значит, опасности точно нет.","dialog-answer",'data-id="2"')+
    '</div>');
}
function answerFinalProof(id){
  if(view!=="final-proof"||!modal.open||!finalTrial||active!==5||candelabrumLit()||finalTrial.elapsed<8||!finalTrial.reasoned||state.panic>35)return;
  if(id!==1){finalQuestion("Ни страх, ни отсутствие видимых признаков не дают достаточного основания для такого вывода.");return;}
  state.finalProof=true;finalTrial=null;save();renderPanic();ending();
}
function discoverCurrentRoom(){
  if(active===null||state.discovered.includes(active))return;
  state.discovered.push(active);save();
  $("room-tag").textContent=rooms[active]?.room??"Зал просветления";
}
const artifactEffects=[
  {0:"Поднёс осколок к зеркалу. Отражение меняется, а настоящее пламя остаётся прежним. Значит, изображение само по себе ничего не доказывает.",1:"Сравнил отражение карточки с самой карточкой. Отражение не добавляет новой посылки к доказательству.",4:"В осколке видно, что отблеск и свечение самого образца — разные вещи. Надо проверять именно образец."},
  {1:"Разложу карточки: общее правило, частный случай, вывод. Без первой посылки цепочка не держится.",2:"На карточке можно записать каждое условие отдельно. Если одного необходимого условия нет, объяснение неполное.",3:"Сначала установлю, что именно наблюдалось, а потом — какой вывод допускают эти записи."},
  {2:"Шестерёнка подходит к механизму контакта. Теперь можно отдельно проверить остальные условия, а звонок здесь ни при чём.",3:"Сверю записи с ходом механизма. Важно, какое наблюдение было раньше, а какое позже."},
  {0:"Линза помогает разглядеть устройство за отражающей поверхностью. То, что выглядит пламенем, может оказаться только изображением.",3:"Через линзу видны отметки направления и времени. Нужно связать наблюдения в правильной последовательности.",4:"Под линзой легче отличить метку самого листа от блика. Проверю принадлежность образца к нужной группе."},
  {0:"Фигурка напоминает: одного убедительного изображения мало, чтобы объявить все отражения истинными.",4:"Чёрный лебедь — напоминание о контрпримере. Достаточно одного подходящего образца, который нарушает общее правило."}
];
const artifactThoughts=[
  "Осколок зеркала… С его помощью можно сравнить отражение с тем, что находится передо мной.",
  "Карточка аксиом. Попробую разложить рассуждение на посылки и вывод.",
  "Шестерёнка. Возможно, она подойдёт к одному из механизмов.",
  "Линза. Пригодится, чтобы внимательнее рассмотреть мелкие детали.",
  "Чёрный лебедь. Даже одного исключения может быть достаточно, чтобы разрушить общее правило."
];
function heldArtifactId(){return Number.isInteger(state.heldArtifact)&&state.inventory.includes(state.heldArtifact)?state.heldArtifact:null;}
function selectArtifact(id){
  if(introLocked||transitioning||!state.inventory.includes(id))return;
  state.heldArtifact=heldArtifactId()===id?null:id;save();renderInventory();redrawCurrent();
  if(!modal.open)$(active===null?"hall-world":"world").focus({preventScroll:true});
}
function evidenceText(id,roomId){
  if(id===1&&roomId===1&&variant(1))return "На снимке дверь закрыта, но фотография сохраняет лишь один момент. Значит, вывод должен относиться именно к этому моменту.";
  if(id===3&&roomId===3&&variant(3))return "Исправленные отметки показывают, что первой была запись на западе. Сопоставлю их с временем наблюдения.";
  if(id===3&&roomId===3)return "На востоке отметка сделана раньше, на западе позже. Линза помогает сопоставить направление и время наблюдения.";
  return artifactEffects[id]?.[roomId];
}
function useArtifact(id=heldArtifactId(),inPuzzle=false){
  if(!Number.isInteger(id)||!state.inventory.includes(id)||introLocked||transitioning)return;
  if(inPuzzle&&(view!=="puzzle"||!modal.open))return;
  state.heldArtifact=id;save();renderInventory();redrawCurrent();
  const note=active!==null&&active<5?evidenceText(id,active):null;
  if(!note){if(inPuzzle)puzzle(artifactThoughts[id]);else monologue(artifactThoughts[id]);return;}
  if(!inPuzzle&&room.nearest()?.id!==0){
    monologue("Надо подойти к рабочему столу. Там я смогу как следует проверить эту находку.");return;
  }
  state.artifactEvidence??={};state.artifactEvidence[active]??=[];
  if(!state.artifactEvidence[active].includes(id))state.artifactEvidence[active].push(id);
  save();
  if(inPuzzle){
    if(!advanced&&active===0&&(id===0||id===3))mirror=true;
    if(!advanced&&active===1&&id===1&&picks.length===0)picks=[rooms[active].solution[variant(active)][0]];
    if(!advanced&&active===2&&id===2){
      const contact=variant(active)?0:2;
      if(!picks.includes(contact))picks.push(contact);
    }
    puzzle(note);
  }else monologue(note);
}
function usedEvidence(){
  return (state.artifactEvidence?.[active]??[]).map(id=>evidenceText(id,active)).filter(Boolean);
}
function renderInventory(){
  const el=$("inventory");if(!el)return;
  el.innerHTML='<span class="inventory-label">Предметы</span><button class="inventory-slot candle-slot'+(candelabrumLit()?' candle-on':'')+'" data-action="candle-item" aria-pressed="'+candelabrumLit()+'" '+(hasCandelabrum()?'title="Включить / выключить канделябр (F)"':'disabled title="Канделябр ещё не подобран"')+'><span>'+(hasCandelabrum()?"🕯":"·")+'</span><small>'+(hasCandelabrum()?(candelabrumLit()?"Канделябр • горит":"Канделябр • погашен"):"—")+'</small></button>'+artifacts.map((a,i)=>'<button class="inventory-slot'+(heldArtifactId()===i?' item-held':'')+'" data-action="item" data-id="'+i+'" aria-pressed="'+(heldArtifactId()===i)+'" '+(state.inventory.includes(i)?'title="'+a[1]+' — взять в свободную руку"':'disabled title="Пустой слот"')+'><span>'+ (state.inventory.includes(i)?a[0]:"·")+'</span><small>'+(state.inventory.includes(i)?a[1]:"—")+'</small></button>').join("")+
    '<button class="inventory-slot" data-action="key-item" '+(hasKey()?'title="Ключ"':'disabled title="Ключ не найден"')+'><span>'+(hasKey()?"⚿":"·")+'</span><small>'+(hasKey()?(state.unlocked?"Ключ (исп.)":"Ключ"):"—")+'</small></button>'+button("use-held","Применить","outline held-use",heldArtifactId()===null?"disabled title=\"Сначала выберите предмет\"":"title=\"Применить выбранный предмет (R)\"");
  el.hidden=!$("home").hidden;
}
function monologue(lines){monologueQueue=Array.isArray(lines)?[...lines]:[lines];nextMonologue();}
function nextMonologue(){
  if(!monologueQueue.length){finishIntro();modal.close();redrawCurrent();return;}
  const line=monologueQueue.shift();
  show("monologue","","",'<div class="conversation-row player-turn"><div class="speaker"><canvas id="player-portrait" width="45" height="47" aria-hidden="true"></canvas><div class="speech-text"><p>'+escapeHTML(line)+'</p></div></div></div><div class="actions">'+button("monologue-next",monologueQueue.length?"Дальше":"Продолжить","gold")+'</div>');
  portrait(5,"player-portrait");
}
let impactAudio;
function prepareImpact(){try{impactAudio??=new (window.AudioContext||window.webkitAudioContext)();impactAudio.resume().catch(()=>{});}catch{}}
function impactSound(){try{
  if(!impactAudio)return;const now=impactAudio.currentTime,osc=impactAudio.createOscillator(),gain=impactAudio.createGain();
  osc.type="triangle";osc.frequency.setValueAtTime(135,now);osc.frequency.exponentialRampToValueAtTime(35,now+.22);
  gain.gain.setValueAtTime(.32,now);gain.gain.exponentialRampToValueAtTime(.001,now+.32);
  osc.connect(gain);gain.connect(impactAudio.destination);osc.start(now);osc.stop(now+.34);
  const buffer=impactAudio.createBuffer(1,Math.floor(impactAudio.sampleRate*.13),impactAudio.sampleRate),samples=buffer.getChannelData(0);
  for(let i=0;i<samples.length;i++)samples[i]=(Math.random()*2-1)*(1-i/samples.length)*.28;
  const noise=impactAudio.createBufferSource(),filter=impactAudio.createBiquadFilter();filter.type="lowpass";filter.frequency.value=650;noise.buffer=buffer;noise.connect(filter);filter.connect(impactAudio.destination);noise.start(now);
}catch{}}
function finishIntro(){if(!introLocked||introFall||view!=="monologue")return;introLocked=false;state.introDone=true;save();}
function completeIntroFall(){
  if(!introFall)return;
  clearTimeout(introTimer);
  introFall=null;introImpact=performance.now();impactSound();
  redrawCurrent();
  introTimer=setTimeout(()=>{
    if(!introLocked||$("corridor").hidden)return;
    monologue(["Ай! Откуда я упал? Последнее, что помню, — поздний вечер. Если это сон, у него подозрительно твёрдый пол.",
      "Где я? Темно так, что даже собственных рук не видно. Сердце колотится, но это ещё не значит, что здесь опасно.",
      "Слева вдалеке будто мерцает огонёк. Пойду осторожно. Если мои догадки верны, смогу осмотреться."]);
  },350);
}
function startIntro(){
  clearTimeout(introTimer);introLocked=true;introImpact=-Infinity;
  state.stage=0;state.candelabrum=false;state.candlePicked=false;state.candleOn=false;state.panic=0;finalTrial=null;calmCooldown=0;focusTime=0;panicThoughtTime=0;lastPanicBand=-1;save();corridor.reset();beginMusic();prepareImpact();
  introFall={start:performance.now(),duration:1300};
  walkHall(stages[0].spawn);
  // Begin the clock after the scene has been built and its first frame painted.
  if(introFall)introFall.start=performance.now();
  // Safety fallback for background tabs or throttled animation frames.
  introTimer=setTimeout(completeIntroFall,1800);
}
function save(){try{localStorage.setItem(key,JSON.stringify(state));}catch{}}
function button(action,text,style="outline",attributes=""){
  return '<button data-action="'+action+'" class="'+style+'" '+attributes+'>'+text+'</button>';
}
function landscape() {
  const g=$("landscape").getContext("2d"),w=960,h=550;
  const sky=g.createLinearGradient(0,0,0,h);sky.addColorStop(0,"#161428");sky.addColorStop(.62,"#48415f");sky.addColorStop(1,"#1c202f");
  g.fillStyle=sky;g.fillRect(0,0,w,h);
  const light=g.createRadialGradient(723,108,12,723,108,220);
  light.addColorStop(0,"#a9c5ed40");light.addColorStop(1,"transparent");g.fillStyle=light;g.fillRect(490,0,460,350);
  let seed=300;
  function rnd(n){seed=(Math.imul(seed,1664525)+1013904223)>>>0;return seed/4294967296*n;}
  for(let i=0;i<340;i++){
    const x=rnd(w),y=rnd(h*.67),size=i%19===0?2.2:1;
    g.fillStyle=i%4?"#f3dab095":"#fae6da50";g.fillRect(x,y,size,size);
  }
  g.beginPath();g.arc(723,108,31,0,Math.PI*2);g.fillStyle="#e4e6d9";g.fill();
  g.beginPath();g.arc(735,99,29,0,Math.PI*2);g.fillStyle="#292942";g.fill();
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
  $("new-game").hidden=false;
  $("key-state").hidden=!hasKey()||state.unlocked;
  $("sparks").innerHTML=rooms.map((r,i)=>'<i class="'+(i<count?"lit":"")+'"></i>').join("");
  const finalRoom=state.ending?rooms[currentEnding()]:null;
  $("home").classList.toggle("enlightened",Boolean(finalRoom));
  $("home").style.setProperty("--ending-tint",finalRoom?.color??"#f2be78");
  $("roof-light").textContent=finalRoom?.symbol??"✷";
  $("roof-light").classList.toggle("ready",count===5);
  $("house-status").textContent=finalRoom?finalRoom.ending[0]+" · Путь завершён.":hasAll()?"Открыт путь к залу просветления.":hasKey()?"Получен ключ от второго коридора.":allFoundations()?"Ключ спрятан "+keyPlaces[keyRoom()]+".":count?rooms[state.path[0]].opening:"";
  if($("house-route"))$("house-route").textContent="";renderInventory();
  $("modules").innerHTML=rooms.map((r,i)=>{
    const n=state.path.indexOf(i);
    return '<div class="module'+(n!==-1?" done":"")+'" style="--accent:'+r.color+'"><canvas width="272" height="142" aria-hidden="true"></canvas></div>';
  }).join("");
  $("modules").querySelectorAll("canvas").forEach((c,i)=>c.getContext("2d").drawImage(room.background(i),0,0,c.width,c.height));
}
function sceneTransition(change){
  if(transitioning)return;
  transitioning=true;
  const epoch=++transitionEpoch;
  room.pause();corridor.pause();
  renderPanic();
  $("hall-prompt").hidden=true;$("room-prompt").hidden=true;
  if(!transitionLayer){
    transitionLayer=document.createElement("div");
    transitionLayer.className="scene-wipe";
    transitionLayer.setAttribute("aria-hidden","true");
    document.body.appendChild(transitionLayer);
  }
  const layer=transitionLayer;
  const current=()=>transitioning&&epoch===transitionEpoch;
  function animate(phase,animation,done){
    let finished=false;
    const complete=()=>{
      if(finished)return;finished=true;
      layer.removeEventListener("animationend",onEnd);
      if(!current())return;
      clearTimeout(transitionTimer);done();
    };
    function onEnd(event){if(event.target===layer&&event.animationName===animation)complete();}
    layer.addEventListener("animationend",onEnd);
    layer.className="scene-wipe "+phase;
    // Fallback when animations are throttled or disabled.
    transitionTimer=setTimeout(complete,440);
  }
  function finish(){
    layer.className="scene-wipe";transitioning=false;
    renderPanic();redrawCurrent();
  }
  animate("cover","scene-cover",()=>{
    // Maintain a fully opaque screen throughout scene construction.
    layer.className="scene-wipe covered";
    try{change();}catch(error){console.error("Room transition:",error);}
    let revealed=false;
    function reveal(){
      if(revealed||!current())return;revealed=true;
      clearTimeout(transitionTimer);
      animate("reveal","scene-reveal",finish);
    }
    transitionTimer=setTimeout(reveal,120);
    requestAnimationFrame(()=>requestAnimationFrame(reveal));
  });
}
function enter(index,immediate=false) {
  if(index!==5&&!rooms[index]||index===5&&!state.finalOpen)return;
  if(!immediate&&!$("corridor").hidden){sceneTransition(()=>enter(index,true));return;}
  if(modal.open)modal.close();
  clearThought();corridor.stop();finalTrial=null;active=index;picks=[];mirror=false;advanced=false;if(!state.visited.includes(index)){state.visited.push(index);save();}
  $("home").hidden=true;$("corridor").hidden=true;$("interior").hidden=false;
  $("interior").style.setProperty("--accent",accents[index]??"#ffd697");
  const r=rooms[index];
  $("room-tag").textContent=roomDiscover(index)?(r?.room??"Зал просветления"):"Неизвестная комната";
  room.enter(index);renderInventory();renderPanic();syncMusic();
  $("world").focus({preventScroll:true});window.scrollTo(0,0);
}
function walkHall(arrival,immediate=false) {
  if(!immediate&&!introLocked&&$("home").hidden){sceneTransition(()=>walkHall(arrival,true));return;}
  if(modal.open)modal.close();
  const fromRoom=[...hallDoors,...transitions].find(door=>door.room===active);
  clearThought();room.stop();finalTrial=null;active=null;
  $("home").hidden=true;$("interior").hidden=true;$("corridor").hidden=false;
  corridor.start(state.stage,arrival??fromRoom);renderInventory();renderPanic();syncMusic();
  $("hall-world").focus({preventScroll:true});window.scrollTo(0,0);
}
function popup(container,anchor,label,caption="") {
  const el=$(container);
  const hidden=!anchor||introLocked||modal.open||transitioning;
  if(el.hidden!==hidden)el.hidden=hidden;
  if(hidden)return;
  const screen=el.parentElement;
  const button=el.querySelector("button"), name=el.querySelector("span");
  if(button.textContent!==label)button.textContent=label;
  if(name.textContent!==caption)name.textContent=caption;
  const inset=Math.min(50,(el.offsetWidth/2+6)/Math.max(screen.clientWidth,1)*100);
  const top=(el.offsetHeight+8)/Math.max(screen.clientHeight,1)*100;
  el.style.left=Math.min(100-inset,Math.max(inset,anchor.x))+"%";
  el.style.top=Math.min(97,Math.max(top,anchor.y))+"%";
}
function roomReport(x,y,item,anchor) {
  const objectNames=["Зеркало","Карточки","Схема цепи","Звёздная карта","Образцы"];
  const name=item?.npc?(!candelabrumLit()?"Голос в темноте":roomDiscover(active)?rooms[active]?.name:"Незнакомец"):item?.id===6?"Ключ":item?.id===8?(artifacts[active]?.[1]??"Предмет"):item?.id===5?"Пьедестал просветления":objectNames[active]??"Предмет";
  popup("room-prompt",item?.wall?null:anchor,item?.npc?"Поговорить":item?.artifact?"Подобрать":"Осмотреть",name);
}
function isOpenDoor(item) {
  if(item.stage===0&&item.to===1)return state.unlocked;
  if(item.to===2)return state.finalOpen;
  return true;
}
function hallReport(stage,item,anchor) {
  const zone=$("hall-zone"), label=stages[stage].label+" · "+stages[stage].name;
  if(zone.textContent!==label)zone.textContent=label;
  const locked=item?.wall&&!isOpenDoor(item);
  const keyDoor=locked&&item.stage===0&&item.to===1;
  popup("hall-prompt",item&&(!item.wall||locked)?anchor:null,item?.candelabrum?"Подобрать":keyDoor?(hasKey()?"Отпереть":"Осмотреть"):locked?"Проверить дверь":"Осмотреть",
    keyDoor?"Дверь":item?.name??"");
}
function hallInteract(item) {
  if(introLocked||modal.open||transitioning)return;
  if(item.timepiece){
    const pos=corridor.position();
    if(item.stage!==state.stage||!candelabrumLit()||!inInteractionRange(item,pos.x,pos.y))return;
    const time=String(item.hour).padStart(2,"0")+":"+String(item.minute).padStart(2,"0");
    sayThought(time,5);redrawCurrent();return;
  }
  if(item.candelabrum){
    const pos=corridor.position();
    if(hasCandelabrum()||state.stage!==0||!inInteractionRange(item,pos.x,pos.y))return;
    state.candelabrum=true;state.candlePicked=true;state.candleOn=true;state.panic=Math.max(0,state.panic-30);save();renderPanic();renderInventory();redrawCurrent();
    monologue("Наконец-то хоть немного света. Наверное, уже глубокая ночь. В доме ни души… по крайней мере, пока. Возьму канделябр с собой.");return;
  }
  if(item.room!==undefined){enter(item.room);return;}
  if(item.to!==undefined){
    if(item.to===1&&state.stage===0&&!hasKey()){
      monologue(allFoundations()?"Ключ спрятан "+keyPlaces[keyRoom()]+". Придётся вернуться.":"Заперто. Похоже, для ключа нужно пройти три испытания. Пока у меня "+foundations.filter(i=>state.path.includes(i)).length+" из 3 искр.");
      return;
    }
    if(item.to===2&&!hasAll()){
      monologue("Ещё одна закрытая дверь. Нужно завершить оба испытания на этом этаже.");
      return;
    }
    sceneTransition(()=>{
      if(item.stage===0&&item.to===1){state.unlocked=true;$("key-state").hidden=true;}
      if(item.to===2)state.finalOpen=true;
      state.stage=item.to;save();
      walkHall(transitions.find(d=>d.stage===item.to&&d.to===item.stage),true);
    });
    return;
  }
  const index=hallFinds.indexOf(item);
  if(!state.finds.includes(index)){state.finds.push(index);save();}
  monologue("Так, "+item.name+". "+item.description);
}
let mapTab=0;
function plan(index=state.stage) {
  index=Math.min(Math.max(0,index),state.finalOpen?2:state.unlocked?1:0);mapTab=index;
  const place=(x,y)=>'left:'+x/9.6+'%;top:'+y/7+'%';
  const stage=stages[index];
  const position=corridor.position();
  const tiles=stage.floor.map(([x,y,w,h])=>'<span class="plan-path" style="'+place(x,y)+';width:'+w/9.6+'%;height:'+h/7+'%"></span>').join("");
  const doors=[...hallDoors,...transitions].filter(d=>d.stage===index).map((d)=>{
    const visited=state.path.includes(d.room), known=d.room===undefined||roomDiscover(d.room);
    const id=d.to!==undefined?"pass-"+d.to:"room-"+d.room;
    return button("seek",(known?d.name:"?")+(visited?" ✓":""),"plan-point",
      'data-marker="'+id+'" style="'+place(d.x,d.y+(d.wall.turn===2?-20:20))+';--accent:'+d.color+'" '+(index!==state.stage||$("corridor").hidden?"disabled":""));
  }).join("");
  const avatar=index===state.stage&&!$("corridor").hidden?'<span class="plan-avatar" style="'+place(position.x,position.y)+'" aria-label="Герой здесь"></span>':"";
  const tabs=stages.map((item,i)=>i<=(state.finalOpen?2:state.unlocked?1:0)?button("map-tab",item.label+" · "+item.name,"outline",'data-id="'+i+'" aria-pressed="'+(i===index)+'"'):"").join("");
  const status=index===0?(state.unlocked?"Четвёртая дверь открыта.":hasKey()?"Ключ у героя.":allFoundations()?"Ключ спрятан "+keyPlaces[keyRoom()]+".":"За три искры откроется подсказка о ключе."):index===1?(state.unlocked?"Два углублённых испытания.":"Коридор пока закрыт."):state.finalOpen?"Путь к залу просветления открыт.":"Вход откроется после пяти искр.";
  show("plan","Дом философии","План дома",'<div class="actions map-tabs">'+tabs+'</div><p>'+status+' <span class="map-legend">● Герой</span></p><div class="floor-plan">'+tiles+doors+avatar+'</div>');
}
function home() {
  clearTimeout(introTimer);introFall=null;introLocked=false;clearTimeout(transitionTimer);transitionEpoch++;transitioning=false;if(transitionLayer)transitionLayer.className="scene-wipe";
  if(modal.open)modal.close();
  clearThought();room.stop();corridor.stop();finalTrial=null;active=null;
  $("corridor").hidden=true;$("interior").hidden=true;$("home").hidden=false;renderHouse();renderPanic();syncMusic();
  $("primary").focus({preventScroll:true});window.scrollTo(0,0);
}
function variant(id) {
  return Number(state.path.includes(id)?state.variants[id]===1:state.path.includes(rooms[id].source));
}
function show(kind,kicker,title,body) {
  view=kind;
  $("modal-kicker").textContent=kicker;
  $("modal-content").innerHTML='<section class="sheet"><h2 id="modal-title" tabindex="-1"'+(kind==="monologue"?' class="visually-hidden"':'')+'>'+(kind==="monologue"?"Реплика":title)+'</h2>'+body+'</section>';
  if(!modal.open){room.pause();corridor.pause();modal.showModal();}
  $("modal-title").focus({preventScroll:true});
}
function portrait(id,canvasId="portrait") {
  const canvas=$(canvasId);
  if(!canvas)return;
  const ctx=canvas.getContext("2d");
  const hair=["#463138","#2d2531","#c4aa9f","#e1c6b0","#d4c6b9","#44303b"][id];
  const coat=["#57405a","#657b49","#944b48","#7d5386","#476188","#6d9a7e"][id];
  const paper=["#7e535b","#61744f","#8e524b","#64446d","#425d87","#3e5262"][id];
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
  if(id===5){
    fill(9,37,8,10,"#29464d");fill(29,37,8,10,"#29464d");fill(11,10,22,6,"#a77356");
    fill(13,15,4,10,"#714a41");fill(29,15,4,8,"#714a41");fill(15,34,15,4,"#bd805a");fill(26,37,4,7,"#bd805a");fill(20,43,5,3,"#e3b978");
  }
}
function inspect(spot) {
  if(active===null)return;
  if(spot===3){walkHall();return;}
  if(spot===5){beginFinalTrial();return;}
  if(spot===2){talk();return;}
  if(!candelabrumLit()){monologue("В темноте ничего толком не разглядеть. Нужен свет.");return;}
  discoverCurrentRoom();
  if(spot===8&&state.path.includes(active)&&!state.inventory.includes(active)){
    state.inventory.push(active);save();renderInventory();room.refresh(active);
    monologue(artifactThoughts[active]+" Заберу с собой.");return;
  }
  if(spot===6&&allFoundations()&&!hasKey()&&keyRoom()===active){
    state.keyFound=true;save();renderHouse();room.refresh(active);
    monologue("А вот и ключ! Значит, за четвёртой дверью есть ещё что-то. Заберу его.");
    return;
  }
  const r=rooms[active];
  monologue("Что тут на столе? "+(variant(active)?r.changed:r.observation));
}
const darkReplies=[
  "Темнота лишает тебя зрительных впечатлений, но не способности сомневаться и мыслить. Начни с того, в чём не можешь усомниться.",
  "Мрак не меняет связи между причинами. Чем лучше понимаешь свои страхи, тем меньше они властвуют над тобой.",
  "У темноты есть основание, как и у твоего беспокойства. Отсутствие известной причины не доказывает, что причин нет.",
  "Без света наш чувственный опыт ограничен. Но рассудок всё ещё может упорядочивать то немногое, что нам дано.",
  "Ты предполагаешь, что темнота опасна. А какие наблюдения могли бы подтвердить или опровергнуть это предположение?"
];
const heroGreetings=[
  "Вы кто такой? И почему в этом доме зеркала выглядят умнее меня?",
  "Здравствуйте… Я вообще-то ищу выход, но, похоже, сначала придётся доказать, что он существует.",
  "Вы часовщик? Или здесь время тоже требует философского объяснения?",
  "Я уже нашёл три искры, но всё ещё не понимаю, где нахожусь. Может, вы знаете, как устроен этот мир?",
  "Последняя проверка? Надеюсь, у вас тут гипотеза о том, что я выберусь из этого дома."
];
const heroReactions=[
  "То есть я мыслю, следовательно, существую. Отлично. Осталось доказать существование выхода.",
  "Правило, посылки, вывод. Похоже, аргумент «ну мне кажется» тут не прокатит.",
  "У всего есть основание. Даже у моего падения? Пока подозреваю гравитацию.",
  "Получается, разум не просто смотрит на мир, а упорядочивает то, что мы воспринимаем.",
  "Значит, разум должен уметь не только строить теории, но и признавать, когда они неверны."
];
const dialogueDetails=[
  ["Сомнение здесь — не цель, а инструмент: оно временно отстраняет убеждения, которые могут оказаться ошибочными.","Даже если я сомневаюсь, сам акт сомнения подтверждает, что мышление происходит. Это и есть отправная точка cogito.","Но из существования мыслящего субъекта ещё не следует, что все представления о внешнем мире верны."],
  ["Геометрический метод начинается с определений и аксиом, а затем шаг за шагом выводит положения.","В «Этике» я говорю о единой субстанции — Боге, или Природе. Всё существующее связано с её необходимостью.","Свобода не означает беспричинный выбор. Она возрастает, когда мы понимаем причины своих желаний и поступков."],
  ["Принцип достаточного основания требует спрашивать не только «что произошло?», но и «почему именно так, а не иначе?».","Событие может иметь ближайшую причину, но объяснение причины ещё не всегда раскрывает весь смысл и порядок факта.","Основание может существовать, даже если наш разум не способен полностью его обнаружить."],
  ["Пространство и время у меня не просто свойства вещей: это априорные формы, через которые человеку дан чувственный опыт.","Рассудок связывает данные опыта с помощью категорий, например причинности. Поэтому опыт — не хаотичная сумма ощущений.","Мы познаём явления, но не можем просто снять все условия человеческого познания и увидеть вещи сами по себе."],
  ["Теория научна, если можно указать условия, при которых она оказалась бы ошибочной.","Подтверждающие примеры сами по себе не доказывают универсальный закон: сколько бы белых лебедей мы ни увидели, это не докажет, что других не существует.","Но неудачный опыт тоже требует проверки: ошибка прибора или исходных условий может выглядеть как опровержение."]
];
function talk() {
  if(!rooms[active])return;
  const r=rooms[active], finished=state.ending;
  const first=!state.metPhilosophers.includes(active);
  if(first){state.metPhilosophers.push(active);save();}
  discoverCurrentRoom();
  state.panic=Math.max(0,state.panic-18);renderPanic();
  dialogueIndex=0;
  dialogue=finished?[{who:r.name,text:"Твой путь уже завершён. Наши беседы сохранены в журнале."}]:[
    {hero:true,text:heroGreetings[active]},
    ...(first||!candelabrumLit()?[{hero:true,text:candelabrumLit()?"Постойте… Вы всё это время стояли здесь в полной темноте? Вас это совсем не тревожит?":"Кто здесь? Вы спокойно стоите в этой темноте? Как вам вообще не страшно?"},{who:r.name,text:darkReplies[active]}]:[]),
    {who:r.name,text:"Я "+r.name+". "+r.intro,question:0},
    {who:r.name,text:"",response:true},
    {who:r.name,text:dialogueDetails[active][0]},
    {who:r.name,text:dialogueDetails[active][1],question:1},
    {who:r.name,text:"",response:true},
    {who:r.name,text:dialogueDetails[active][2]},
    {hero:true,text:heroReactions[active]},
    ...(variant(active)?[{who:r.name,text:r.changed}]:[])
  ];
  renderDialogue();
}
function renderDialogue() {
  const r=rooms[active], line=dialogue[dialogueIndex], last=dialogueIndex===dialogue.length-1;
  if(line.hero){
    show("talk",r.method,r.name,'<div class="conversation-row player-turn"><div class="speaker"><canvas id="player-portrait" width="45" height="47" aria-hidden="true"></canvas><div class="speech-text"><strong>Ты</strong><p>'+escapeHTML(line.text)+'</p></div></div></div><div class="actions">'+button("next-line",last?(state.path.includes(active)?"Завершить беседу":"К испытанию"):"Дальше","gold")+'</div>');
    portrait(5,"player-portrait");modal.scrollTop=0;return;
  }
  const question=line.question===undefined?null:discussions[active][line.question];
  const choices=question?'<div class="dialog-choices"><p class="question">'+question.prompt+'</p><div class="dialog-answers">'+
    question.options.map((option,i)=>button("dialog-answer",'<span class="answer-number">'+(i+1)+'</span><span>'+option.text+'</span>',"dialog-answer",'data-id="'+i+'"')).join("")+'</div></div>':"";
  const action=state.ending?button("close","Попрощаться","gold"):question?"":button("next-line",last?(state.path.includes(active)?"Завершить беседу":"К испытанию"):"Дальше","gold");
  const player=line.player?'<div class="conversation-row player-turn"><div class="player-reply speaker" style="--accent:#a9d8b5"><canvas id="player-portrait" width="45" height="47" aria-hidden="true"></canvas><div class="speech-text"><strong>Ты</strong><p>'+escapeHTML(line.player)+'</p></div></div></div>':"";
  show("talk",r.method,r.name,player+'<div class="conversation-row philosopher-turn"><div class="speaker" style="--accent:'+r.color+'"><canvas id="portrait" width="45" height="47" aria-hidden="true"></canvas><div class="speech-text"><strong>'+line.who+'</strong><p>'+line.text+'</p></div></div></div>'+choices+'<div class="actions">'+action+
    (state.ending?"":'<span class="dialog-step">'+(dialogueIndex+1)+' / '+dialogue.length+'</span>')+'</div>');
  portrait(active);
  if(line.player)portrait(5,"player-portrait");
  modal.scrollTop=0;
}
function chooseDialogue(id) {
  if(view!=="talk"||!modal.open||state.ending||!rooms[active])return;
  const line=dialogue[dialogueIndex], step=line?.question;
  if(step===undefined||!Number.isInteger(id))return;
  const selected=discussions[active][step].options[id];
  if(!selected)return;
  state.choices[active]??=[null,null];
  state.choices[active][step]=id;
  save();
  dialogue[dialogueIndex+1]={who:rooms[active].name,text:selected.reply,player:selected.text};
  dialogueIndex++;renderDialogue();
}
function advanceDialogue() {
  if(view!=="talk"||!modal.open||state.ending||dialogue[dialogueIndex]?.question!==undefined)return;
  if(dialogueIndex+1<dialogue.length){dialogueIndex++;renderDialogue();return;}
  if(state.path.includes(active)){modal.close();return;}
  picks=[];mirror=false;advanced=false;puzzle();
}
function artifactHelp(){
  const notes=usedEvidence();
  return '<div class="artifact-tools">'+(notes.length?'<details><summary>Мои наблюдения</summary>'+notes.map(note=>'<p>'+escapeHTML(note)+'</p>').join("")+'</details>':"")+
    '<div class="actions">'+(hasCandelabrum()?button("puzzle-candle",candelabrumLit()?"Канделябр · горит":"Канделябр · погашен","outline",'aria-pressed="'+candelabrumLit()+'"'):"")+
    state.inventory.map(id=>button("puzzle-item",artifacts[id][0]+" "+artifacts[id][1],heldArtifactId()===id?"selected":"outline",'data-id="'+id+'"')).join("")+'</div></div>';
}
function puzzle(feedback="") {
  if(advanced){deepPuzzle(feedback);return;}
  const r=rooms[active], v=variant(active), labels=r.options[v], answer=r.solution[v];
  if(active===0&&(state.artifactEvidence?.[0]??[]).some(id=>id===0||id===3))mirror=true;
  const multi=r.mode==="order"||r.mode==="align";
  const checked=r.mode==="switches"?picks.length>0:multi?picks.length===answer.length:picks.length===1;
  const options='<div class="tiles">'+labels.map((label,i)=>button("pick",label,picks.includes(i)?"selected":"",'data-id="'+i+'" aria-pressed="'+picks.includes(i)+'" '+(r.mode==="mirror"&&!mirror||multi&&picks.length===answer.length&&!picks.includes(i)?"disabled":""))).join("")+'</div>';
  let play=options;
  if(r.mode==="mirror")play='<div class="device"><div class="device-icon mirror'+(mirror?" dim":"")+'" aria-hidden="true">'+(mirror?"·":"✧")+'</div><span>'+(mirror?"Изображение погасло. Ты продолжаешь держать рычаг.":"В зеркале горит свеча.")+'</span></div><div class="actions">'+button("mirror","Потянуть рычаг","outline",mirror?"disabled":"")+'</div>'+options;
  if(multi)play+='<div class="tiles">'+answer.map((_,i)=>button("remove",((r.mode==="align"?["Раньше","Позже"][i]:(i+1))+"  ·  "+(labels[picks[i]]??"Пусто")),"slot",'data-id="'+i+'" '+(i>=picks.length?"disabled":""))).join("")+'</div>';
  if(r.mode==="switches") {
    const lit=picks.length===answer.length&&answer.every(i=>picks.includes(i));
    const lamps=labels.map((label,i)=>{
      const on=picks.includes(i);
      return button("pick",'<span class="lamp-model" aria-hidden="true"><i></i></span><span class="lamp-plaque">'+label+'</span>',
        "lamp-switch"+(on?" lit":""),'data-id="'+i+'" aria-pressed="'+on+'"');
    }).join("");
    play='<div class="nightstand" aria-label="Светильники на тумбочке">'+lamps+'</div>'+
      '<div class="device"><div class="device-icon bulb'+(lit?" glowing":"")+'" aria-hidden="true">☼</div><span role="status">'+
      (lit?"Пробный фонарь горит.":"Пробный фонарь погашен.")+'</span></div>';
  }
  if(r.mode==="experiment")play+='<div class="device"><div class="device-icon sample'+(picks.length?" glowing":"")+'" aria-hidden="true">'+(picks.length?"▤":"▱")+'</div><span>'+(picks.length?"Образец установлен. Лампа готова к проверке.":"Стол свободен. Выбери образец.")+'</span></div>';
  show("puzzle",r.name,"Испытание",
    '<div class="paper"><p>'+(v?r.changed:r.observation)+'</p></div><p class="question">'+r.question[v]+'</p>'+play+
    '<p class="feedback" role="status">'+feedback+'</p><details><summary>Подсказка</summary><p>'+r.hint+'</p></details>'+artifactHelp()+'<div class="actions">'+
    button("check",r.mode==="experiment"?"Испытать образец":"Проверить", "gold",checked?"":"disabled")+'</div>');
}
function select(id) {
  const mode=rooms[active].mode;
  if(advanced||["mirror","experiment"].includes(mode))picks=[id];
  else if(picks.includes(id))picks=picks.filter(x=>x!==id);
  else picks.push(id);
  puzzle();
  if(mode==="switches")$("modal-content").querySelector('.lamp-switch[data-id="'+id+'"]').focus({preventScroll:true});
}
function extension(id){
  if(id===3&&state.path.includes(4))return {
    text:"Три листа уже лежат перед тобой. Один найден вчера, два сегодня. Наблюдатель разложил их по времени. Что именно он добавил к самóму наблюдению?",
    options:["Цвет бумаги","Временной порядок записей","Ещё один лист"], answer:1,
    note:"Кант различает чувственные данные и формы, в которых мы упорядочиваем опыт. Здесь важна временная последовательность."
  };
  if(id===3)return {
    text:"Два наблюдателя отметили звезду. Первый записал, когда её видел, второй — только цвет. Чего не хватает для вывода о её движении?",
    options:["Ещё одного описания цвета","Имени наблюдателя","Положений в разные моменты времени"], answer:2,
    note:"Чтобы описать движение, нужны наблюдения, связанные пространством и временем. Так понятие дополняется данными опыта."
  };
  return {
    text:"Другая гипотеза гласит: «Вся бумага из этой партии светится под лампой». Как устроить строгую проверку?",
    options:["Сначала проверить лампу, затем искать лист этой партии без свечения","Отобрать только уже светящиеся листы","Испытать лист из любой другой партии"], answer:0,
    note:"Проверка аппаратуры и происхождения образца нужна, чтобы контрпример касался именно заявленной гипотезы."
  };
}
function deepPuzzle(feedback=""){
  const task=extension(active);
  show("puzzle","Углублённое испытание",rooms[active].name,'<div class="paper"><p>'+task.text+'</p></div><div class="tiles">'+
    task.options.map((option,i)=>button("pick",option,picks[0]===i?"selected":"",'data-id="'+i+'" aria-pressed="'+(picks[0]===i)+'"')).join("")+
    '</div><p class="feedback" role="status">'+feedback+'</p>'+artifactHelp()+'<div class="actions">'+button("check","Проверить вывод","gold",picks.length?"":"disabled")+'</div>');
}
function check() {
  if(view!=="puzzle"||state.path.includes(active))return;
  const r=rooms[active], v=variant(active), task=advanced?extension(active):null, answer=task?[task.answer]:r.solution[v];
  const values=r.mode==="switches"?[...picks].sort((a,b)=>a-b):picks;
  if(values.length!==answer.length||!answer.every((id,i)=>values[i]===id)){
    puzzle(r.mode==="experiment"?"Этот образец не опровергает правило. Проверь его происхождение и результат.":"Проверка не сошлась. Перечитай наблюдение и попробуй ещё раз.");
    return;
  }
  if(active>=3&&!advanced){advanced=true;picks=[];deepPuzzle();return;}
  const priorFoundations=allFoundations();
  state.variants[active]=v;state.path.push(active);save();renderHouse();room.refresh(active);
  const keyNotice=!priorFoundations&&allFoundations()?'<p class="key-awarded" role="status">Подсказка. Ключ спрятан '+keyPlaces[keyRoom()]+'.</p>':"";
  const finalNotice=hasAll()?'<p>Обе проверки завершены. Теперь доступна дверь в финальную галерею.</p>':"";
  const affected=rooms.filter((other,i)=>other.source===active&&!state.path.includes(i));
  const influence=affected.length?"Искра изменила детали в комнате «"+affected[0].room+"».":"";
  show("spark",r.name,r.reward,'<div class="final-art" aria-hidden="true">'+r.symbol+'</div><p>'+(task?.note??r.hint)+'</p><p class="key-awarded">У входа появился предмет: '+artifacts[active][1]+'.</p>'+keyNotice+finalNotice+
    (influence?'<p>'+influence+'</p>':'')+'<div class="actions">'+button("close","Продолжить в комнате","gold")+'</div>');
}
function escapeHTML(value) {
  return String(value??"").replace(/[&<>"']/g,char=>({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[char]));
}
function journal(savedId=null) {
  const entries=state.path.map((id,i)=>{
    const r=rooms[id];
    return '<article class="entry"><div class="eyebrow">'+(i+1)+'. '+r.name+'</div><h3>'+r.reward+'</h3><p>'+(variant(id)?r.changed:r.observation)+'</p></article>';
  }).join("");
  const conversations=state.path.map(id=>{
    const choices=discussions[id].map((q,i)=>q.options[state.choices[id]?.[i]]).filter(Boolean);
    return choices.length?'<article class="entry"><h3>'+rooms[id].name+'</h3>'+choices.map(a=>'<p>«'+escapeHTML(a.text)+'»</p>').join("")+'</article>':"";
  }).join("");
  const finds=state.finds.map(i=>hallFinds[i]).map(item=>'<article class="entry"><h3>'+item.name+'</h3><p>'+item.description+'</p></article>').join("");
  const ideas=philosophicalNotes.map((note,id)=>{
    const completed=id<rooms.length&&state.path.includes(id);
    const saved=state.reflections?.[id]??"";
    return '<details class="idea-card"'+(savedId===id?" open":"")+'><summary><span class="idea-heading"><strong>'+note.name+'</strong><small>'+note.method+'</small></span><span class="idea-status">'+(id===5?"дополнительная глава":completed?"испытание пройдено":"справочник")+'</span></summary><div class="idea-body">'+
      '<p><strong>Основная идея.</strong> '+note.idea+'</p><p><strong>Важное различие.</strong> '+note.distinction+'</p>'+
      '<p class="reflection-question"><strong>Вопрос для размышления.</strong> '+note.reflection+'</p>'+
      '<label for="reflection-'+id+'">Твоя мысль</label><textarea class="reflection-input" id="reflection-'+id+'" rows="3" maxlength="1200" placeholder="Запиши свою позицию...">'+escapeHTML(saved)+'</textarea>'+
      '<div class="actions">'+button("save-reflection","Сохранить мысль","outline",'data-id="'+id+'"')+(savedId===id?'<span class="feedback">Сохранено</span>':"")+'</div></div></details>';
  }).join("");
  const debate='<article class="entry debate"><h3>Где идеи спорят</h3>'+
    '<p><strong>Декарт и Поппер.</strong> Декарт ищет несомненное основание знания, а Поппер подчёркивает, что научные теории должны оставаться открытыми критике. Это разные задачи: поиск философской достоверности и метод развития науки.</p>'+
    '<p><strong>Спиноза и Лейбниц.</strong> Оба ищут рациональную связность мира, но Спиноза говорит о единой субстанции, а Лейбниц — о множестве простых субстанций-монад.</p>'+
    '<p><strong>Кант и Гадамер.</strong> Кант исследует условия, делающие опыт возможным; Гадамер показывает, что понимание текста и истории всегда происходит из определённого языка и исторического горизонта.</p></article>';
  show("journal","Записи героя","Журнал",
    (entries||'<p>Пока искр нет. Начни с любой из первых трёх комнат.</p>')+
    '<h3 class="journal-heading">Философский справочник</h3><p class="journal-intro">Не только ответы головоломок, но и идеи, их границы и вопросы, на которые нельзя ответить одной кнопкой.</p>'+
    (conversations?'<h3 class="journal-heading">Мои ответы философам</h3>'+conversations:"")+ideas+debate+
    (finds?'<details><summary>Находки в доме · '+state.finds.length+' / '+hallFinds.length+'</summary>'+finds+'</details>':""));
}
function restartPrompt(returnToEnding=false) {
  show("restart","Дом философии","Начать новую игру?",
    '<p>Сбросятся искры, ответы в диалогах, найденные предметы, ключи, открытые двери и порядок прохождения.</p>'+
    '<p>Личные размышления в журнале сохранятся.</p><div class="actions">'+
    button("restart","Начать заново","gold")+button(returnToEnding?"ending":"close",returnToEnding?"К концовке":"Отмена")+'</div>');
}
function ending() {
  if(!hasAll()||active!==5||(!state.finalProof&&!state.ending))return;
  state.endingId=currentEnding();state.ending=true;save();renderHouse();
  const first=rooms[state.path[0]], last=rooms[state.endingId];
  const route=state.path.map(id=>rooms[id].short).join(" → ");
  const result=choiceResult(state.path,state.choices);
  const reasons=["Ты искал несомненные основания и не принимал видимость за знание.","Ты предпочитал строгие посылки и логически обоснованные выводы.","Ты стремился выяснить причины и достаточные основания происходящего.","Ты обращал внимание на опыт и условия, в которых он становится знанием.","Ты выбирал критическую проверку и был готов пересматривать гипотезы."];
  const reasoning=result.total?'<div class="ending-choices"><h3>Твой философский путь</h3><p>'+reasons[state.endingId]+'</p><p>Твои ответы: '+result.total+' из 10. Ближе всего тебе подход: <strong>'+last.method+'</strong>.</p><div class="approach-results">'+rooms.map((r,i)=>'<div class="approach-result'+(i===state.endingId?" winner":"")+'"><span>'+r.short+'</span><meter min="0" max="'+result.total+'" value="'+result.scores[i]+'"></meter><strong>'+result.scores[i]+'</strong></div>').join("")+'</div></div>':"<p>В этом сохранении ещё нет ответов в диалогах, поэтому финал определён маршрутом.</p>";
  show("ending","Просветление · 5 из 5",last.ending[0],'<div class="conversation-row player-turn"><div class="speaker"><canvas id="player-portrait" width="45" height="47" aria-hidden="true"></canvas><div class="speech-text"><strong>Ты</strong><p>Пять искр. Темнота осталась, и страх не обязан исчезать. Но теперь я умею отличать чувство от знания, сомневаться, обосновывать и проверять свои выводы. Возможно, просветление — не готовая истина, а способность мыслить самостоятельно.</p></div></div></div><div class="final-art" aria-hidden="true">'+last.symbol+'</div><p>'+first.opening+'</p><p>'+last.ending[1]+'</p><p class="result-route"><strong>Результат · 5 из 5 искр</strong><br>'+route+
    '</p>'+reasoning+'<div class="actions">'+button("journal","Открыть журнал")+button("restart-question","Начать новый путь","gold")+'</div>');
  portrait(5,"player-portrait");
}
document.addEventListener("click",event=>{
  const target=event.target.closest("[data-action]");
  if(!target||target.disabled||transitioning)return;
  if(introLocked&&(!modal.open||view!=="monologue")&&target.dataset.action!=="menu")return;
  const id=Number(target.dataset.id);
  switch(target.dataset.action){
    case "play": if(state.introDone){beginMusic();walkHall();}else startIntro();break;
    case "menu":home();break;
    case "new-game":if(state.introDone||state.path.length)restartPrompt();else {corridor.reset();startIntro();}break;
    case "settings":settings();break;
    case "exit": save();$("main-menu").hidden=true;$("exit-screen").hidden=false;syncMusic();window.close();break;
    case "restore-menu": $("exit-screen").hidden=true;$("main-menu").hidden=false;$("primary").focus();break;
    case "plan":plan();break;
    case "map-tab":plan(id);break;
    case "monologue-next":nextMonologue();break;
    case "candle-item":toggleCandelabrum();break;
    case "calm":calmHero();break;
    case "final-answer":answerFinalProof(id);break;
    case "puzzle-item":useArtifact(id,true);break;
    case "puzzle-candle":if(view==="puzzle"&&modal.open){toggleCandelabrum();puzzle();}break;
    case "item":selectArtifact(id);break;
    case "use-held":if(!modal.open)useArtifact();break;
    case "key-item":if(hasKey()){
      const pos=corridor.position(),door=transitions[0];
      if(active===null&&state.stage===0&&!state.unlocked&&Math.hypot(pos.x-door.x,pos.y-door.y)<65)hallInteract(door);
      else monologue(state.unlocked?"Этим ключом я уже отпер проход.":"Кажется, этот ключ подходит к четвёртой двери. Надо добраться до неё и проверить.");
    }break;
    case "seek": {
      if(mapTab!==state.stage||$("corridor").hidden)break;
      const marker=target.dataset.marker;
      const point=[...hallDoors,...transitions].find(d=>d.stage===state.stage&&(d.to!==undefined?"pass-"+d.to:"room-"+d.room)===marker);
      if(point){modal.close();corridor.go(point);$("hall-world").focus({preventScroll:true});}
      break;
    }
    case "hall-use":corridor.use();break;
    case "close":modal.close();break;
    case "room-use":room.use();break;
    case "take-key":
      if(view==="key"&&allFoundations()&&!hasKey()&&keyRoom()===active){
        state.keyFound=true;save();renderHouse();modal.close();room.refresh(active);
      }
      break;
    case "talk":talk();break;
    case "next-line":advanceDialogue();break;
    case "dialog-answer":chooseDialogue(id);break;
    case "puzzle":picks=[];mirror=false;advanced=false;puzzle();break;
    case "mirror":mirror=true;puzzle();break;
    case "pick":select(id);break;
    case "remove":picks.splice(id,1);puzzle();break;
    case "check":check();break;
    case "journal":journal();break;
    case "save-reflection":
      state.reflections??={};
      const thought=$("reflection-"+id)?.value.trim().slice(0,1200)??"";
      if(thought)state.reflections[id]=thought;else delete state.reflections[id];
      save();journal(id);break;
    case "ending":ending();break;
    case "restart-question":restartPrompt(true);break;
    case "restart":{
      const reflections=state.reflections??{};
      state=fresh();state.reflections=reflections;
      save();home();corridor.reset();startIntro();break;
    }
    case "guide":show("guide","Управление","Как играть",'<p>В коридоре стрелки или WASD двигают героя. Нажми на пол или дверь, чтобы подойти к ней. В открытые двери герой входит сам. У предметов и закрытых дверей появляется кнопка осмотра. План помогает найти дорогу.</p><p>Пройди три комнаты, найди ключ по подсказке и отопри четвёртую дверь. Выбирай ответы в беседах с философами. Их реакции и твои решения влияют на финал. Обычные реплики листай кнопкой «Дальше», варианты выбирай мышью или клавишами 1–3. После двух углублённых испытаний откроется финальная галерея. В ней пригодится умение сохранять самообладание даже без канделябра. В журнале сохраняются искры и находки. Канделябр — единственный источник света. Найди его в первом коридоре. После подбора его можно зажечь или погасить клавишей F или нажатием на ячейку. В темноте растёт тревога. Клавиша Q или кнопка «Сосредоточиться» помогает снизить её посредством рассуждения; изученные философские подходы усиливают эффект. Выбери другой предмет в инвентаре, чтобы взять его в свободную руку. У рабочего стола используй кнопку «Применить» или R. Находки также можно применять непосредственно во время испытаний. Ключ открывает дверь рядом с героем.</p>');break;
  }
});
document.addEventListener("keydown",event=>{
  if(event.repeat)return;
  if(!modal.open&&event.code==="KeyQ"&&$("home").hidden){event.preventDefault();calmHero();return;}
  if(event.code==="KeyF"&&$("home").hidden&&(!modal.open||view==="puzzle")){event.preventDefault();toggleCandelabrum();if(modal.open)puzzle();return;}
  if(!modal.open&&event.code==="KeyR"&&$("home").hidden){event.preventDefault();useArtifact();return;}
  if(!modal.open)return;
  if(view==="monologue"&&event.code==="Space"){event.preventDefault();nextMonologue();return;}
  if(view!=="talk"||state.ending)return;
  if(dialogue[dialogueIndex]?.question!==undefined){
    if(/^[123]$/.test(event.key)){event.preventDefault();chooseDialogue(Number(event.key)-1);}
    return;
  }
  if(event.code==="Space"){event.preventDefault();advanceDialogue();}
});
document.addEventListener("change",event=>{
  if(event.target.id==="setting-music"){
    preferences.music=event.target.checked;saveSettings();
    if(preferences.music)beginMusic();else syncMusic();
  }
});
document.addEventListener("input",event=>{
  if(event.target.id==="setting-brightness"){
    preferences.brightness=Number(event.target.value);$("brightness-value").textContent=preferences.brightness+"%";saveSettings();redrawCurrent();
  }
});
modal.addEventListener("close",()=>{finishIntro();renderPanic();redrawCurrent();if($("home").hidden)$(active===null?"hall-world":"world").focus({preventScroll:true});});
document.addEventListener("visibilitychange",()=>{syncMusic();if(!document.hidden)redrawCurrent();});
saveSettings();
landscape();
renderHouse();

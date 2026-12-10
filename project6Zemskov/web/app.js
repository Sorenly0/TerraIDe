"use strict";
const $ = (id) => document.getElementById(id);
const esc = (s) => String(s).replace(/[&<>"']/g, (c) => ({"&":"&amp;","<":"&lt;",">":"&gt;",'"':"&quot;","'":"&#39;"}[c]));
const pct = (n) => n.toLocaleString("ru-RU", {maximumFractionDigits: 1}) + " %";
let catalog, classes, currentFile, sequence = 0;
const routes = ["recognize", "atlas", "model"];

function page() {
  const name = location.hash.slice(1);
  const target = routes.includes(name) ? name : "recognize";
  routes.forEach(id => { $(id).hidden = id !== target; });
  document.querySelectorAll("nav a").forEach(link => {
    const active = link.hash === "#" + target;
    link.classList.toggle("active", active);
    if (active) link.setAttribute("aria-current","page"); else link.removeAttribute("aria-current");
  });
}
function photo(id) { return catalog.assets.covers[id]; }
function nameOf(id) { return id === "outside" ? "Воробей" : classes[id].name; }
function formatCount(n, total) { return n + " из " + total + " · " + pct(100*n/total); }
function exampleButton(id) {
  return '<button class="example" data-example="'+id+'"><img alt="" src="/'+photo(id)+'"><strong>'+esc(nameOf(id))+'<i class="arrow" aria-hidden="true"></i></strong></button>';
}
function showAtlas(group) {
  const groups = ["Все изделия", ...new Set(catalog.classes.map(row=>row.group))];
  $("filters").innerHTML = groups.map(g=>'<button aria-pressed="'+(g===group)+'" class="'+(g===group?"active":"")+'">'+esc(g)+'</button>').join("");
  $("filters").querySelectorAll("button").forEach(b=> { b.onclick = ()=>showAtlas(b.textContent); });
  $("atlas-grid").innerHTML = catalog.classes.filter(r=>group==="Все изделия" || r.group===group).map(r=>
    '<article class="atlas-card"><img loading="lazy" src="/'+photo(r.id)+'" alt="'+esc(r.name)+'"><h3>'+esc(r.name)+'</h3><p>'+esc(r.description)+'</p><button class="text-link" data-example="'+r.id+'">Проверить фото</button></article>'
  ).join("");
}
function showModel() {
  const m = catalog.metrics, key = $("checkpoint").value, r = m.checkpoints[key];
  const states = {
    trained: "Линейная голова обучена на "+m.fit.training+" фотографиях. Оптимизатор Adam, взвешенная по классам кросс-энтропия и L2-регуляризация. По валидационной потере выбрано "+m.fit.epochs+" эпох. Веса визуального энкодера зафиксированы.",
    adapted: "К описаниям добавлены средние векторы реальных фотографий каждого класса. Голова вычислена за один проход по "+m.train+" примерам. Веса энкодера зафиксированы.",
    text: "Нулевая выборка. Для каждого класса усреднены признаки двух авторских англоязычных описаний. Обучающих фотографий у этой головы — 0. Веса энкодера зафиксированы."
  };
  const state = states[key], fresh=m.fresh[key];
  const measures = [["Первое место, исходная проверка",r.top1,r.test],["Первая тройка, исходная проверка",r.top3,r.test],["Верное первое место с учётом отказа",r.accepted_correct,r.test],["Первое место, новые снимки",fresh.top1,fresh.test],["Первая тройка, новые снимки",fresh.top3,fresh.test],["Отклонены посторонние изображения",r.outside_rejected,r.outside_test]];
  const links = [...new Set(Object.values(catalog.assets.covers))].map(p=>{
    const a = catalog.assets.photos[p];
    return '<li>'+esc(a.title)+' · '+esc(a.author)+' · '+esc(a.license)+' · <a target="_blank" rel="noopener" href="'+esc(a.source)+'">Оригинал</a></li>';
  }).join("");
  $("model-body").innerHTML='<div class="model-box"><div class="model-line"><h2>MobileCLIP-S2</h2><span class="count">CPU · ONNX</span></div><p>Свёрточный визуальный энкодер MCi2 обрабатывает центральный фрагмент и полный кадр при разрешении 256 × 256. Усреднённый вектор из 512 признаков сравнивается с описаниями и, в адаптированной версии, с фотопрототипами.</p><p><b>Активный чекпоинт — '+esc(catalog.checkpoints[key])+'.</b> '+state+'</p><label class="picker">Сменить чекпоинт<select id="model-select">'+Object.entries(catalog.checkpoints).map(([v,n])=>'<option value="'+v+'" '+(v===key?"selected":"")+'>'+esc(n)+'</option>').join("")+'</select></label></div>'+
  '<div class="model-box"><h2>Контрольная выборка</h2><p>В проекте '+m.total+' примеров. Исходная проверка охватывает все 24 изделия. Дополнительная проверка включает '+fresh.test+' новых снимков из '+Object.keys(fresh.by_class).length+' классов. Посторонние фотографии проверяются отдельно.</p><div class="scroll"><table><thead><tr><th>Показатель</th><th>Результат</th></tr></thead><tbody>'+measures.map(x=>'<tr><td>'+x[0]+'</td><td>'+formatCount(x[1],x[2])+'</td></tr>').join("")+'</tbody></table></div><p>Процент отдельного снимка выражает относительную уверенность модели. Точность определяется по известным ответам контрольной выборки. Рецептуру визуально похожих сортов хлеба иногда можно отличить только по составу.</p></div>'+
  '<div class="model-box"><h2>Источники</h2><p>Собственная подборка из Wikimedia Commons, Open Food Facts и фотографий российских рецептов. У последних в проекте сохранены векторы признаков. Полный состав выборки, авторы, лицензии и разбиение записаны в dataset/manifest.json.</p><details><summary>Авторы изображений в атласе</summary><ul class="source-list">'+links+'</ul></details></div>';
  $("model-select").onchange = e=> { $("checkpoint").value=e.target.value; changeCheckpoint(); };
}
function rankLine(row) {
  return '<div class="rank"><span>'+esc(row.name)+'</span><b>'+pct(row.percent)+'</b><div class="track"><i style="width:'+Math.max(0,Math.min(100,row.percent))+'%"></i></div></div>';
}
function showResult(r) {
  const title = r.status==="outside"?"Вне каталога":r.status==="uncertain"?"Неоднозначный результат":r.ranking[0].name;
  const note = r.status==="outside"?"Модель не нашла уверенного совпадения. Ниже ближайшие изделия.":r.status==="uncertain"?"Первые варианты близки или уверенность невысока. Сравните их признаки в атласе.":classes[r.ranking[0].id].description;
  $("result").innerHTML='<p class="eyebrow">Результат распознавания</p><h2>'+esc(title)+'</h2><p>'+esc(note)+'</p>'+r.ranking.slice(0,3).map(rankLine).join("")+
    '<p>Вне каталога · <b>'+pct(r.outside)+'</b></p><details><summary>Все 24 класса</summary>'+r.ranking.map(rankLine).join("")+'</details>';
}
async function classify(file, label, ticket) {
  if (!file || ticket!==sequence) return;
  if (file.size>20*1024*1024 || !file.size) { $("feedback").textContent="Выберите непустое изображение размером до 20 МБ."; return; }
  $("feedback").textContent="Распознаём изображение…";
  try {
    const response=await fetch("/api/predict?checkpoint="+$("checkpoint").value,{method:"POST",body:file});
    const result=await response.json();
    if (ticket!==sequence) return;
    if (!response.ok) throw new Error(result.error||"Ошибка распознавания.");
    currentFile={file,label};
    $("user-photo").src=result.preview;
    $("filename").textContent=label;
    $("fileinfo").textContent=result.format+" · "+result.width+" × "+result.height;
    $("empty").hidden=true; $("loaded").hidden=false; $("feature").hidden=true; $("result").hidden=false;
    showResult(result);
    $("feedback").textContent="";
  } catch(e) { if (ticket===sequence) $("feedback").textContent=e.message||"Не удалось обработать файл."; }
}
async function openExample(id) {
  const ticket=++sequence;
  location.hash="recognize"; page();
  $("feedback").textContent="Открываем фотографию…";
  try {
    const response=await fetch("/"+photo(id));
    if (!response.ok) throw new Error("Не удалось открыть пример.");
    await classify(await response.blob(), nameOf(id), ticket);
  } catch(e) { if(ticket===sequence) $("feedback").textContent=e.message; }
}
function changeCheckpoint() {
  showModel();
  ++sequence;
  if (currentFile) classify(currentFile.file,currentFile.label,sequence);
  else $("feedback").textContent="";
}
function take(file) { if (file) { location.hash="recognize"; classify(file,file.name||"Изображение из буфера",++sequence); } }
async function init() {
  const res=await fetch("/api/catalog");
  if (!res.ok) throw new Error("Не удалось загрузить каталог.");
  catalog=await res.json();classes=Object.fromEntries(catalog.classes.map(r=>[r.id,r]));
  const feature=catalog.assets.feature;
  $("feature-photo").src="/"+photo(feature);$("feature-name").textContent=nameOf(feature);
  $("try-feature").onclick=()=>openExample(feature);
  $("examples").innerHTML=catalog.assets.examples.map(exampleButton).join("");
  showAtlas("Все изделия");showModel();page();
  $("checkpoint").onchange=changeCheckpoint;
  document.addEventListener("click",e=>{ const a=e.target.closest("[data-example]"); if(a)openExample(a.dataset.example); });
  document.querySelectorAll("[data-pick]").forEach(b=>b.onclick=()=>$("file").click());
  $("file").onchange=e=>{take(e.target.files[0]);e.target.value="";};
  window.addEventListener("paste",e=>{const img=[...(e.clipboardData?.items||[])].find(i=>i.kind==="file"&&i.type.startsWith("image/")); if(img){e.preventDefault();take(img.getAsFile());}});
  const drop=$("dropbox");
  ["dragenter","dragover"].forEach(event=>drop.addEventListener(event,e=>{e.preventDefault(); drop.classList.add("drag");}));
  drop.addEventListener("dragleave",()=>drop.classList.remove("drag"));
  drop.addEventListener("drop",e=>{e.preventDefault(); drop.classList.remove("drag");if(e.dataTransfer.files.length)take(e.dataTransfer.files[0]);else $("feedback").textContent="Скопируйте само изображение и вставьте его сочетанием Ctrl+V или ⌘V.";});
}
window.addEventListener("hashchange",page);
init().catch(e=>{ $("feedback").textContent=e.message; });

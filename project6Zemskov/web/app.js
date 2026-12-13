"use strict";

const $ = (id) => document.getElementById(id);
const esc = (value) => String(value).replace(/[&<>"']/g, (char) => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
}[char]));
const pct = (value) =>
  value.toLocaleString("ru-RU", { maximumFractionDigits: 1 }) + " %";

let sequence = 0;
let lastFile = null;
let modelInfo = null;

function rankLine(row, index) {
  const width = Math.max(0, Math.min(100, row.percent));
  return `
    <div class="rank ${index === 0 ? "best" : ""}">
      <span>${esc(row.name)}</span>
      <b>${pct(row.percent)}</b>
      <div class="track"><i style="width:${width}%"></i></div>
    </div>
  `;
}

function showResult(result) {
  const title = result.status === "outside"
    ? "Вне каталога"
    : result.status === "uncertain"
      ? "По фото трудно определить вид"
      : result.ranking[0].name;

  const pairHints = {
    saika_baton: "Снимите изделие целиком сверху. У батона часто видны косые надрезы, у сайки — округлые доли или светлый бок.",
    kalach_pretzel: "Покажите изделие целиком сверху: у калача часто одно отверстие или ручка, у классического брецеля — перекрещённые концы. Посыпка и цвет корки сами по себе не определяют класс.",
    darnitsky_borodinsky: "Снимите корку и мякиш крупным планом. У бородинского часто заметен кориандр на корке, у дарницкого корка обычно гладкая."
  };
  const note = result.status === "outside"
    ? "Объект не подтверждён как выпечка из каталога. Ближайшие совпадения не считаются распознаванием."
    : result.status === "uncertain"
      ? result.similar_pair
        ? `Модель затрудняется различить «${result.ranking[0].name}» и «${result.ranking[1].name}». ${pairHints[result.review_pair] || "Попробуйте фото целого изделия и среза."}`
        : "Модель не набрала достаточной уверенности. Посмотрите оценки вариантов ниже."
      : "Наиболее вероятный класс изделия.";

  const ranking = result.status === "outside" ? [] : result.ranking.slice(0, 3);
  $("result").innerHTML = `
    <p class="eyebrow">Результат распознавания</p>
    <h2>${esc(title)}</h2>
    <p class="result-note">${esc(note)}</p>
    ${result.label_text ? `<p class="result-note">Учтена надпись на фото «${esc(result.label_text)}».</p>` : ""}
    ${ranking.map(rankLine).join("")}
    <div class="outside-score">
      <span>Вне каталога</span>
      <b>${pct(result.outside)}</b>
    </div>
  `;
}

async function classify(file, label, ticket) {
  if (!file || ticket !== sequence) return;

  if (!file.size || file.size > 20 * 1024 * 1024) {
    $("feedback").textContent = "Выберите непустое изображение размером до 20 МБ.";
    return;
  }

  $("feedback").textContent = "Распознаём изображение…";
  try {
    const response = await fetch("/api/predict?checkpoint=" + encodeURIComponent($("checkpoint").value), {
      method: "POST",
      body: file
    });
    const result = await response.json();

    if (ticket !== sequence) return;
    if (!response.ok) throw new Error(result.error || "Ошибка распознавания.");

    $("user-photo").src = result.preview;
    $("filename").textContent = label;
    $("fileinfo").textContent =
      result.format + " · " + result.width + " × " + result.height;

    $("empty").hidden = true;
    $("loaded").hidden = false;
    $("result-placeholder").hidden = true;
    $("result").hidden = false;
    showResult(result);
    $("feedback").textContent = "";
  } catch (error) {
    if (ticket === sequence) {
      $("feedback").textContent = error.message || "Не удалось обработать файл.";
    }
  }
}

function take(file) {
  if (file) {
    lastFile = file;
    classify(file, file.name || "Изображение из буфера", ++sequence);
  }
}

function renderModelInfo() {
  if (!modelInfo) return;
  const m = modelInfo, mode = $("checkpoint").value, fit = m.fit;
  const data = m.modes[mode];
  const lines = [
    ["Энкодер", m.encoder + " (замороженные веса)"],
    ["Размер входа", m.image_size + " × " + m.image_size],
    ["Размер эмбеддинга", m.features],
    ["Классы", m.classes],
    ["Режим", data.name],
    ["Файл весов", "heads.npz"],
    ["Версия приложения", m.version],
    ["Активные веса (SHA-256)", m.active_weights_sha?.slice(0,16)]
  ];
  if (mode === "trained") {
    lines.push(["Эпохи обучения головы", fit.epochs],
      ["Оптимизатор", fit.optimization], ["Функция потерь", fit.loss],
      ["Обучающие записи (активный чекпоинт)", fit.training],
      ["Проверенные фото при обучении", fit.verified_training ?? "—"],
      ["Автоматически отобранные фото при обучении", fit.weak_training ?? "—"],
      ["Валидация", fit.validation],
      ["Потери на выбранной эпохе", fit.validation_choice?.loss]);
  } else {
    lines.push(["Обучение линейной головы", "В этом режиме не используется"]);
  }
  for (const [label, metrics] of [["Основной тест", data.test], ["Дополнительный тест", data.fresh]]) {
    if (metrics?.test) lines.push([label + (m.evaluation_kind ? " (актуальная проверка)" : " (архивный отчёт)"), metrics.top1 + "/" + metrics.test + " · " + pct(100 * metrics.top1 / metrics.test)]);
  }
  if (mode === "trained" && m.last_attempt?.test) {
    const a = m.last_attempt;
    lines.push(["Последняя попытка обучения", a.promoted ? "Веса приняты" : "Веса не заменены"],
      ["Тест кандидата (не обязательно активного)", a.top1 + "/" + a.test + " · " + pct(100*a.top1/a.test)],
      ["Записей при последней попытке", a.training]);
  }
  $("model-info").innerHTML = "<dl>" + lines.map(([k,v]) => "<dt>"+esc(k)+"</dt><dd>"+esc(v ?? "—")+"</dd>").join("") + "</dl>";
}
async function loadModelInfo() {
  try {
    const response = await fetch("/api/model");
    if (!response.ok) throw new Error();
    modelInfo = await response.json();
    renderModelInfo();
  } catch {
    $("model-info").textContent = "Не удалось загрузить сведения о модели.";
  }
}
function init() {
  loadModelInfo();
  $("checkpoint").addEventListener("change", () => {
    renderModelInfo();
    if (lastFile) take(lastFile);
  });
  document.querySelectorAll("[data-pick]").forEach((button) => {
    button.addEventListener("click", () => $("file").click());
  });

  $("file").addEventListener("change", (event) => {
    take(event.target.files[0]);
    event.target.value = "";
  });

  window.addEventListener("paste", (event) => {
    const item = [...(event.clipboardData?.items || [])]
      .find((entry) => entry.kind === "file" && entry.type.startsWith("image/"));
    if (item) {
      event.preventDefault();
      take(item.getAsFile());
    }
  });

  const drop = $("dropbox");
  ["dragenter", "dragover"].forEach((name) => {
    drop.addEventListener(name, (event) => {
      event.preventDefault();
      drop.classList.add("drag");
    });
  });

  drop.addEventListener("dragleave", () => drop.classList.remove("drag"));
  drop.addEventListener("drop", (event) => {
    event.preventDefault();
    drop.classList.remove("drag");
    if (event.dataTransfer.files.length) {
      take(event.dataTransfer.files[0]);
    } else {
      $("feedback").textContent =
        "Скопируйте само изображение и вставьте его сочетанием Ctrl+V или ⌘V.";
    }
  });
}

init();

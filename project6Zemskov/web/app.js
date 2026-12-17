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

  const note = result.status === "outside"
    ? "Совпадений нет. На фото не удалось подтвердить выпечку из каталога."
    : result.status === "uncertain"
      ? "Совпадение не подтверждено. Попробуйте снять изделие целиком при хорошем освещении."
      : "Наиболее вероятный класс изделия.";

  const ranking = result.status === "known" ? result.ranking.slice(0, 3) : [];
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

  $("result").hidden = true;
  $("result").replaceChildren();
  $("result-placeholder").hidden = false;
  $("loaded").hidden = true;
  $("empty").hidden = false;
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
  if (m.coverage?.classes) {
    const c = m.coverage;
    lines.push(["Фото при последней проверке набора", c.total],
      ["Фотографии в репозитории", c.bundled ?? c.total],
      ["Проверены по внешним ссылкам", c.linked ?? 0],
      ["Классы с " + c.target + " фото и более", c.complete + "/" + m.classes],
      ["Не хватает по всем классам", c.missing]);
  }
  if (mode === "trained" && m.catalog_summary) {
    const s = m.catalog_summary;
    lines.push(["Верно распознано с подтверждением", (s.test.known_correct + s.new_test.known_correct) + "/" + (s.test.total + s.new_test.total)],
      ["Ошибочно подтверждено на фото выпечки", s.test.wrong_known + s.new_test.wrong_known],
      ["Не удалось уточнить вид", s.test.uncertain + s.new_test.uncertain],
      ["Выпечка отклонена как посторонний объект", s.test.rejected + s.new_test.rejected],
      ["Ошибочных совпадений среди посторонних фото", (s.apple.total + s.outside_test.total - s.apple.rejected - s.outside_test.rejected) + "/" + (s.apple.total + s.outside_test.total)]);
  }
  if (mode === "trained") {
    lines.push(["Эпохи обучения головы", fit.epochs],
      ["Оптимизатор", fit.optimization], ["Функция потерь", fit.loss],
      ["Обучающие записи (активный чекпоинт)", fit.training],
      ["Проверенные фото при обучении", fit.verified_training ?? "—"],
      ["Фото по ссылкам при обучении", fit.linked_photos ?? 0],
      ["Автоматически отобранные фото при обучении", fit.weak_training ?? "—"],
      ["Валидация", fit.validation],
      ["Потери на выбранной эпохе", fit.validation_choice?.loss]);
  } else {
    lines.push(["Обучение линейной головы", "В этом режиме не используется"]);
  }
  for (const [label, metrics] of [["Первый вариант до проверки уверенности, основной тест", data.test], ["Первый вариант до проверки уверенности, дополнительный тест", data.fresh]]) {
    if (metrics?.test) lines.push([label + (m.evaluation_kind ? " (актуальная проверка)" : " (архивный отчёт)"), metrics.top1 + "/" + metrics.test + " · " + pct(100 * metrics.top1 / metrics.test)]);
  }
  if (mode === "trained" && m.last_attempt?.test) {
    const a = m.last_attempt;
    lines.push(["Последняя попытка обучения", a.promoted ? "Веса приняты" : "Веса не заменены"],
      ["Тест кандидата (не обязательно активного)", a.top1 + "/" + a.test + " · " + pct(100*a.top1/a.test)],
      ["Записей при последней попытке", a.training]);
  }
  const list = rows => "<dl>" + rows.map(([k,v]) =>
    "<dt>" + esc(k) + "</dt><dd>" + esc(v ?? "—") + "</dd>").join("") + "</dl>";
  let breakdown = "";
  if (m.coverage?.classes) {
    const rows = Object.entries(m.coverage.classes)
      .sort((a,b) => b[1].missing - a[1].missing)
      .map(([id,c]) => [m.class_names?.[id] ?? id,
        c.photos + " из " + m.coverage.target + (c.linked ? " · по ссылкам " + c.linked : "") + (c.missing ? " · не хватает " + c.missing : " · собрано")]);
    breakdown = "<details><summary>Фотографии по классам</summary>" + list(rows) + "</details>";
  }
  $("model-info").innerHTML = list(lines) + breakdown;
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

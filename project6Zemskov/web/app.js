"use strict";

const $ = (id) => document.getElementById(id);
const esc = (value) => String(value).replace(/[&<>"']/g, (char) => ({
  "&": "&amp;", "<": "&lt;", ">": "&gt;", '"': "&quot;", "'": "&#39;"
}[char]));
const pct = (value) =>
  value.toLocaleString("ru-RU", { maximumFractionDigits: 1 }) + " %";

let sequence = 0;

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
    const response = await fetch("/api/predict", {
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
  if (file) classify(file, file.name || "Изображение из буфера", ++sequence);
}

function init() {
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

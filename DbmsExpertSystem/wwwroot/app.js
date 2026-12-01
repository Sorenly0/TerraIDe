const heading = document.querySelector('#prompt');
const stage = document.querySelector('#stage');
const error = document.querySelector('#error');
const choices = document.querySelector('#choices');
const result = document.querySelector('#result');
const back = document.querySelector('#back');
const reset = document.querySelector('#reset');
const trace = document.querySelector('#trace');
const empty = document.querySelector('#empty');
const scenario = document.querySelector('#scenario');
const run = document.querySelector('#run');

let history = [];
let cases = [];
let busy = false;
let canRestart = false;

function node(tag, text, className) {
  const element = document.createElement(tag);
  element.textContent = text;
  if (className) element.className = className;
  return element;
}

function updateControls() {
  choices.querySelectorAll('button').forEach(button => { button.disabled = busy; });
  back.disabled = busy || history.length === 0;
  reset.disabled = busy || (!canRestart && history.length === 0);
  scenario.disabled = busy || cases.length === 0;
  run.disabled = busy || scenario.value === '';
}

function render(data) {
  choices.replaceChildren();
  result.replaceChildren();
  trace.replaceChildren();
  for (const step of data.path) {
    const item = document.createElement('li');
    item.append(node('span', step.prompt), node('strong', step.label));
    trace.append(item);
  }
  empty.hidden = data.path.length > 0;
  result.hidden = !data.result;

  if (data.question) {
    stage.textContent = 'Вопрос ' + (data.path.length + 1);
    heading.textContent = data.question.prompt;
    for (const choice of data.question.choices) {
      const button = node('button', choice.label, 'choice');
      button.type = 'button';
      const arrow = node('span', '→', 'arrow');
      arrow.setAttribute('aria-hidden', 'true');
      button.append(arrow);
      button.addEventListener('click', () => evaluate([...history, choice.id]));
      choices.append(button);
    }
    return;
  }

  const { id, outcome, product } = data.result;
  stage.textContent = (product ? 'Рекомендация ' : 'Требуется уточнение ') + id;
  heading.textContent = product ? product.name + ' — ' + outcome.title : outcome.title;
  result.append(node('p', outcome.reason));
  const note = node('div', '', 'result-note');
  note.append(node('strong', 'Что проверить'), node('p', outcome.check));
  result.append(note);
  if (product) {
    result.append(node('h3', 'Архитектура и лицензия'), node('p', product.architecture + '. ' + product.license + '.'));
  }
  result.append(node('p', 'Источники в отчёте ' + outcome.sources.map(id => '[' + id + ']').join(', ') + '.', 'muted'));
}

async function evaluate(answers, focus = true) {
  if (busy) return;
  busy = true;
  error.hidden = true;
  updateControls();
  try {
    const response = await fetch('/api/evaluate', {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ answers })
    });
    const data = await response.json();
    if (!response.ok) throw new Error(data.error || 'Система не смогла обработать ответы.');
    history = answers;
    canRestart = false;
    render(data);
    if (focus) heading.focus();
  } catch {
    error.textContent = 'Не удалось получить ответ системы. Проверьте соединение и повторите действие.';
    error.hidden = false;
    canRestart = true;
  } finally {
    busy = false;
    updateControls();
  }
}

back.addEventListener('click', () => evaluate(history.slice(0, -1)));
reset.addEventListener('click', () => {
  scenario.value = '';
  evaluate([]);
});
scenario.addEventListener('change', updateControls);
run.addEventListener('click', () => {
  const selected = cases.find(item => item.id === scenario.value);
  if (selected) evaluate(selected.answers);
});

async function loadScenarios() {
  try {
    const response = await fetch('/api/scenarios');
    if (!response.ok) throw new Error('Сценарии недоступны');
    cases = await response.json();
    for (const item of cases) {
      const option = node('option', item.title);
      option.value = item.id;
      scenario.append(option);
    }
    updateControls();
  } catch {
    scenario.options[0].textContent = 'Сценарии недоступны';
  }
}

evaluate([], false);
loadScenarios();

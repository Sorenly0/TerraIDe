const svgNamespace = 'http://www.w3.org/2000/svg';
const viewport = document.querySelector('#graph-viewport');
const content = document.querySelector('#graph-content');
const status = document.querySelector('#graph-status');
const tabs = [...document.querySelectorAll('[data-mode]')];
const scenarioField = document.querySelector('#scenario-field');
const scenarioSelect = document.querySelector('#graph-scenario');
const nodeTitle = document.querySelector('#node-title');
const nodeHelp = document.querySelector('#node-help');
const nodeDetail = document.querySelector('#node-detail');
const ranking = document.querySelector('#ranking');
const reference = document.querySelector('#edge-reference');
const zoomLabel = document.querySelector('#zoom-label');

const cardWidth = 212;
const cardHeight = 86;
const rowStep = 110;
const number = new Intl.NumberFormat('ru', { maximumFractionDigits: 4 });
const operationNames = { and: 'И', or: 'ИЛИ', single: 'Одна связь' };
const loaded = new Map();

let activeMode;
let activeNode;
let rendered;
let zoom = 1;

function html(tag, text) {
  const element = document.createElement(tag);
  element.textContent = text;
  return element;
}

function svg(tag, attributes = {}, text = '') {
  const element = document.createElementNS(svgNamespace, tag);
  for (const [key, value] of Object.entries(attributes)) element.setAttribute(key, value);
  element.textContent = text;
  return element;
}

function treeLayout(source) {
  const nodes = [];
  const edges = [];
  let row = 0;
  let maxLevel = 0;

  function visit(id, level) {
    maxLevel = Math.max(maxLevel, level);
    const question = source.questions[id];
    let node;
    if (question) {
      const children = question.choices.map(choice => {
        edges.push({ from: id, to: choice.next, label: choice.id, detail: choice.label });
        return visit(choice.next, level + 1);
      });
      const y = (children[0].y + children.at(-1).y) / 2;
      node = { id, title: question.prompt, level, y };
    } else {
      const outcome = source.outcomes[id];
      const product = source.products[outcome.productId];
      const title = product ? product.name + ' — ' + outcome.title : outcome.title;
      node = { id, title, level, y: row++ * rowStep, kind: product ? 'outcome' : 'clarification',
        detail: [outcome.reason, outcome.check] };
    }
    nodes.push(node);
    return node;
  }

  visit(source.root, 0);
  return { nodes, edges, origin: source.root, layers: Array.from({ length: maxLevel + 1 }, (_, index) =>
    index === 0 ? 'Начало опроса' : 'После ' + index + ' ' + (index === 1 ? 'ответа' : 'ответов')) };
}

function weightedLayout(source, result) {
  const layers = [source.inputs, source.nodes.filter(node => node.category === 'intermediate'),
    source.nodes.filter(node => node.category === 'output')];
  const rows = layers[0].length;
  const leaderIds = new Set(result.leaders.map(leader => leader.id));
  const nodes = layers.flatMap((layer, level) => layer.map((node, row) => {
    const operation = operationNames[node.operation];
    const group = node.operation === 'and' ? ' · kИ = ' + number.format(node.groupCoefficient) : '';
    return {
      id: node.id, title: node.title, level, y: (row + (rows - layer.length) / 2) * rowStep,
      kind: level === 1 ? 'operation' : level === 2 ? 'outcome' : '',
      leader: leaderIds.has(node.id),
      caption: operation ? operation + group : 'Вход', operation: node.operation,
      value: result.values[node.id],
      detail: [node.meaning, node.coefficientSource].filter(Boolean)
    };
  }));
  const edges = source.nodes.flatMap(node => node.links.map(link => ({
    from: link.from, to: node.id, label: 'k = ' + number.format(link.coefficient), detail: link.reason,
    operation: operationNames[node.operation]
  })));
  return { nodes, edges, layers: ['Входные признаки', 'Операции', 'Решения'] };
}

function wrap(text, width) {
  const lines = [''];
  for (const word of text.split(/\s+/)) {
    const line = lines.at(-1);
    if (line && line.length + word.length + 1 > width) lines.push(word);
    else lines[lines.length - 1] = line ? line + ' ' + word : word;
  }
  return lines;
}

function draw(layout, weighted) {
  const stride = weighted ? 382 : 330;
  const left = 22;
  const top = 43;
  const width = left * 2 + (layout.layers.length - 1) * stride + cardWidth;
  const height = top + Math.max(...layout.nodes.map(node => node.y)) + cardHeight + 20;
  const root = svg('svg', { viewBox: '0 0 ' + width + ' ' + height, role: 'group', 'aria-label': 'Узлы и направленные связи' });
  const position = new Map(layout.nodes.map(node => [node.id, { x: left + stride * node.level, y: top + node.y }]));
  const defs = svg('defs');
  const marker = svg('marker', { id: 'arrow-tip', viewBox: '0 0 8 8', refX: 7, refY: 4,
    markerWidth: 7, markerHeight: 7, orient: 'auto' });
  marker.append(svg('path', { d: 'M 0 0 L 8 4 L 0 8 z', fill: '#658778' }));
  defs.append(marker);
  root.append(defs);

  layout.layers.forEach((title, level) =>
    root.append(svg('text', { x: left + stride * level, y: 25, class: 'graph-layer-title' }, title)));

  const edgeLayer = svg('g', { 'aria-hidden': 'true' });
  const incoming = new Map(layout.nodes.map(node => [node.id, []]));
  for (const edge of layout.edges) incoming.get(edge.to).push(edge);
  let directCount = 0;
  const edges = layout.edges.map(edge => {
    const from = position.get(edge.from);
    const to = position.get(edge.to);
    const x1 = from.x + cardWidth;
    const y1 = from.y + cardHeight / 2;
    const x2 = to.x - 3;
    const siblings = incoming.get(edge.to);
    const fan = weighted ? (siblings.indexOf(edge) - (siblings.length - 1) / 2) * 11 : 0;
    const y2 = to.y + cardHeight / 2 + fan;
    const skip = to.x - from.x > stride;
    const midX = (x1 + x2) / 2;
    const midY = (y1 + y2) / 2;
    let path = `M ${x1} ${y1} C ${midX} ${y1}, ${midX} ${y2}, ${x2} ${y2}`;
    if (skip) {
      // Route direct links above the operation nodes so the middle column cannot cover them.
      const lane = 59 + 8 * directCount++;
      const start = x1 + 68;
      const end = x2 - 68;
      path = `M ${x1} ${y1} Q ${start} ${y1}, ${start} ${lane} H ${end} Q ${end} ${y2}, ${x2} ${y2}`;
    }
    const element = svg('g', { class: 'graph-edge' + (weighted ? ' weighted' : '') });
    element.append(
      svg('title', {}, edge.from + ' → ' + edge.to + ' · ' + (weighted ? edge.label + ' · ' : '') + edge.detail),
      svg('path', { d: path, 'marker-end': 'url(#arrow-tip)' }),
      svg('text', { x: skip ? x1 + 34 : midX, y: skip ? y1 - 7 : midY - 5, 'text-anchor': 'middle' }, edge.label)
    );
    edgeLayer.append(element);
    return { ...edge, element };
  });
  for (const node of layout.nodes.filter(node => node.operation === 'and')) {
    const { x, y } = position.get(node.id);
    const middle = y + cardHeight / 2;
    const half = (incoming.get(node.id).length - 1) * 5.5 + 6;
    edgeLayer.append(svg('path', { d: `M ${x - 11} ${middle - half} Q ${x - 29} ${middle}, ${x - 11} ${middle + half}`,
      class: 'graph-and-arc' }));
  }
  root.append(edgeLayer);

  const nodes = new Map(layout.nodes.map(node => {
    const { x, y } = position.get(node.id);
    const element = svg('g', { transform: 'translate(' + x + ' ' + y + ')', class:
      ['graph-node', node.kind, node.leader && 'is-leader'].filter(Boolean).join(' '),
      'data-node': node.id, role: 'button', tabindex: 0, 'aria-pressed': 'false',
      'aria-label': node.id + ' ' + node.title });
    element.append(
      svg('title', {}, node.title),
      svg('rect', { width: cardWidth, height: cardHeight, rx: 9 }),
      svg('text', { x: 10, y: 17, class: 'node-id' }, node.id + (node.caption ? ' · ' + node.caption : ''))
    );
    const label = svg('text', { x: 10, y: 35 });
    const lines = wrap(node.title, 28);
    lines.slice(0, 3).forEach((line, index) => {
      const text = index === 2 && lines.length > 3 ? line + '…' : line;
      label.append(svg('tspan', { x: 10, dy: index === 0 ? 0 : 14 }, text));
    });
    element.append(label);
    if (node.value !== undefined) element.append(svg('text', { x: 10, y: 78, class: 'node-id' }, 'q = ' + number.format(node.value)));
    element.addEventListener('click', () => selectNode(activeNode === node.id ? null : node.id));
    element.addEventListener('keydown', event => {
      if (event.key === 'Enter' || event.key === ' ') {
        event.preventDefault();
        selectNode(activeNode === node.id ? null : node.id);
      }
    });
    root.append(element);
    return [node.id, { ...node, element }];
  }));

  viewport.replaceChildren(root);
  return { root, nodes, edges, width, height, originY: position.get(layout.origin)?.y };
}

function selectNode(id) {
  activeNode = id;
  for (const node of rendered.nodes.values()) {
    node.element.classList.toggle('selected', node.id === id);
    node.element.setAttribute('aria-pressed', node.id === id);
  }
  for (const edge of rendered.edges) {
    const connected = edge.from === id || edge.to === id;
    edge.element.classList.toggle('active', connected);
    edge.element.classList.toggle('dimmed', Boolean(id) && !connected);
  }

  nodeDetail.replaceChildren();
  nodeHelp.hidden = Boolean(id);
  const node = rendered.nodes.get(id);
  nodeTitle.textContent = node ? node.id + ' · ' + node.title : 'Узел графа';
  if (!node) return;
  if (node.caption) nodeDetail.append(html('p', node.caption + ' · q = ' + number.format(node.value)));
  for (const detail of node.detail ?? []) nodeDetail.append(html('p', detail));

  const connections = rendered.edges.filter(edge => edge.from === id || edge.to === id);
  if (connections.length) {
    const list = html('ul', '');
    for (const edge of connections) list.append(html('li',
      edge.from + ' → ' + edge.to + ' · ' + (edge.operation ? edge.label + ' · ' : '') + edge.detail));
    nodeDetail.append(list);
  }
}

function scale(value, center = true) {
  const x = (viewport.scrollLeft + viewport.clientWidth / 2) / zoom;
  const y = (viewport.scrollTop + viewport.clientHeight / 2) / zoom;
  zoom = Math.min(1.7, Math.max(.12, value));
  rendered.root.setAttribute('width', rendered.width * zoom);
  rendered.root.setAttribute('height', rendered.height * zoom);
  zoomLabel.textContent = Math.round(zoom * 100) + ' %';
  if (center) {
    viewport.scrollLeft = x * zoom - viewport.clientWidth / 2;
    viewport.scrollTop = y * zoom - viewport.clientHeight / 2;
  }
}

function renderRanking(result, graph) {
  const leaders = result.leaders.map(item => item.id + ' · ' + item.title);
  document.querySelector('#ranking-summary').textContent = leaders.length
    ? 'Максимальная поддержка ' + number.format(result.leaders[0].value) + ' · ' + leaders.join(', ')
    : 'В этом сценарии ни одно решение не получило положительной поддержки.';
  const verdict = result.leaders.some(item => item.id === result.scenario.expectedLeader)
    ? 'Ожидание подтвердилось.' : 'Лидер расчёта отличается от ожидаемого.';
  document.querySelector('#ranking-expectation').textContent = result.scenario.expertExpectation + '. ' + verdict;
  document.querySelector('#ranking-list').replaceChildren(...result.outputs.map(item =>
    html('li', item.id + ' · ' + item.title + ' — ' + number.format(item.value))));

  const rows = [];
  for (const node of graph.nodes) {
    if (node.operation === 'and') rows.push(['Группа условий', node.id, 'И', number.format(node.groupCoefficient), node.coefficientSource]);
    for (const link of node.links) rows.push([link.from, node.id, operationNames[node.operation], number.format(link.coefficient), link.reason]);
  }
  document.querySelector('#edge-rows').replaceChildren(...rows.map(row => {
    const tr = html('tr', '');
    tr.append(...row.map(value => html('td', value)));
    return tr;
  }));
}

function renderMode(data) {
  const weighted = activeMode === 'weighted';
  const result = weighted ? data.results[scenarioSelect.selectedIndex] : null;
  const layout = weighted ? weightedLayout(data.graph, result) : treeLayout(data);
  content.hidden = false;
  scenarioField.hidden = ranking.hidden = reference.hidden = !weighted;

  if (weighted) {
    status.textContent = data.graph.inputs.length + ' входов · ' + layout.nodes.filter(node => node.kind === 'operation').length +
      ' промежуточных узлов · ' + result.outputs.length + ' решений. Оценки показывают поддержку в рамках модели.';
    renderRanking(result, data.graph);
  } else {
    const recommendations = layout.nodes.filter(node => node.kind === 'outcome').length;
    status.textContent = Object.keys(data.questions).length + ' вопрос · ' + recommendations + ' рекомендаций · ' +
      (Object.keys(data.outcomes).length - recommendations) + ' уточнения. Коды ответов подписаны на дугах. Полный текст доступен при выборе узла.';
  }

  rendered = draw(layout, weighted);
  scale(1, false);
  viewport.scrollLeft = 0;
  viewport.scrollTop = weighted ? 0 : Math.max(0, rendered.originY - viewport.clientHeight / 2);
  selectNode(null);
}

async function showMode(mode) {
  activeMode = mode;
  for (const tab of tabs) tab.setAttribute('aria-pressed', tab.dataset.mode === mode);
  content.hidden = true;
  status.textContent = 'Загрузка графа…';
  try {
    if (!loaded.has(mode)) {
      const response = await fetch('/api/graph/' + mode);
      if (!response.ok) throw new Error('Граф недоступен');
      loaded.set(mode, await response.json());
    }
    if (activeMode !== mode) return;
    const data = loaded.get(mode);
    if (mode === 'weighted' && !scenarioSelect.options.length) {
      scenarioSelect.append(...data.results.map(result => html('option', result.scenario.title)));
    }
    renderMode(data);
  } catch {
    if (activeMode === mode) status.textContent = 'Не удалось загрузить граф. Повторите выбор схемы.';
  }
}

for (const tab of tabs) tab.addEventListener('click', () => showMode(tab.dataset.mode));
scenarioSelect.addEventListener('change', () => {
  const selected = activeNode;
  const previous = { x: viewport.scrollLeft, y: viewport.scrollTop, zoom };
  renderMode(loaded.get('weighted'));
  scale(previous.zoom, false);
  viewport.scrollLeft = previous.x;
  viewport.scrollTop = previous.y;
  selectNode(selected);
});
document.querySelector('#zoom-in').addEventListener('click', () => scale(zoom * 1.25));
document.querySelector('#zoom-out').addEventListener('click', () => scale(zoom / 1.25));
document.querySelector('#zoom-fit').addEventListener('click', () => {
  scale(Math.min(viewport.clientWidth / rendered.width, viewport.clientHeight / rendered.height), false);
  viewport.scrollLeft = 0;
  viewport.scrollTop = 0;
});

showMode('tree');

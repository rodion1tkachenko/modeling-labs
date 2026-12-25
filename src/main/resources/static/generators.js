import {$, element} from './dom.js';

const decimal = new Intl.NumberFormat('ru-RU', {maximumFractionDigits: 4});
const fmt = value => decimal.format(value);
const laws = {RAYLEIGH: 'Релея', NORMAL: 'Нормальное', LOGISTIC: 'Логистическое'};
let request;

function svg(tag, attributes, content) {
  const node = document.createElementNS('http://www.w3.org/2000/svg', tag);
  for (const [key, value] of Object.entries(attributes)) node.setAttribute(key, value);
  if (content !== undefined) node.textContent = content;
  $('generator-chart').append(node);
}

function chart({histogram, curve}) {
  $('generator-chart').replaceChildren();
  const left = 51, right = 603, top = 14, bottom = 184;
  const lower = histogram[0].lower, upper = histogram.at(-1).upper;
  const max = Math.max(...histogram.map(b => b.density), ...curve.map(p => p.density));
  const x = t => left+(right-left)*(t-lower)/(upper-lower);
  const y = d => bottom-(bottom-top)*d/max;
  svg('path', {d:`M${left} ${top} V${bottom} H${right}`, class:'axis'});
  for (const bar of histogram) {
    svg('rect', {x:x(bar.lower), y:y(bar.density), width:x(bar.upper)-x(bar.lower)-1,
      height:bottom-y(bar.density), class:'histogram-bar'});
  }
  svg('polyline', {points:curve.map(p => `${x(p.hours)},${y(p.density)}`).join(' '), class:'density-curve'});
  for (let i=0; i<=4; i++) {
    const time = lower+(upper-lower)*i/4;
    svg('text', {x:x(time), y:202, 'text-anchor':'middle'}, fmt(time));
  }
  svg('text', {x:right, y:220, 'text-anchor':'end'}, 'часы');
  svg('text', {x:left-5, y:18, 'text-anchor':'end'}, fmt(max));
  svg('text', {x:left-5, y:bottom, 'text-anchor':'end'}, '0');
}

function showCheck(result, check) {
  const {law, location, scale} = check;
  const params = law === 'RAYLEIGH' ? 'σ = '+fmt(scale) : law === 'NORMAL'
    ? 'm = '+fmt(location)+', σ = '+fmt(scale) : 'μ = '+fmt(location)+', s = '+fmt(scale);
  $('generator-parameters').textContent = laws[law]+' · '+params;
  chart(check);
  const outcome = check.pValue < result.alpha ? 'Гипотеза отклоняется' : 'Нет оснований отклонить гипотезу';
  $('generator-pearson').textContent = `χ² = ${fmt(check.chiSquare)} · порог ${fmt(check.critical)} · p = ${fmt(check.pValue)} · ${outcome}`;
  const moments = [['Среднее, ч', check.mean, check.expectedMean], ['СКО, ч', check.deviation, check.expectedDeviation]];
  const headings = element('tr','');
  for (const name of ['Показатель', 'Выборка', 'Теория']) headings.append(element('th', name));
  $('generator-moments').replaceChildren(headings, ...moments.map(([label, sample, theory]) => {
    const row = element('tr','');
    row.append(element('td', label), element('td', fmt(sample)), element('td', fmt(theory)));
    return row;
  }));
}

export function installGeneratorChecks(seed) {
  request?.abort();
  const panel = $('generator-panel');
  panel.hidden = seed === null;
  panel.open = false;
  $('generator-result').hidden = true;
  $('generator-status').textContent = '';
  panel.ontoggle = async () => {
    if (!panel.open || seed === null || !$('generator-result').hidden) return;
    request?.abort();
    const controller = new AbortController();
    request = controller;
    $('generator-status').textContent = 'Проверяем генераторы…';
    try {
      const response = await fetch('/api/generators?seed='+seed, {signal:controller.signal});
      if (!response.ok) throw Error();
      const result = await response.json();
      if (request !== controller || controller.signal.aborted) return;
      const select = $('generator-variable');
      select.replaceChildren(...result.checks.map(check => element('option', check.variable)));
      select.onchange = () => showCheck(result, result.checks[select.selectedIndex]);
      select.onchange();
      $('generator-status').textContent = `Seed ${result.seed} · ${result.sampleSize} значений на величину · ${result.degrees} степеней свободы · α = ${fmt(result.alpha)}`;
      $('generator-result').hidden = false;
    } catch (error) {
      if (!controller.signal.aborted) $('generator-status').textContent = 'Проверка не загрузилась. Закройте и снова откройте раздел.';
    }
  };
}

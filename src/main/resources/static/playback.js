import {$, number, element} from './dom.js';
import {buildDiagram, showFlow} from './diagram.js';

let frames = [], index = 0, timer = null;
let appliedConfig = null, applying = false;

export function pause() {
  clearInterval(timer);
  timer = null;
  $('play').textContent = index ? 'Продолжить' : 'Старт';
}
function render() {
  const s = frames[index];
  $('clock').textContent = number(s.time) + ' / '+number(appliedConfig.duration)+' ч';
  $('seek').value = index;
  showFlow(s);
  const metrics = [['Поступило',s.arrived],['Готово',s.ready],['Возвраты в Q2',s.faults],
    ['Среднее ожидание за вход в очередь',number(s.wait)+' ч'],['Подготовки с временной парой',number(100*s.temp)+' %'],
    ['Ускоренные первичные съёмки',number(100*s.fast)+' %']];
  $('metrics').replaceChildren(...metrics.map(([label,value]) => {
    const row = element('tr',''); row.append(element('td',label),element('td',value)); return row;
  }));
  const rows = [];
  for(let i=index;i>=0 && rows.length<30;i--) {
    for(const msg of [...frames[i].events].reverse()){
      const row = element('div','','entry');
      row.append(element('time',number(frames[i].time)+' ч'),element('span',msg)); rows.push(row);
    }
  }
  $('journal').replaceChildren(...(rows.length?rows:[element('span','Первое поступление — в '+number(Math.min(...['t11','t12','t13','t14'].map(k=>appliedConfig[k])))+' ч.')]));
  const done = index === frames.length-1;
  if(done) pause();
  $('play').disabled = $('step').disabled = $('next').disabled = done || applying;
  if(done) $('play').textContent='Завершено';
}
function run() {
  clearInterval(timer);
  $('play').textContent='Пауза';
  timer = setInterval(() => {index++; render();}, 500/Number($('speed').value));
}
/**
 * Заменяет воспроизводимый результат только после успешного ответа сервера.
 * Новый эксперимент всегда открывается с нулевого времени на паузе.
 */
export function installExperiment(result) {
  frames = result.frames;
  appliedConfig = result.config;
  index = 0;
  $('seek').max = frames.length-1;
  $('download').href='/protocol.csv?'+new URLSearchParams(appliedConfig);
  buildDiagram(appliedConfig);
  pause();
}

export function setBusy(busy) {
  applying = busy;
  for (const input of $('parameter-form').querySelectorAll('input,button')) input.disabled=busy;
  for (const id of ['play','step','next','reset','seek','speed']) $(id).disabled=busy;
  if (!busy && frames.length) render();
}

export function initializePlayback() {
  $('next').onclick = () => {
    do { index++; } while (index < frames.length-1 && !frames[index].moves.length);
    pause(); render();
  };
  $('play').onclick = () => timer===null ? run() : pause();
  $('step').onclick = () => {index++; pause(); render();};
  $('reset').onclick = () => {index=0; pause(); render();};
  $('seek').oninput = () => {index=Number($('seek').value); pause(); render();};
  $('speed').onchange = () => {if(timer!==null) run();};
}

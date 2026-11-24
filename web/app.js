const $ = id => document.getElementById(id);
let frames = [], index = 0, timer = null;
let definitions = [], appliedConfig = null, applying = false;
const number = n => n.toLocaleString('ru-RU', {maximumFractionDigits: 2});
function element(tag, text, cls) {
  const el = document.createElement(tag);
  el.textContent = text;
  if (cls) el.className = cls;
  return el;
}
const sourceNames = ['Ролики', 'Короткий метр', 'Средний метр', 'Полный метр'];
let prepNames = [];
const routes = new Map(), captions = new Map();
const filmPool = 'Съёмочные группы';

function svg(tag, attrs, parent = $('flow')) {
  const node = document.createElementNS('http://www.w3.org/2000/svg', tag);
  for (const [key,value] of Object.entries(attrs)) node.setAttribute(key,value);
  parent.append(node);
  return node;
}
function caption(x,y,value,cls='') {
  const node = svg('text',{x,y,class:cls});
  node.textContent = value;
  return node;
}
function box(key,x,y,width,height,title,detail,fill='#fff') {
  svg('rect',{x,y,width,height,fill,stroke:'#555'});
  caption(x+width/2,y+20,title,'name');
  captions.set(key,caption(x+width/2,y+39,detail,'minor'));
}
function route(from,to,d,x,y) {
  const group = svg('g',{});
  svg('path',{d,class:'path'},group);
  const ids = svg('text',{x,y,class:'ids'},group);
  routes.set(from+'→'+to,{group,ids});
}
function buildDiagram() {
  $('flow').replaceChildren();
  routes.clear();
  captions.clear();
  prepNames = Array.from({length: appliedConfig.n11}, (_,i) => 'И'+(i+1));
  prepNames.push('В1 + В2');
  const columns = 4;
  const prepRows = Math.ceil(prepNames.length / columns);
  const q2Y = 184 + prepRows * 90 + 20;
  const filmY = q2Y + 100;
  const filmRows = Math.ceil(appliedConfig.n21 / 6);
  const filmBottom = filmY + 30 + filmRows * 65;
  const exitY = filmBottom + 70;
  $('flow').setAttribute('viewBox', '0 0 960 '+(exitY+60));

  const defs = svg('defs',{});
  for (const [id,fill] of [['arrow','#777'],['used','#133eae']]) {
    const marker = svg('marker',{id,viewBox:'0 0 10 10',refX:9,refY:5,
      markerWidth:7,markerHeight:7,orient:'auto-start-reverse'},defs);
    svg('path',{d:'M0 0 L10 5 L0 10 z',fill},marker);
  }
  sourceNames.forEach((name,i) => {
    const x = 105 + 218*i, port = 260 + 112*i;
    route(name,'Q1',`M${x} 54 L${port} 91`,(x+port)/2,70);
  });
  // Боковые линии сохраняют видимость переходов при нескольких рядах групп.
  prepNames.forEach((name,i) => {
    const x = 10 + (i % columns)*218;
    const y = 184 + Math.floor(i / columns)*90;
    const center = x+95;
    const pathIn = i < columns ? `M428 137 L${center} ${y}`
      : `M182 114 H4 V${y+5} H${center} V${y}`;
    const pathOut = Math.floor(i/columns) === prepRows-1
      ? `M${center} ${y+48} L428 ${q2Y}`
      : `M${center} ${y+48} V${y+60} H875 V${q2Y+23} H674`;
    route('Q1',name,pathIn,center,y-8);
    route(name,'Q2',pathOut,center,y+66);
  });
  route('Q2',filmPool,`M428 ${q2Y+46} V${filmY}`,475,q2Y+73);
  route(filmPool,'Q2',`M817 ${filmY+25} H922 V${q2Y+23} H674`,889,q2Y+54);
  route(filmPool,'Выход',`M428 ${filmBottom} V${exitY}`,480,exitY-16);

  sourceNames.forEach((name,i) =>
    box(name,10+218*i,8,190,46,name,'Каждые '+number(appliedConfig['t1'+(i+1)])+' ч'));
  box('Q1',182,91,492,46,'Q1 · Очередь инвентаризации (FIFO)','');
  prepNames.forEach((name,i) => {
    const title = i === appliedConfig.n11
      ? 'В1 + В2 (Q1 > '+appliedConfig.n12+')' : name+' · подготовка';
    box(name,10+(i%columns)*218,184+Math.floor(i/columns)*90,190,48,title,'Свободна');
  });
  box('Q2',182,q2Y,492,46,'Q2 · Очередь съёмок и исправлений (FIFO)','');
  caption(785,q2Y+8,'Недочёты '+number(appliedConfig.pr1)+'% → Q2','minor');
  svg('rect',{x:40,y:filmY,width:777,height:filmBottom-filmY,fill:'#eee',stroke:'#555'});
  caption(428,filmY+19,'Съёмочные группы · '+appliedConfig.n21+' · ускорение при Q2 > '+appliedConfig.n22,'name');
  for(let i=0;i<appliedConfig.n21;i++)
    box('С'+(i+1),46+(i%6)*128,filmY+28+Math.floor(i/6)*65,125,51,'С'+(i+1),'');
  box('Выход',225,exitY,406,46,'Выход · Готовый материал','');
  $('operation-times').textContent = 'Подготовка: '+number(appliedConfig.t2)
    +' ч. Съёмки: '+['t31','t32','t33','t34'].map(k=>number(appliedConfig[k])).join(' / ')
    +' ч. Ускоренные: '+number(appliedConfig.t4)+' ч. Исправление: '+number(appliedConfig.t5)+' ч.';
}
function showFlow(s) {
  const idsByRoute = new Map();
  for (const [id,from,to] of s.moves) {
    const pool = name => /^С\d+$/.test(name) ? filmPool : name;
    const key = pool(from)+'→'+pool(to);
    if (!idsByRoute.has(key)) idsByRoute.set(key,[]);
    idsByRoute.get(key).push('№'+id);
  }
  for (const [key,{group,ids}] of routes) {
    const jobs = idsByRoute.get(key) || [];
    group.classList.toggle('active',jobs.length>0);
    ids.textContent = jobs.length>2 ? jobs[0]+' +'+(jobs.length-1) : jobs.join(', ');
  }
  for (const [key,jobs] of [['Q1',s.q1],['Q2',s.q2]]) {
    captions.get(key).textContent = 'Ожидают: '+jobs.length+(jobs.length?' · первая '+jobs[0]:'');
    $(key.toLowerCase()).textContent = jobs.join(' → ') || 'пуста';
  }
  for(const [name,task,left] of [...s.prep,...s.film]) {
    const node = captions.get(name);
    if (!task) {node.textContent='Свободна'; continue;}
    const [job,operation] = task.split(' · ');
    const short = {'Подготовка':'подг.','Съёмка':'съёмка','Исправление':'испр.','Ускоренная съёмка':'ускор.'};
    node.textContent = job+' '+short[operation]+' · '+number(left)+' ч';
  }
  captions.get('Выход').textContent = 'Завершено: '+s.ready;
  $('current').textContent = number(s.time)+' ч · '+(s.moves.map(([id,from,to])=>'№'+id+' '+from+' → '+to).join(' / ') || 'Переходов на этом шаге нет.');
}
function pause() {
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
function buildForm() {
  const groups = new Map();
  for (const p of definitions) {
    if (!groups.has(p.group)) {
      const fieldset = element('fieldset','');
      fieldset.append(element('legend',p.group));
      $('parameter-fields').append(fieldset);
      groups.set(p.group,fieldset);
    }
    const field = element('div','','field');
    const label = element('label',p.label);
    label.htmlFor = 'param-'+p.key;
    const input = document.createElement('input');
    Object.assign(input,{type:'number',id:'param-'+p.key,name:p.key,
      min:String(p.min),max:String(p.max),step:String(p.step),required:true});
    const error = element('span','','field-error');
    error.id = 'error-'+p.key;
    input.setAttribute('aria-describedby',error.id);
    field.append(label,input,error);
    groups.get(p.group).append(field);
  }
}
function fillDefaults() {
  for (const p of definitions) $('param-'+p.key).value = p.initial;
  clearErrors();
  $('form-status').textContent = 'Поля заполнены. Нажмите «Применить и начать заново» для пересчёта.';
}
function clearErrors() {
  for (const p of definitions) {
    $('error-'+p.key).textContent='';
    $('param-'+p.key).removeAttribute('aria-invalid');
  }
}
function showErrors(errors) {
  for (const [key,message] of Object.entries(errors)) {
    $('error-'+key).textContent=message;
    $('param-'+key).setAttribute('aria-invalid','true');
  }
}
function setBusy(busy) {
  applying = busy;
  for (const input of $('parameter-form').querySelectorAll('input,button')) input.disabled=busy;
  for (const id of ['play','step','next','reset','seek','speed']) $(id).disabled=busy;
  if (!busy && frames.length) render();
}
async function applyParameters(event) {
  event.preventDefault();
  if (applying) return;
  clearErrors();
  const values = {}, errors = {};
  for (const p of definitions) {
    const input = $('param-'+p.key);
    values[p.key] = input.value;
    if (!input.validity.valid) errors[p.key]='От '+p.min+' до '+p.max+', шаг '+p.step;
  }
  if (Object.keys(errors).length) {
    showErrors(errors);
    $('form-status').textContent='Проверьте выделенные поля.';
    return;
  }
  await loadExperiment(values);
}
async function loadExperiment(values) {
  pause();
  setBusy(true);
  $('form-status').textContent='Расчёт…';
  try {
    const response = await fetch('/api/run?'+new URLSearchParams(values));
    if (!response.ok) {
      const error = await response.json();
      if (error.errors) showErrors(error.errors);
      throw Error('Не удалось применить параметры. Проверьте поля и повторите.');
    }
    const result = await response.json();
    frames = result.frames;
    appliedConfig = result.config;
    index = 0;
    $('seek').max = frames.length-1;
    $('download').href='/protocol.csv?'+new URLSearchParams(appliedConfig);
    buildDiagram();
    pause();
    $('form-status').textContent='Параметры применены. Модель готова к запуску с 0 ч.';
  } catch (error) {
    $('form-status').textContent = error.message || 'Ошибка расчёта. Повторите запрос.';
  } finally {
    setBusy(false);
  }
}
async function init() {
  // До загрузки первого результата управление недоступно.
  setBusy(true);
  const response = await fetch('/api/parameters');
  if (!response.ok) throw Error('Не удалось загрузить параметры.');
  definitions = await response.json();
  buildForm();
  fillDefaults();
  $('parameter-form').onsubmit = applyParameters;
  $('defaults').onclick = fillDefaults;
  $('next').onclick = () => {
    do { index++; } while (index < frames.length-1 && !frames[index].moves.length);
    pause(); render();
  };
  $('play').onclick = () => timer===null ? run() : pause();
  $('step').onclick = () => {index++; pause(); render();};
  $('reset').onclick = () => {index=0; pause(); render();};
  $('seek').oninput = () => {index=Number($('seek').value); pause(); render();};
  $('speed').onchange = () => {if(timer!==null) run();};
  await loadExperiment(Object.fromEntries(definitions.map(p=>[p.key,p.initial])));
}
init().catch(() => {
  $('form-status').textContent='Не удалось загрузить модель. Обновите страницу после запуска Java.';
});

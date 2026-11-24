const $ = id => document.getElementById(id);
let frames = [], index = 0, timer = null;
const number = n => n.toLocaleString('ru-RU', {maximumFractionDigits: 2});
function element(tag, text, cls) {
  const el = document.createElement(tag);
  el.textContent = text;
  if (cls) el.className = cls;
  return el;
}
const sourceNames = ['Ролики', 'Короткий метр', 'Средний метр', 'Полный метр'];
const prepNames = ['И1', 'И2', 'И3', 'В1 + В2'];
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
  const defs = svg('defs',{});
  for (const [id,fill] of [['arrow','#777'],['used','#133eae']]) {
    const marker = svg('marker',{id,viewBox:'0 0 10 10',refX:9,refY:5,
      markerWidth:7,markerHeight:7,orient:'auto-start-reverse'},defs);
    svg('path',{d:'M0 0 L10 5 L0 10 z',fill},marker);
  }
  sourceNames.forEach((name,i) => {
    const x = 105 + 218*i, port = 260 + 112*i;
    route(name,'Q1',`M${x} 54 L${port} 91`,(x+port)/2,70);
    route('Q1',prepNames[i],`M${port} 137 L${x} 184`,(x+port)/2,159);
    route(prepNames[i],'Q2',`M${x} 232 L${port} 273`,(x+port)/2,252);
  });
  route('Q2',filmPool,'M428 319 V368',468,346);
  route(filmPool,'Q2','M817 411 H897 V296 H674',868,326);
  route(filmPool,'Выход','M428 455 V495',475,482);
  sourceNames.forEach((name,i) => {
    box(name,10+218*i,8,190,46,name,'Каждые '+[10,12,14,20][i]+' ч');
    box(prepNames[i],10+218*i,184,190,48,
      i===3?'В1 + В2 (при Q1 > 12)':prepNames[i]+' · подготовка','Свободна');
  });
  box('Q1',182,91,492,46,'Q1 · Очередь инвентаризации (FIFO)','');
  box('Q2',182,273,492,46,'Q2 · Очередь съёмок и исправлений (FIFO)','');
  caption(796,284,'Недочёты → в хвост Q2','minor');
  svg('rect',{x:40,y:369,width:777,height:86,fill:'#eee',stroke:'#555'});
  caption(428,389,'Съёмочные группы · обычная / ускоренная съёмка или исправление','name');
  for(let i=0;i<6;i++) box('С'+(i+1),46+128*i,396,125,51,'С'+(i+1),'');
  box('Выход',225,496,406,46,'Выход · Готовый материал','');
}
function showFlow(s) {
  const idsByRoute = new Map();
  for (const [id,from,to] of s.moves) {
    const pool = name => /^С[1-6]$/.test(name) ? filmPool : name;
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
  $('clock').textContent = number(s.time) + ' / 720 ч';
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
  $('journal').replaceChildren(...(rows.length?rows:[element('span','Первое поступление — в 10 ч.')]));
  const done = index === frames.length-1;
  if(done) pause();
  $('play').disabled = $('step').disabled = $('next').disabled = done;
  if(done) $('play').textContent='Завершено';
}
function run() {
  clearInterval(timer);
  $('play').textContent='Пауза';
  timer = setInterval(() => {index++; render();}, 500/Number($('speed').value));
}
async function init() {
  const res = await fetch('/api/run');
  if (!res.ok) throw Error();
  frames = await res.json();
  buildDiagram();
  $('next').onclick = () => {
    do { index++; } while (index < frames.length-1 && !frames[index].moves.length);
    pause(); render();
  };
  $('play').onclick = () => timer===null ? run() : pause();
  $('step').onclick = () => {index++; pause(); render();};
  $('reset').onclick = () => {index=0; pause(); render();};
  $('seek').oninput = () => {index=Number($('seek').value); pause(); render();};
  $('speed').onchange = () => {if(timer!==null) run();};
  render();
}
init().catch(() => {$('journal').textContent='Не удалось загрузить расчёт. Обнови страницу после запуска Java.';});

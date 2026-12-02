import {$, number} from './dom.js';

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
export function buildDiagram(appliedConfig, stochastic) {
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
    box(name,10+218*i,8,190,46,name,stochastic ? 'Интервалы по Релею' : 'Каждые '+number(appliedConfig['t1'+(i+1)])+' ч'));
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
  const regularTimes = stochastic ? 'Подготовка: нормальное распределение. Обычные съёмки: логистическое.'
    : 'Подготовка: '+number(appliedConfig.t2)+' ч. Съёмки: '
      +['t31','t32','t33','t34'].map(k=>number(appliedConfig[k])).join(' / ')+' ч.';
  $('operation-times').textContent = regularTimes
    +' Ускоренные: '+number(appliedConfig.t4)+' ч. Исправление: '+number(appliedConfig.t5)+' ч.';
}
export function showFlow(s) {
  const idsByRoute = new Map();
  const shootingCrewNames = new Set(s.film.map(crew => crew.name));
  for (const {job:id,from,to} of s.moves) {
    const pool = name => shootingCrewNames.has(name) ? filmPool : name;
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
    captions.get(key).textContent = 'Ожидают: '+jobs.length+(jobs.length?' · первая '+jobDescription(jobs[0]):'');
    $(key.toLowerCase()).textContent = jobs.map(jobDescription).join(' → ') || 'пуста';
  }
  for (const {name,job,operation,remainingHours} of [...s.prep,...s.film]) {
    const node = captions.get(name);
    if (!job) {node.textContent='Свободна'; continue;}
    const short = {PREPARATION:'подг.',SHOOTING:'съёмка',REPAIR:'испр.',ACCELERATED_SHOOTING:'ускор.'};
    node.textContent = '№'+job.id+' '+short[operation]+' · '+number(remainingHours)+' ч';
  }
  captions.get('Выход').textContent = 'Завершено: '+s.ready;
  $('current').textContent = number(s.time)+' ч · '+(s.moves.map(({job:id,from,to})=>'№'+id+' '+from+' → '+to).join(' / ') || 'Переходов на этом шаге нет.');
}
function jobDescription(job) {
  return '№'+job.id+' · '+job.categoryLabel+(job.repair?' · исправление':'');
}

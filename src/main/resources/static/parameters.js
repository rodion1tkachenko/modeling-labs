import {$, element} from './dom.js';
import {pause, setBusy, installExperiment} from './playback.js';

let definitions = [], applying = false;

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
  applying = true;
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
    installExperiment(result);
    $('form-status').textContent='Параметры применены. Модель готова к запуску с 0 ч.';
  } catch (error) {
    $('form-status').textContent = error.message || 'Ошибка расчёта. Повторите запрос.';
  } finally {
    applying = false;
    setBusy(false);
  }
}
export async function initializeParameters() {
  setBusy(true);
  const response = await fetch('/api/parameters');
  if (!response.ok) throw Error('Не удалось загрузить параметры.');
  definitions = await response.json();
  buildForm();
  fillDefaults();
  $('parameter-form').onsubmit = applyParameters;
  $('defaults').onclick = fillDefaults;
  await loadExperiment(Object.fromEntries(definitions.map(p=>[p.key,p.initial])));
}

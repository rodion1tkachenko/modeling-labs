export const $ = id => document.getElementById(id);
export const number = n => n.toLocaleString('ru-RU', {maximumFractionDigits: 2});
export function element(tag, text, cls) {
  const el = document.createElement(tag);
  el.textContent = text;
  if (cls) el.className = cls;
  return el;
}

import {$} from './dom.js';
import {initializePlayback} from './playback.js';
import {initializeParameters} from './parameters.js';

initializePlayback();
initializeParameters().catch(() => {
  $('form-status').textContent='Не удалось загрузить модель. Обновите страницу после запуска Java.';
});

'use strict';

// The WebView receives only packaged resources. ParkActivity carries JSON in both directions.
const ParkMobile = (() => {
  const host = window.FXKAndroid;
  if (!host) return null;
  document.body.classList.add('android');

  const waiting = new Map();
  let serial = 0;
  window.parkReply = (id, value) => {
    const finish = waiting.get(id);
    if (!finish) return;
    try {
      const reply = JSON.parse(value);
      if (reply && typeof reply === 'object' && !Array.isArray(reply)) return finish(reply);
    } catch (_) { /* Invalid or interrupted response. */ }
    finish({error:'Не удалось прочитать ответ лаунчера.'});
  };

  function post(op, props = {}) {
    return new Promise(resolve => {
      const id = ++serial;
      const finish = result => {
        clearTimeout(timer);
        waiting.delete(id);
        resolve(result);
      };
      const failed = () => finish({error:'Лаунчер не отвечает. Закрой Парк и открой его ещё раз.'});
      const timer = setTimeout(failed, 12000);
      waiting.set(id, finish);
      try { host.post(id, JSON.stringify({op, ...props})); }
      catch (_) { failed(); }
    });
  }

  function modelControls(initial, configure, confirmAction, toast) {
    const $ = id => document.getElementById(id);
    const download = $('download-model'), pause = $('pause-model'), remove = $('remove-model');
    const progress = $('model-progress');
    let timer, active;

    function show(info) {
      const {model, supported, total, downloaded, downloading, checking, pausing} = info;
      const size = Math.ceil(total / 1048576);
      const amount = downloaded === total ? size : Math.floor(downloaded / 1048576);
      const percent = Math.floor(downloaded * 100 / total);
      configure(info);
      $('model-details').textContent = !supported ?
        'Для свободного диалога нужен Android 9 или новее и процессор ARM64. Справка и команды работают без модели.' : model ?
        `${model} отвечает на телефоне без интернета. После ответа модель выгружается из памяти.` :
        'Для свободного диалога скачай Qwen3 0.6B с Hugging Face. Оставь Парк открытым до конца загрузки. Справка и команды работают без модели.';
      $('engine').textContent = model ? model + ' · На устройстве' : downloading ?
        (checking ? 'Проверка Qwen3…' : `Загрузка Qwen3 · ${percent}%`) : 'Справка и команды';
      $('model-buttons').hidden = !supported && !downloaded;
      $('model-error').hidden = !info.problem;
      $('model-error').textContent = info.problem || '';
      $('model-transfer').hidden = !!model || (!downloaded && !downloading);
      const phase = pausing ? 'Остановка…' : checking ? 'Проверка SHA-256…' : downloading ? 'Загрузка' : 'На паузе';
      $('model-state').textContent = `${phase} · ${amount} из ${size} МиБ · ${percent}%`;
      progress.max = total;
      progress.value = downloaded;
      download.hidden = !supported || !!model || downloading;
      download.textContent = downloaded === total ? 'Проверить файл' : downloaded ? 'Продолжить' : `Скачать · ${size} МиБ`;
      pause.hidden = !downloading;
      pause.disabled = !!pausing;
      remove.hidden = downloading || !downloaded;
      if (downloading && !document.hidden) timer = setTimeout(refresh, 700);
    }

    async function run(op) {
      // A tap can arrive while a periodic status read is in flight. Ignore that older reply.
      if (active && (active.op !== 'model' || op === 'model')) return;
      const request = {op};
      active = request;
      clearTimeout(timer);
      if (op !== 'model') download.disabled = pause.disabled = remove.disabled = true;
      const result = await post(op);
      if (active !== request) return;
      active = null;
      download.disabled = pause.disabled = remove.disabled = false;
      if (result.error) {
        toast(result.error);
        if (op !== 'model') refresh();
      } else show(result);
    }
    function refresh() { return run('model'); }
    download.onclick = () => run('download');
    pause.onclick = () => run('pause');
    remove.onclick = async () => {
      if (await confirmAction('Удалить Qwen3?', 'Файл модели будет удалён с телефона. Диалог, справка и настройки игры сохранятся.', 'Удалить')) await run('remove');
    };
    document.addEventListener('visibilitychange', () => {
      if (document.hidden) clearTimeout(timer);
      else refresh();
    });
    if (initial) show(initial); else refresh();
    return refresh;
  }

  return {post, modelControls, leave: start => host.leave(start)};
})();

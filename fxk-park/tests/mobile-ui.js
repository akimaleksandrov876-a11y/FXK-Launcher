'use strict';

// Serve fxk-park/ on localhost. Exercise the real page with the same asynchronous interface as ParkActivity.
(async () => {
  const frame = document.getElementById('app');
  const result = document.getElementById('result');
  const delay = ms => new Promise(resolve => setTimeout(resolve, ms));
  const $ = id => frame.contentDocument.getElementById(id);
  const select = selector => frame.contentDocument.querySelector(selector);
  const tab = page => select(`.rail nav [data-page="${page}"]`).click();
  const say = text => {
    $('input').value = text;
    $('input').dispatchEvent(new Event('input'));
    $('send').click();
  };
  let checks = 0;
  function check(ok, name) {
    if (!ok) throw new Error(name);
    checks++;
  }
  async function expect(test, name) {
    for (let i=0; i<150 && !test(); i++) await delay(20);
    check(test(), name);
  }

  let inGame = false, history = [], exit, requested = [], errors = [];
  const total = 639446688;
  const model = {supported:true, total, downloaded:0, downloading:false, model:''};
  const defaults = {weather:false, 'weather.mode':'Дождь', 'weather.strength':100};
  const game = {connected:true, world:true, solo:true, fps:52, revision:'one', values:defaults,
    ranges:{'weather.strength':{min:0,max:100,step:1}}, choices:{'weather.mode':['Снегопад','Дождь']}};
  const info = () => ({platform:'android', inGame, game:'Fabric 1.21.4', modCount:2,
    modules:{fxkvisual:'FXKVisual-1.1.3.jar',fxkorbit:'fxkorbit-1.0.0.jar'}});
  function call(req) {
    requested.push(req.op);
    switch (req.op) {
      case 'init': return {...info(), modelInfo:model, history};
      case 'library': return info();
      case 'state': return inGame ? game : {connected:false};
      case 'remember': history = req.messages; return {};
      case 'apply':
        check(req.revision==='one' && req.changes['weather.strength']===60, 'typed change');
        return Object.assign(game, {values:{...defaults,...req.changes},canUndo:true,revision:'two'});
      case 'undo':
        check(req.revision==='two', 'undo revision');
        return Object.assign(game, {values:defaults,canUndo:false,revision:'three'});
      case 'download': return Object.assign(model,{downloading:true,checking:!!model.downloaded,downloaded:model.downloaded?total:total/2});
      case 'pause': return Object.assign(model,{downloading:false});
      case 'model':
        if (model.checking) Object.assign(model,{downloading:false,checking:false,model:'Qwen3 0.6B'});
        return model;
      case 'ask': return {id:'reply',done:false,text:'Думаю'};
      case 'progress': return {id:'reply',done:true,text:'Северный берег <b>🌙</b>'};
      case 'stop': return {id:'reply',done:true,cancelled:true};
      case 'remove': return Object.assign(model,{downloaded:0,model:''});
      default: throw new Error('Unexpected operation: '+req.op);
    }
  }
  window.host = {
    post(id,raw) {
      const req = JSON.parse(raw);
      try {
        const value = JSON.stringify(call(req));
        // Deliver state before init, and acknowledge history writes after the click that triggered them.
        setTimeout(()=>frame.contentWindow.parkReply(id,value), req.op==='init'||req.op==='remember'?14:1);
      } catch (err) { errors.push(err.message); throw err; }
    },
    leave(start) { exit = {start, count:history.length}; }
  };
  window.fail = text => errors.push(text);
  try {
    // Chromium's speculative loader needs an absolute base in an about:srcdoc frame.
    const page = await fetch('../web/index.html');
    const base = new URL('.', page.url).href;
    const html = (await page.text()).replace('<head>',`<head><base href="${base}"><script>
      window.FXKAndroid=parent.host;
      window.fetch=()=>{parent.fail('WebView network request');throw new Error()};
      window.onerror=message=>parent.fail(message);
      window.onunhandledrejection=e=>parent.fail(String(e.reason));
    </script>`);
    async function open() {
      exit = null;
      await new Promise(resolve => {frame.onload=resolve;frame.srcdoc=html;});
      await expect(()=>$('online').textContent!=='Подключение' && $('engine').textContent, 'initial reply');
    }
    await open();
    check(!$('park').hidden && !$('back').hidden && !$('online').textContent.includes('мир'), 'launcher chat');
    const separated = (left, right) => select(right).getBoundingClientRect().left - select(left).getBoundingClientRect().right >= 5;
    check(separated('.suggestion svg','.suggestion span') && separated('.dot','#online'), 'icon spacing');
    check($('chat').scrollWidth===$('chat').clientWidth && $('form').getBoundingClientRect().bottom<=320, 'landscape composer');
    await expect(()=>Array.from(frame.contentDocument.images).every(image=>image.naturalWidth), 'packaged artwork');
    frame.height=188;
    check($('form').getBoundingClientRect().bottom<=188 && $('chat').clientHeight>0, 'composer with keyboard');
    frame.height=320;
    say('Как сделать факел?');
    check($('thread').textContent.includes('четыре факела') && !requested.includes('ask'), 'offline recipe');
    check(separated('.message.park .mark','.message.park .contents'), 'reply spacing');
    say('Включи снег');
    check($('thread').textContent.includes('бокового меню игры') && !select('.proposal'), 'Android offline help');
    say('Придумай название для деревни');
    select('#thread article:last-child button').click();
    await expect(() => !$('settings').hidden && !$('model-buttons').hidden, 'model settings');
    check(!select('.native').getClientRects().length && !$('chooseLauncher').offsetWidth && !$('quit').offsetWidth, 'desktop controls hidden');
    await delay(20);
    $('download-model').click();
    await expect(()=>!$('pause-model').hidden && $('model-state').textContent.includes('50%'), 'download progress');
    $('pause-model').click();
    await expect(()=>$('download-model').textContent==='Продолжить' && !$('remove-model').hidden, 'pause');
    $('download-model').click();
    await expect(()=>$('model-state').textContent.includes('SHA-256'), 'resume and verify');
    await expect(()=>$('engine').textContent.includes('На устройстве'), 'completion polling');
    check(frame.contentWindow.parkBack() && !$('park').hidden && !exit, 'back to chat');
    say('Придумай название для деревни');
    await expect(()=>$('thread').textContent.includes('<b>🌙</b>'), 'mobile answer is plain text');
    check(!select('#thread b'), 'no markup from model');
    say('Предложи другое название'); $('send').click();
    await expect(()=>$('thread').textContent.includes('Генерация остановлена.'), 'stop answer');
    tab('settings'); await delay(20);
    $('remove-model').click();
    check($('confirm').open && !requested.includes('remove'), 'explicit removal');
    frame.contentWindow.parkBack(); await delay(25);
    check(!$('confirm').open && !$('settings').hidden && !requested.includes('remove'), 'dismiss removal');
    $('remove-model').click(); $('yes').click();
    await expect(()=>!$('download-model').hidden && $('remove-model').hidden, 'remove model');
    tab('library');
    check($('mods').children.length===4 && !$('install-box').offsetWidth && !$('open-folder').offsetWidth, 'Android library');
    tab('home'); $('play').click();
    await expect(()=>exit && exit.start && exit.count===10, 'start and pass transcript');

    inGame = true;
    await open();
    check($('thread').childElementCount===10 && !select('.proposal'), 'restored history');
    check($('online').textContent==='Одиночный мир' && $('play').textContent.includes('В игру'), 'game mode');
    say('Снег на 60%');
    check(select('.proposal .primary') && !requested.includes('apply'), 'preview only');
    select('.proposal .primary').click();
    await expect(()=>select('.proposal .text-link') && game.values.weather, 'apply');
    select('.proposal .text-link').click();
    await expect(()=>!game.values.weather && $('thread').textContent.includes('Правка отменена.'), 'undo');
    tab('effects');
    check($('value-weather.strength').value==='100' && $('value-weather.mode').value==='Дождь', 'effect controls');
    tab('park'); $('clear').click(); $('yes').click();
    await expect(()=>!$('thread').childElementCount && !history.length, 'clear');
    say('Где примерить крылья?');
    check($('thread').textContent.includes('«визуалы»'), 'touch hints');
    $('back').click();
    await expect(()=>exit && !exit.start && exit.count===2, 'save before leaving game');
    model.supported=false;
    await open(); tab('settings');
    check($('model-buttons').hidden && $('model-details').textContent.includes('Android 9'), 'no executable');
    frame.contentWindow.parkBack();
    check($('thread').textContent.includes('«визуалы»') && !$('park').hidden, 'chat on return');
    $('hints').click();
    await expect(()=>history.length===4 && history[2].text==='Что ты умеешь?', 'hints without model');
    frame.contentWindow.parkBack();
    await expect(()=>exit && !exit.start, 'system back');
    check(!errors.length, errors.join('; '));
    result.textContent='PASS '+checks;
  } catch (err) { result.textContent='FAIL '+err.message+' '+errors.join('; '); }
})();

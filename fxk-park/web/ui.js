'use strict';

(() => {
  const $ = id => document.getElementById(id);
  const all = selector => [...document.querySelectorAll(selector)];
  const own = (obj, key) => Object.prototype.hasOwnProperty.call(obj, key);
  const mobile = !!ParkMobile;
  const offline = mobile ? Park.mobileOffline : Park.offline;
  const pages = {home:'Главная',library:'Сборка',effects:'Эффекты',park:'Парк',settings:'Настройки'};
  const labels = {folder:'Открыть папку', play:'Играть', ...pages};
  const groups = {weather:'cloud',sky:'moon',particles:'star',cosmetics:'wings',hits:'spark',totem:'layers',
    glow:'sun',panorama:'moon',theme:'sliders',deep:'cube'};
  const recommendations = [
    ['moon','Включи полярную ночь'],['speed','Как повысить FPS?'],
    ['wings','Где примерить крылья?'],['cube','Как работает Skin Deep?']
  ];
  const [start, token] = location.hash.slice(1).split(':');
  let key = token;
  if (!mobile) try {
    if (key) sessionStorage.setItem('park', key);
    else key = sessionStorage.getItem('park');
    if (token) history.replaceState(null,'',location.pathname+'#'+start);
  } catch (_) { /* Some private browser sessions disable web storage. */ }
  let current = '', state = {connected:false}, profile = {}, log = [], model = '', pending = null;
  let saveChat = Promise.resolve(), leaving = false, starting = true, refreshModel;
  let inFlight = false, updating = false, sequence = 0, loading = false, painted = false, toastTimer;
  // Windows opened by ClickGUI and the launcher may be visible side by side.
  const channel = !mobile && typeof BroadcastChannel==='function' ? new BroadcastChannel('fxk-park') : null;
  const wait = ms => new Promise(resolve=>setTimeout(resolve,ms));

  // Older Android WebViews predate Element.replaceChildren().
  function replace(parent, ...children) {
    parent.textContent='';
    parent.append(...children);
  }
  function element(tag, cls, text) {
    const node = document.createElement(tag);
    if (cls) node.className = cls;
    if (text != null) node.textContent = String(text);
    return node;
  }
  function button(cls,label,fn,icon) {
    const b=element('button',cls);
    b.type='button'; if(icon) b.append(Art.icon(icon));
    b.append(element('span','',label)); b.addEventListener('click',fn);
    return b;
  }
  function toast(text) {
    $('toast').textContent=text; $('toast').hidden=false;
    clearTimeout(toastTimer);
    toastTimer=setTimeout(()=>$('toast').hidden=true,4200);
  }
  function confirmAction(title, body, label='Подтвердить') {
    const box=$('confirm');
    if (box.open) return false;
    $('title-dialog').textContent=title; $('body-dialog').textContent=body; $('yes').textContent=label;
    box.showModal(); $('no').focus();
    // A dialog's close event can arrive after it has been reopened. Resolve the original choice here.
    return new Promise(resolve=>{
      const choose=ok=>{box.close();resolve(ok);};
      $('yes').onclick=()=>choose(true);
      $('no').onclick=()=>choose(false);
      box.oncancel=e=>{e.preventDefault();choose(false);};
    });
  }
  async function api(op, props={}) {
    if (mobile) return ParkMobile.post(op,props);
    try {
      const res = await fetch('/api',{method:'POST',credentials:'omit',cache:'no-store',
        headers:{'Content-Type':'application/json','X-FXK-Park':key || ''},body:JSON.stringify({op,...props})});
      if (!res.ok) throw new Error();
      return await res.json();
    } catch (_) {
      return {error:'Связь с FXKlauncher прервана. Открой приложение заново.'};
    }
  }
  function windowTitle() {
    document.title='FXKlauncher · '+pages[current]+(profile.platform?' · '+$('online').textContent:'');
  }
  function go(page) {
    if (!own(pages,page)) page='home';
    if (page===current) return;
    current=page; $('heading').textContent=pages[page];
    windowTitle();
    for (const el of all('.page')) el.hidden=el.id!==page;
    for (const el of all('.rail nav [data-page]')) {
      if (el.dataset.page===page) el.setAttribute('aria-current','page'); else el.removeAttribute('aria-current');
    }
    $('clear').hidden=page!=='park';
    if (page==='home' && !painted) {Art.landscape($('valley'));painted=true;}
    if (page==='park') {
      if (log.length) bottom();
      if (!mobile && matchMedia('(pointer:fine)').matches) $('input').focus();
    }
    if (page==='effects') effects();
    if (page==='settings' && refreshModel) refreshModel();
    Art.resume();
  }

  async function leave(start) {
    if (leaving) return;
    if (updating) return toast('Подожди, пока применятся настройки.');
    leaving=true;
    if (pending) {
      stopAnswer(pending); pending.detached=true;
      log.push({role:'park',text:'Генерация остановлена.'}); remember();
    }
    // finish() hands the transcript to the other Activity, possibly in another process.
    await saveChat;
    ParkMobile.leave(start && !profile.inGame);
  }
  function back() {
    if ($('confirm').open) $('no').click();
    else if (current!=='park') go('park');
    else leave(false);
    return true;
  }

  function gameStatus(next, force=false) {
    const different=force || next.connected!==state.connected || next.revision!==state.revision || state.world!==next.world;
    state=next;
    $('fps').textContent=state.connected && state.world ? `${Math.max(0,state.fps)} FPS` : '';
    if (!different) return;
    document.body.classList.toggle('connected',!!state.connected);
    $('online').textContent=!state.connected?'Игра не подключена':!state.world?'Меню игры':state.solo?'Одиночный мир':'Игра подключена';
    windowTitle();
    for (const b of all('.undo')) b.disabled=!state.canUndo;
    for (const b of all('[data-revision]')) if(b.dataset.revision!==state.revision) {
      b.disabled=true; b.textContent='Настройки изменились';
    }
    labels.play=mobile && profile.inGame ? 'В игру' : state.connected ? 'Эффекты' : 'Играть';
    $('play').querySelector('span').textContent=labels.play;
    $('install').disabled=!!state.connected || !profile.canInstall || !profile.exists;
    installText();
    summary();
    if (current==='effects') effects();
  }
  async function refresh(force=false) {
    if (inFlight || updating) return;
    inFlight=true; const ticket=++sequence;
    try {
      const result=await api('state');
      if (ticket===sequence) gameStatus(result.values?result:{connected:false},force);
      if (result.error && force) toast(result.error);
    } finally {inFlight=false;}
  }
  async function change(plan) {
    if (updating) return 'Подожди, пока применятся настройки.';
    if (!state.connected) return offline;
    if (plan.revision!==state.revision) return 'Настройки изменились. Повтори запрос.';
    updating=true; sequence++;
    try {
      const result=await api(plan.undo?'undo':'apply',{revision:plan.revision,changes:plan.diff});
      gameStatus(result.values?result:{connected:false},true);
      return result.error || (!result.values ? 'Не удалось получить новое состояние игры.' : '');
    } finally {updating=false;}
  }
  function summary() {
    const list=$('summary'); replace(list);
    if (!state.connected) {
      list.append(element('p','','Запусти профиль с Orbit, чтобы управлять эффектами из чата.'),
        button('text-link','Проверить сборку',()=>go('library'),'layers'));
      return;
    }
    for (const id of ['weather','sky','panorama','particles','cosmetics','deep','theme']) {
      if (state.values[id]===undefined || (id==='panorama' && !state.values[id])) continue;
      const row=element('div','summary-row'), info=element('div');
      const v=state.values[id+'.mode'];
      const label=id==='deep'&&!state.solo?'Недоступно':state.values[id] && v ? Park.format(id+'.mode',v):Park.format(id,state.values[id]);
      info.append(element('small','',Park.names[id]),element('span',state.values[id]?'active-value':'',label));
      row.append(Art.icon(groups[id]),info); list.append(row);
    }
  }

  function control(id) {
    const value=state.values[id], range=state.ranges[id], choices=state.choices[id];
    const label=Park.names[id];
    const row=element('div','control');
    const title=element('label','',label); title.htmlFor='value-'+id; row.append(title);
    const update=async next=>{
      const edits={[id]:next};
      if (id==='panorama.mode' || id==='sky.mode') edits[id.split('.')[0]]=true;
      const plan=Park.plan(edits,state,undefined,mobile);
      if(!plan.diff) {toast(plan.text); effects();return;}
      const error=await change(plan);
      if (error) toast(error);
    };
    let input;
    if (typeof value==='boolean') {
      input=element('button','switch'); input.setAttribute('role','switch');input.setAttribute('aria-checked',String(value));
      input.disabled=id==='deep' && !state.solo;
      input.onclick=()=>update(!value); row.append(input);
    } else if (choices) {
      input=element('select');
      for (const v of choices) input.add(new Option(Park.format(id,v),v));
      input.value=value; input.onchange=()=>update(input.value); row.append(input);
    } else if (range) {
      const slider=element('div','slider'),out=element('output','',Park.format(id,value));
      input=element('input'); Object.assign(input,{type:'range',min:range.min,max:range.max,step:range.step,value});
      input.oninput=()=>out.textContent=Park.format(id,Number(input.value));
      input.onchange=()=>update(Number(input.value)); slider.append(input,out); row.append(slider);
    }
    input.id=title.htmlFor; input.setAttribute('aria-label',label);
    return row;
  }
  function effects() {
    const box=$('controls'), focus=document.activeElement.id;
    const scroll=$('effects').scrollTop;
    replace(box); box.classList.toggle('empty',!state.connected);
    if (!state.connected) {
      const panel=element('div','panel unavailable');
      panel.append(Art.icon('sliders'),element('h2','','Подключи игру'),element('p','',offline),
        button('primary','Моя сборка',()=>go('library'),'layers'),button('secondary','Обновить',()=>refresh(true),'refresh'));
      box.append(panel);return;
    }
    for(const id of Object.keys(groups)) {
      if (state.values[id]===undefined) continue;
      const section=element('article','panel control-group'), main=control(id);
      main.prepend(Art.icon(groups[id])); main.classList.add('control-head');section.append(main);
      for (const key of Object.keys(Park.names)) if (key.startsWith(id+'.') && state.values[key]!==undefined) section.append(control(key));
      if (id==='deep') section.append(element('p','',!state.solo ? Park.solo : mobile ?
        'Для возврата из формы нажми «Deep» → «Рой».' : 'Доступно в этом закрытом одиночном мире. Клавиша V возвращает из формы.'));
      if (id==='sky' && state.values.weather && state.values['weather.mode']==='Гроза') section.append(element('p','','Сейчас Weather показывает грозу. Выключи её, чтобы увидеть выбранное небо.'));
      box.append(section);
    }
    if (focus.startsWith('value-') && $(focus)) $(focus).focus({preventScroll:true});
    $('effects').scrollTop=scroll;
  }
  function installText() {
    if (mobile) return;
    $('install-note').textContent=profile.note || (state.connected?'Для установки модов закрой игру.':
      !profile.exists?'Сначала укажи существующую папку профиля в настройках.':
      profile.canInstall?'Старые версии перед заменой попадут в fxk-backups. Миры и настройки сохранятся.':
      ['fxkvisual','fxkorbit','fxkskins','fabric-api'].every(k=>profile.modules && profile.modules[k])?'Все четыре компонента найдены.':
      'Для установки запусти FXKlauncher из комплекта PC с папкой mods.');
  }
  function library(info) {
    if (info.error) {toast(info.error); return;}
    const changed=profile.game && info.game!==profile.game;
    profile={platform:profile.platform,...info};
    if (changed) {
      if (pending) {stopAnswer(pending);pending.detached=true;sending(null);}
      sequence++;gameStatus({connected:false},true);clearChat();
    }
    $('count').textContent=String(info.modCount || 0)+' JAR';
    if (mobile) {
      const target=info.inGame?'Вернуться в игру':'Вернуться в лаунчер';
      $('back').title=target; $('back').setAttribute('aria-label',target);
      $('mobile-mods').hidden=false;
      $('mobile-mods').textContent='Включить или отключить моды можно в разделе «Моды» лаунчера. FXKVisual загружается при первом нажатии «Играть».';
    }
    $('game-path').textContent=info.game || 'Папка не выбрана';
    $('launcher-path').textContent=info.launcher || 'Выбери приложение для запуска Minecraft';
    $('destination').textContent=info.game || '';
    replace($('mods'));replace($('files'));
    for(const [id,name] of Object.entries({fxkvisual:'FXKVisual',fxkorbit:'Orbit',fxkskins:'FXK Skins','fabric-api':'Fabric API'})) {
      const row=element('div','mod'), desc=element('div'),file=info.modules && info.modules[id];
      const missing=mobile?'Проверь раздел «Моды» лаунчера':info.plan && info.plan.length?'Проверь план установки':'Отсутствует в выбранной папке';
      desc.append(element('h3','',name),element('p','',file || missing));
      row.append(Art.icon(id==='fxkorbit'?'spark':id==='fxkskins'?'wings':'cube'),desc,element('small',file?'good':'',file?'В профиле':'Не найден'));
      $('mods').append(row);
    }
    for (const line of info.plan || []) $('files').append(element('div','',line));
    $('hero-caption').textContent='Fabric · FXKVisual 1.1.3' + (info.modules && info.modules.fxkorbit && info.modules.fxkskins?' · Orbit и FXK Skins':'');
    $('install').disabled=state.connected || !info.canInstall || !info.exists;
    installText();
  }
  async function program(op) {
    if (loading) return;
    if (mobile && op==='play' && (profile.inGame || !state.connected)) return leave(true);
    if (mobile && op!=='library' && op!=='play') return;
    if (op==='chooseGame' && pending) return toast('Дождись ответа или останови его перед сменой профиля.');
    if (op==='play') {
      if (state.connected) return go('effects');
      if (!profile.launcher) {go('settings');toast('Выбери приложение для запуска Minecraft.');return;}
      if (profile.canInstall && !profile.modules.fxkorbit) {go('library');toast('Проверь моды перед запуском.');return;}
    }
    if (op==='install' && !await confirmAction('Установить моды?',profile.game+'\n\n'+profile.plan.join('\n'),'Установить')) return;
    loading=true; document.body.classList.add('loading');
    try {
      const info=await api(op,op==='install'?{confirmation:profile.confirmation}:{});
      if (info.error) return toast(info.error);
      if (op==='play') toast('В открывшемся лаунчере выбери профиль Fabric 1.21.4.');
      else if (op!=='folder') {
        library(info);
        if (channel) channel.postMessage({type:'library',info});
        if (op==='install') toast('Готово. Моды установлены в выбранный профиль.');
        await refresh(true);
      }
    } finally {loading=false; document.body.classList.remove('loading');}
  }

  function bottom() {const c=$('chat'); c.scrollTop=c.scrollHeight;}
  function remember() {
    if (log.length>24) log=log.slice(-24);
    if (channel) channel.postMessage({type:'history',game:profile.game,log});
    const snapshot={game:profile.game,messages:log.slice()};
    saveChat=saveChat.then(()=>api('remember',snapshot));
  }
  function renderLog(messages) {
    log=(messages || []).filter(m=>['park','user'].includes(m.role) && typeof m.text==='string').slice(-24);
    replace($('thread'));
    for(const m of log) bubble(m.role,m.text,!!m.generated);
    greeting();
  }
  function greeting() {
    $('greeting').hidden=!!$('thread').childElementCount;
    $('clear').disabled=!$('thread').childElementCount || !!pending;
    Art.resume();
  }
  function clearChat() {
    if (pending) return;
    log=[]; replace($('thread')); remember();greeting();
  }
  function bubble(role,text,generated=false) {
    const row=element('article','message '+role), container=element('div','contents');
    const body=element('p','',text);
    if (role==='park') {
      const mark=element('div','mark');mark.append(Art.icon('spark'));row.append(mark);
      const name=element('strong','','Парк');
      if (generated) name.append(element('small','',model || 'Диалог'));
      container.append(name);
    }
    container.append(body);row.append(container);$('thread').append(row);
    while ($('thread').childElementCount>32) $('thread').firstChild.remove();
    greeting();bottom();return {container,body};
  }
  function note(role,text,generated=false) {
    log.push({role,text,generated});
    return bubble(role,text,generated);
  }
  function proposal(plan, container) {
    const card=element('div','proposal');
    for(const [k,v] of Object.entries(plan.diff || {})) {
      const line=element('div','diff');
      line.append(element('span','',Park.names[k]),element('small','',Park.format(k,plan.before[k])),
        Art.icon('arrow'),element('strong','',Park.format(k,v)));
      card.append(line);
    }
    const actions=element('div','buttons');
    const finish=text=>{log.push({role:'park',text}); remember();bottom();};
    const dismiss=()=>{replace(actions,element('small','','Оставлено без изменений.'));finish(actions.firstChild.textContent);};
    const accept=button('primary',plan.undo?'Вернуть настройки':'Применить',async()=>{
      accept.disabled=true; cancel.disabled=true;
      const error=await change(plan);
      replace(actions,element('span',error?'error':'good',error || (plan.undo?'Исходные настройки восстановлены.':'Готово. Изменения применены в игре.')));
      if (!error && !plan.undo && state.canUndo) {
        const id=state.revision;
        const undo=button('text-link','Отменить',async()=>{
          undo.disabled=true;const reason=await change({undo:true,revision:id});
          replace(actions,element('span',reason?'error':'good',reason || 'Правка отменена.'));
          finish(actions.firstChild.textContent);
        },'undo'); undo.dataset.revision=id; actions.append(undo);
      }
      finish(actions.firstChild.textContent);
    },'check');
    accept.dataset.revision=plan.revision;
    const cancel=button('secondary','Отмена',dismiss);
    actions.append(accept,cancel);card.append(actions);container.append(card);
  }
  function response(plan) {
    const {container}=note('park',plan.text);
    if (plan.diff) log[log.length-1].text+='\n'+Object.entries(plan.diff).map(([id,v])=>Park.names[id]+': '+Park.format(id,v)).join('\n');
    if(plan.action && own(labels,plan.action)) {
      const action=plan.action;
      container.append(button('secondary',labels[action],()=>own(pages,action)?go(action):program(action),'arrow'));
    }
    if(plan.diff || plan.undo) proposal(plan,container);
    bottom();remember();
  }
  function memory() {
    const pairs=[];
    for(let i=1;i<log.length;i++) if(log[i].generated && log[i-1].role==='user')
      pairs.push({question:log[i-1].text,answer:log[i].text});
    return pairs.slice(-2);
  }
  function sending(value) {
    pending=value;
    replace($('send'),Art.icon(value?'stop':'send'));
    $('send').setAttribute('aria-label',value?'Остановить ответ':'Отправить');
    $('send').disabled=!value && !$('input').value.trim();
    $('clear').disabled=!!value || !log.length;
  }
  function stopAnswer(task) {
    task.stop=true;
    if (task.id && !task.stopping) task.stopping=api('stop',{id:task.id});
  }
  async function chat(input) {
    if (!model) {
      response({text:'Для свободного диалога нужна локальная модель Qwen. Сейчас доступны справка по FXK Visual и управление эффектами.',action:'settings'});return;
    }
    const task={stop:false};sending(task);
    const {body}=bubble('park','Думаю…',true); body.classList.add('thinking');
    try {
      let result=await api('ask',{input,memory:memory()});
      if (!result.error && !result.done) {
        task.id=result.id;
        if (task.stop) stopAnswer(task);
      }
      while (!task.detached && !result.error && !result.done) {
        if (result.text) {
          const c=$('chat'), follow=c.scrollHeight-c.clientHeight-c.scrollTop<72;
          body.classList.remove('thinking');body.textContent=result.text;
          if (follow) bottom();
        }
        if (!task.stopping) await wait(275);
        if (task.detached) return;
        result=await (task.stopping || api('progress',{id:task.id}));
      }
      if (task.detached) return;
      body.classList.remove('thinking');
      body.textContent=result.error || (result.cancelled?'Генерация остановлена.':result.text || 'Модель не вернула ответ.');
      if (result.error && refreshModel) refreshModel();
      log.push({role:'park',text:body.textContent,generated:!result.error&&!result.cancelled});remember();bottom();
    } finally {if (pending===task) sending(null);}
  }
  async function send(text) {
    if (leaving || pending || !text.trim()) return;
    if (starting) return toast('Подожди, пока Парк загрузит диалог.');
    go('park'); text=text.trim().slice(0,640);
    $('input').value='';resizeInput();note('user',text);
    const plan=Park.respond(text,state,mobile);
    if (plan) response(plan); else await chat(text);
  }
  function resizeInput() {
    const field=$('input');
    field.rows=Math.min(5,field.value.split('\n').length);
    if (!pending) $('send').disabled=!field.value.trim();
  }
  function configure(info) {
    model=info.model || '';
    $('meet').querySelector('small').textContent=model?'Подберу эффекты, помогу с настройками или просто поболтаю.':'Помогу выбрать сцену и настроить эффекты.';
    $('greeting').querySelector('p').textContent=model?'Могу подобрать атмосферу для мира, объяснить настройки или помочь с идеей для постройки.':'Могу подобрать атмосферу, показать настройки и подсказать управление.';
    if (mobile) return;
    $('engine').textContent=model ? model+' · На устройстве':'Справка и команды';
    $('model-details').textContent=model?
      `${model} отвечает локально. Первый ответ может занять больше времени из-за проверки модели. Модель выгружается после ответа.`:
      'Свободный диалог требует папку Park с Qwen3 и llama-cpu.zip рядом с FXKlauncher. На Windows x64 запусти лаунчер из полного комплекта PC один раз. Справка и команды работают и без модели.';
  }
  function connectUI() {
    Art.init();$('motion').setAttribute('aria-checked',String(Art.motion()));
    for (const button of all('[data-page]')) button.onclick=()=>go(button.dataset.page);
    for (const b of all('.undo')) b.onclick=async()=>{
      if (!state.canUndo) return;
      const reason=await change({undo:true,revision:state.revision});toast(reason || 'Последняя правка отменена.');
    };
    $('motion').onclick=()=>{Art.setMotion(!Art.motion());$('motion').setAttribute('aria-checked',String(Art.motion()));};
    for (const preset of Park.examples) {
      const tile=button('tile','',()=>send(preset.query));
      const img=element('img');img.src=preset.img+'.jpg';img.alt='';
      const name=element('span','',preset.title);name.append(element('small','',preset.caption));
      replace(tile,img,name,Art.icon('arrow')); $('presets').append(tile);
    }
    for (const [icon,text] of recommendations) $('suggestions').append(button('suggestion',text,()=>send(text),icon));
    for (const [icon,text] of [['snow','Снег на 60%'],['moon','Северное сияние'],['speed','Повысь FPS'],['clock','Что включено?']])
      $('quick').append(button('quick',text,()=>send(text),icon));
    for (const id of ['play','install','chooseGame','chooseLauncher']) $(id).onclick=()=>program(id);
    $('open-folder').onclick=()=>program('folder');$('refresh').onclick=()=>program('library');
    if (mobile) {
      $('back').hidden=false;
      $('back').onclick=()=>leave(false);
      window.parkBack=back;
      addEventListener('resize',()=>{if (current==='park' && document.activeElement===$('input')) bottom();});
    }
    $('clear').onclick=async()=>{if (!pending && await confirmAction('Очистить диалог?','Сообщения этого сеанса будут удалены. Настройки в игре сохранятся.','Очистить'))clearChat();};
    $('quit').onclick=async()=>{
      if (!await confirmAction('Завершить сеанс?','Все окна Парка этого профиля отключатся. Minecraft продолжит работу.','Завершить'))return;
      await api('quit');window.close();replace(document.body,element('p','ended','Сеанс завершён. Можно закрыть окно.'));
    };
    $('hints').onclick=()=>send('Что ты умеешь?');
    $('input').oninput=resizeInput;
    $('form').onsubmit=e=>{e.preventDefault();if(pending) stopAnswer(pending);else send($('input').value);};
    $('input').onkeydown=e=>{
      if (e.key==='Enter' && !e.shiftKey && !e.isComposing && matchMedia('(pointer:fine)').matches) {
        e.preventDefault(); if (!pending) send(e.target.value);
      }
    };
    addEventListener('keydown',e=>{
      if ($('confirm').open) return;
      if (e.ctrlKey && e.key.toLowerCase()==='p') {e.preventDefault();go('park');}
      if (e.key==='Escape' && e.target.tagName!=='SELECT') mobile ? back() : go('home');
    });
    document.addEventListener('visibilitychange',()=>{if (!document.hidden)refresh();});
    resizeInput();
  }
  async function startUI() {
    connectUI();go(mobile?'park':start);
    const initial=api('init'), connection=api('state');
    const info=await initial;
    if (mobile) refreshModel=ParkMobile.modelControls(info.modelInfo,configure,confirmAction,toast);
    if(info.error) {toast(info.error);configure({});}
    else {
      library(info);if (!mobile) configure(info);
      renderLog(info.history);
    }
    starting=false;
    if (channel) channel.onmessage=({data})=>{
      if (data.type==='history' && data.game===profile.game && !pending) renderLog(data.log);
      if (data.type==='library') {library(data.info);refresh(true);}
    };
    const status=await connection;
    greeting();gameStatus(status.values?status:{connected:false},true);
    setInterval(()=>{if (!document.hidden)refresh();},2600);
    if (!mobile) setInterval(()=>{if(document.hidden)api('ping');},30000);
  }
  startUI().catch(()=>toast(mobile?'Не удалось открыть интерфейс. Обнови Android System WebView.':'Ошибка интерфейса. Перезапусти FXKlauncher.'));
})();

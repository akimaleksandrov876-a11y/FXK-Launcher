'use strict';

// Browser fixture mirrors a new private world; all mutations must be explicit, validated previews.
(() => {
  const range = (min=0,max=100,step=1)=>({min,max,step});
  const state = {connected:true,solo:true,world:true,fps:50,revision:'original',values:{
    sky:false,'sky.mode':'Automatic','sky.quality':'Баланс','sky.brightness':100,'sky.meteor':true,
    weather:false,'weather.mode':'Дождь','weather.puddles':true,'weather.reflections':true,'weather.wind':80,
    'weather.tracks':true,'weather.strength':100,'weather.haze':80,'weather.volume':65,
    particles:false,'particles.density':70,'particles.mode':'Листья','particles.size':1,
    deep:false,glow:false,'glow.width':0.06,totem:false,'totem.mode':'Random',hits:false,'hits.mode':'Черепки','hits.count':10,
    panorama:false,'panorama.mode':'Aurora',theme:'Amethyst',cosmetics:false,'cosmetics.mode':'Мои настройки','cosmetics.size':100
  }, choices:{
    'weather.mode':['Дождь','Гроза','Метель','Снегопад','Осень','Хэллоуин'], 'panorama.mode':['Aurora','Cyan Aurora'],
    'sky.quality':['Баланс','Экономия','Высокое'],'sky.mode':['Automatic','Aurora','Sakura','Starry Night','Clear Sky'],
    'particles.mode':['Листья','Светлячки','Снежинки','Звёзды','Сакура','Пыльца'],
    'cosmetics.mode':['Мои настройки','Лунная моль','Жар-птица','Сияние','Затмение','Сакура'],
    'totem.mode':['Random','Gyro Rings'],'hits.mode':['Черепки','Sakura'],theme:['Amethyst','Frost','Nord','Liquid Glass']
  }, ranges:{
    'weather.strength':range(),'weather.wind':range(),'weather.volume':range(),'weather.haze':range(),
    'particles.density':range(10,180,5),'particles.size':range(.5,2.5,.05),'glow.width':range(.02,.14,.01),
    'sky.brightness':range(40,145),'cosmetics.size':range(50,150),'hits.count':range(1,48)
  }};
  const before = JSON.stringify(state);
  let count=0; const failures=[];
  function check(condition,key,actual) {
    count++;
    if (!condition) failures.push(key+': '+JSON.stringify(actual));
  }
  function expect(message,edits,initial={}) {
    const plan=Park.respond(message,{...state,values:{...state.values,...initial}});
    check(plan?.diff && plan.revision===state.revision && Object.keys(plan.diff).length===Object.keys(edits).length &&
         Object.entries(edits).every(([k,v])=>plan.diff[k]===v),message,plan?.diff || plan?.text);
  }
  expect('Примерь Лунную моль со снегопадом на 60%',{weather:true,'weather.mode':'Снегопад','weather.strength':60,cosmetics:true,'cosmetics.mode':'Лунная моль'});
  expect('Включи листопад',{weather:true,'weather.mode':'Осень'});
  expect('Парк, включи время сакуры!',{sky:true,'sky.mode':'Sakura',particles:true,'particles.mode':'Сакура','particles.density':65});
  expect('Включи полярную ночь',{sky:true,'sky.mode':'Aurora',particles:true,'particles.mode':'Светлячки','particles.density':65,weather:false,panorama:false},{weather:true,panorama:true});
  expect('Включи северное сияние и светлячков',{sky:true,'sky.mode':'Aurora',particles:true,'particles.mode':'Светлячки'});
  expect('Включи дождь без луж',{weather:true,'weather.puddles':false});
  expect('Включи метель на 50 и выключи метеоры',{weather:true,'weather.mode':'Метель','weather.strength':50,'sky.meteor':false});
  expect('Выключи снег, а затем включи свечение',{weather:false,glow:true},{weather:true});
  expect('Отключи грозу и включи Скин Дип',{weather:false,deep:true},{weather:true});
  expect('Выключи следы на снегу',{'weather.tracks':false});
  expect('Громкость дождя 23%',{'weather.volume':23});
  expect('Яркость неба 84%',{'sky.brightness':84});
  expect('Установи тему Frost',{theme:'Frost'});
  expect('Тема жидкое стекло',{theme:'Liquid Glass'});
  expect('Поставь плотность частиц 48',{'particles.density':50});
  expect('Поставь размер частиц 1,35',{'particles.size':1.35});
  expect('Толщина ореола 0.08',{'glow.width':.08});
  expect('Повысь FPS',{'sky.quality':'Экономия','sky.meteor':false,'particles.density':35,'weather.reflections':false});
  expect('Включи панораму Cyan Aurora',{panorama:true,'panorama.mode':'Cyan Aurora',sky:false},{sky:true});
  expect('Поставь кольца для тотема',{totem:true,'totem.mode':'Gyro Rings'});
  expect('Включи Skin Deep',{deep:true});
  for(const text of ['Привет','Как работает Skin Deep?','Не включай дождь','Пожалуйста, не меняй погоду',
      'Почему идет снег?','Мне нравится снег','Дождь сегодня будет?','Сколько FPS?','Что такое северное сияние?',
      'Что построить у воды?','Установи снег на -25%','Плотность частиц 999','Телепортируй меня к другу','Поставь тему Другая'])
    check(!Park.respond(text,state)?.diff,text);
  check(Park.respond('Отмени',{...state,canUndo:true})?.undo,'undo');
  check(Park.respond('Включи грозу',{connected:false})?.text===Park.offline,'offline');
  check(Park.respond('Включи Skin Deep',{...state,solo:false})?.text===Park.solo,'LAN');
  check(Park.respond('Что построить рядом с озером?',state)===null,'free chat');
  check(Park.respond('Как в Minecraft сделать факел?',state)?.text.includes('четыре факела'),'torch recipe');
  check(Park.respond('Как сделать свой меч в Студии?',state)?.text.includes('FXK Skins'),'sword painting');
  const phone = message => Park.respond(message,{connected:false},true);
  check(phone('Включи снег').text===Park.mobileOffline,'mobile offline');
  check(phone('Как работает Skin Deep?').text.includes('«Рой»'),'touch controls');
  check(phone('Где примерить крылья?').text.includes('«визуалы»'),'touch cosmetics');
  check(phone('Как сменить тему?').text.includes('внизу слева'),'touch theme');
  for (const q of ['Где примерить крылья?', 'Как нарисовать меч?', 'Где избранное?', 'Как работает погода?'])
    check(!/Shift|Ctrl|Esc|F[359]/.test(phone(q).text),q);
  check(phone('Покажи папку профиля').action==='library','Android profile');
  check(phone('Как скачать модель?').action==='settings','mobile model');
  check(phone('Запусти игру').action==='play','Android play');
  check(Park.respond('Открой папку игры',state).action==='folder','desktop folder');
  check(JSON.stringify(state)===before,'no mutation');
  document.getElementById('result').textContent=failures.length?'FAIL\n'+failures.join('\n'):'PASS '+count;
})();

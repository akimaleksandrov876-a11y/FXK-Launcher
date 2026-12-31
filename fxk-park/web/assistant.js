'use strict';

// The language model may produce text only. This module maps the player's own request to a reviewable diff.
const Park = (() => {
  const names = {
    weather:'Погода', 'weather.mode':'Осадки и сезон', 'weather.strength':'Сила осадков', 'weather.haze':'Дымка',
    'weather.wind':'Ветер', 'weather.volume':'Громкость погоды', 'weather.puddles':'Лужи',
    'weather.reflections':'Отражения', 'weather.tracks':'Следы на снегу',
    sky:'Небо', 'sky.mode':'Вид неба', 'sky.quality':'Качество неба', 'sky.brightness':'Яркость неба', 'sky.meteor':'Метеоры',
    particles:'Частицы', 'particles.mode':'Тип частиц', 'particles.density':'Плотность частиц', 'particles.size':'Размер частиц',
    hits:'Попадания', 'hits.mode':'Эффект удара', 'hits.count':'Частиц при ударе',
    cosmetics:'Косметика', 'cosmetics.mode':'Комплект', 'cosmetics.size':'Размах крыльев',
    glow:'Свечение предметов', 'glow.width':'Толщина ореола', totem:'Тотем', 'totem.mode':'Анимация тотема',
    panorama:'Панорама', 'panorama.mode':'Вид панорамы', theme:'Тема ClickGUI', deep:'Skin Deep'
  };
  const labels = {
    'Automatic':'Автоматически', 'Clear Sky':'Ясное небо', 'Starry Night':'Звёздная ночь', 'Aurora':'Северное сияние',
    'Thunderstorm':'Гроза', 'Sakura':'Сакура', 'Crimson Eclipse':'Багровое затмение', 'Void Nebula':'Туманность',
    'Sphere Shockwave':'Ударная волна', 'Helix Tornado':'Спираль', 'Gyro Rings':'Кольца', 'Icosahedron Burst':'Вспышка икосаэдра',
    'Pillar Nova':'Столп света', 'Random':'Случайно'
  };
  const themes = ['Amethyst','Midnight','Cyberpunk','Emerald','Crimson','Sunset','Nord','Sakura','Ocean','Golden','Matrix','Frost','Liquid Glass','Monochrome'];
  const examples = [
    {title:'Полярная ночь', img:'night', caption:'Сияние и светлячки', query:'Включи полярную ночь'},
    {title:'Лунная моль', img:'snow', caption:'Крылья и снегопад', query:'Примерь Лунную моль со снегопадом'},
    {title:'Листопад', img:'autumn', caption:'Осенний лес', query:'Включи листопад'},
    {title:'Время сакуры', img:'sakura', caption:'Розовое небо и лепестки', query:'Включи время сакуры'}
  ];
  const solo = 'Skin Deep работает только в закрытом одиночном мире. На сервере, в Realms и после «Открыть для сети» он недоступен. После возвращения в одиночную игру включи его заново.';
  const deepHelp = solo + '\n\nПо умолчанию V включает рой и возвращает из формы. F5 показывает персонажа со стороны. Присядь, чтобы стать кубом. G — слизень, B — блок из руки или вода из ведра. Нажми ПКМ по мобу, чтобы принять его облик. На воде появляется лодка.\n\nНа земле наведи прицел на безопасное место и нажми J. Повторное J переносит на расстояние до 50 блоков, ЛКМ отменяет выбор.';
  const mobileDeep = solo + '\n\nНа стандартной раскладке открой «Deep». «Рой» включает рой и возвращает из формы. «Слизень» и «Блок» меняют облик. Для вида со стороны нажми «3rd».\n\nДля переноса встань на землю, наведи прицел на безопасное место и дважды нажми «Перенос». Дальность — до 50 блоков. Отменить выбор можно кнопкой «лкм».';
  // Frequent first-night questions have exact recipes. Avoid waiting for a guess from a small CPU model.
  const recipes = [
    [/факел душ/, 'Поставь в столбик уголь, палку и песок душ или почву душ, сверху вниз. Получишь четыре факела душ.'],
    [/редстоун.*факел|красн.*факел/, 'Положи красную пыль прямо над палкой. Получится красный факел.'],
    [/факел/, 'Положи уголь или древесный уголь над палкой в сетке крафта. Получишь четыре факела. Это можно сделать прямо в инвентаре.'],
    [/древесн.*угол/, 'Переплавь бревно в печи: поставь его в верхнюю ячейку, топливо в нижнюю. Для начала подойдут доски.'],
    [/верстак/, 'Из бревна сделай четыре доски. Положи по одной в каждую ячейку сетки 2×2 в инвентаре.'],
    [/кроват/, 'На верстаке выложи в ряд три блока шерсти одного цвета. Под ними положи три доски.'],
    [/сундук/, 'Заполни восемь крайних ячеек верстака досками. Оставь центр пустым.'],
    [/обычн.*печ|сделать печь|скрафтить печь|крафт печи/, 'Выложи восемь блоков булыжника по краям верстака. Центральная ячейка остаётся пустой.'],
    [/деревянн.*кирк|каменн.*кирк|железн.*кирк|алмазн.*кирк/, 'Заполни верхний ряд верстака тремя досками, тремя блоками булыжника, тремя железными слитками или тремя алмазами. В две ячейки под серединой положи по палке.'],
    [/деревянн.*меч|каменн.*меч|железн.*меч|алмазн.*меч/, 'В одном столбце верстака поставь снизу палку, над ней два одинаковых материала. Для деревянного меча возьми доски, для каменного — булыжник, для железного — слитки железа, для алмазного — алмазы.']
  ];
  const tips = [
    [/скин|скинов|skins|талисман|меч|текстур|пиксел/, mobile =>
      (mobile ? 'Нажми «визуалы» и открой карточку FXK Skins.' : 'Открой ClickGUI правым Shift и нажми его ещё раз.') +
      ' В FXK Skins выбери категорию и карточку. Можно назначить вид всей категории или отдельному предмету и добавить вариант в избранное. В «Студии» есть карандаш, пипетка, симметрия, заливка и отмена. Свои рисунки сохраняются в config/fxkskins/custom.'],
    [/космет|крыл|плащ|корон|спутник|примероч|моль|жар птиц/, mobile =>
      `В мире открой ${mobile ? '«визуалы»' : 'правый Shift'} → Cosmetics → Примерочная. Вращай камеру перетаскиванием, подбери крылья, корону, плащ и спутника. «Применить» сохранит образ, ${mobile ? 'кнопка «Назад»' : 'Esc'} вернёт прежний. Комплекты Orbit видны локально. Чтобы увидеть себя, нажми ${mobile ? '«3rd»' : 'F5'}.`],
    [/погод|дожд|снег|осадк|гроз|метел|отраж|осен|хэллоуин/, mobile =>
      (mobile ? '«визуалы»' : 'Правый Shift') + ' → Weather. Выбери дождь, грозу, снегопад, метель, осень или Хэллоуин. Отражения зависят от луж и видны во время дождя или грозы. Следы появляются на снегу. Погода меняется у тебя на экране, время и погода сервера сохраняются.'],
    [/неб|звезд|северн|сияни|метеор|панорам/, 'В World Tweaks выбери вид и яркость неба. «Экономия» снижает нагрузку от сияния, звёзды остаются чёткими. Custom Sky и World Tweaks по очереди управляют небом. Если активна гроза Weather, сначала выключи её.'],
    [/частиц|светля|пыльц|лепест/, 'В Future есть листья, снежинки, сакура, светлячки, звёзды и пыльца. Плотность — от 10 до 180. Для экономии ресурсов начни с 35. В Hit Particles отдельно настраиваются эффекты ударов.'],
    [/тотем|кольц/, 'Открой Totem Pop Animation, выбери одну из шести анимаций или случайный режим. В мире нажми предпросмотр, чтобы посмотреть эффект без расхода тотема.'],
    [/левит|свечен|ореол/, 'Модуль Glow добавляет свечение предмету в руке. Цвет и толщину ореола можно подобрать в ClickGUI.'],
    [/орбит|избран|clickgui|кликгуи|меню|бинд|клавиш|модул|тема|тему|парк в игре/, mobile => mobile ?
      'Нажми «визуалы» на экране игры. В ClickGUI есть поиск, «Базовые» и «Парк». Отметь любимые модули звёздочкой и нажми «Орбита». Тема меняется внизу слева. Парк также можно открыть из бокового меню игры.' :
      'Правый Shift открывает ClickGUI. Ctrl+F — поиск, F9 — базовые модули, Ctrl+P — Парк. Добавь модули в избранное звёздочкой, затем нажми пробел. Тема интерфейса меняется внизу слева.'],
    [/сборк|установ|fabric|фабрик|профил|лаунчер|запуст/, mobile => mobile ?
      'На главной странице FXK Launcher нажми «Играть». Для первого запуска нужны интернет и место для загрузки Minecraft и FXKVisual. На раскладке игры кнопка «визуалы» открывает ClickGUI.' :
      'Выбери папку профиля Minecraft Java 1.21.4 с Fabric и Java 21 в настройках FXKlauncher. В разделе «Сборка» проверь состав модов. Для объединённого FXKVisual с Orbit отдельный Orbit не нужен.']
  ];
  const starter = 'Умею подобрать сцену, настроить эффекты и подсказать управление. Например: «Включи снег на 60%», «Смени тему на Frost», «Как сделать свой меч?» или «Повысь FPS». В чате каждое изменение можно проверить и подтвердить.';
  const offline = 'Пока нет связи с Orbit. Запусти Minecraft 1.21.4 с FXKVisual и Orbit. Если игра уже запущена, проверь папку профиля. После подключения повтори запрос.';
  const mobileOffline = 'Пока нет связи с Orbit. Нажми «Играть» в лаунчере, дождись загрузки FXKVisual и открой «Парк» из бокового меню игры. Если игра уже запущена, проверь, что FXKVisual и Orbit включены в разделе «Моды».';
  const own = (o,k) => Object.prototype.hasOwnProperty.call(o,k);
  function format(key,value) {
    if (typeof value === 'boolean') return value ? 'Вкл.' : 'Выкл.';
    if (typeof value === 'number') {
      const percent = /strength|haze|wind|volume|brightness|cosmetics\.size/.test(key);
      return Number(value.toFixed(3)).toLocaleString('ru-RU') + (percent ? '%' : '');
    }
    return key !== 'theme' && own(labels, value) ? labels[value] : String(value == null ? '—' : value);
  }
  function plan(changes, state, title='Проверь изменения перед применением.', mobile=false) {
    if (!state.connected) return {text:mobile ? mobileOffline : offline, action:'library'};
    if ('deep' in changes && !state.solo) return {text:solo};
    const current = state.values;
    if (changes.sky === true) changes.panorama = false;
    else if (changes.panorama === true) changes.sky = false;
    const diff = {};
    for (let [key, value] of Object.entries(changes)) {
      if (!own(names,key) || !own(current,key)) return {text:'Эта настройка недоступна в подключённой версии Orbit.'};
      const range = state.ranges[key];
      if (range) {
        if (!Number.isFinite(value) || value < range.min || value > range.max)
          return {text:`${names[key]}: выбери значение от ${format(key,range.min)} до ${format(key,range.max)}.`};
        value = +Math.min(range.max,range.min+Math.round((value-range.min)/range.step)*range.step).toFixed(4);
      } else if (state.choices[key] ? !state.choices[key].includes(value) : typeof value !== 'boolean') {
        return {text:`Проверь параметр «${names[key]}» в разделе эффектов.`,action:'effects'};
      }
      if (current[key] !== value) diff[key] = value;
    }
    if (!Object.keys(diff).length) return {text:'Всё уже настроено именно так.',unchanged:true};
    return {text:title, diff, before:current, revision:state.revision};
  }
  function status(s, mobile) {
    if (!s.connected) return mobile ? mobileOffline : offline;
    const active = Object.keys(names).filter(k=>s.values[k]===true && !k.includes('.')).map(k=>{
      const mode = k+'.mode';
      return names[k] + (s.values[mode] ? ' — ' + format(mode,s.values[mode]) : '');
    });
    return (s.world ? (s.solo?'Закрытый одиночный мир':'Сетевая игра или нет доступа к Skin Deep') : 'Главное меню') +
      ` · ${s.fps} FPS. Тема: ${s.values.theme}.\n` + (active.length ? 'Активные эффекты:\n' + active.join('\n') : 'Все доступные мне эффекты выключены.');
  }
  const first = (q,items) => (items.find(([pattern])=>pattern.test(q)) || [])[1];
  const command = /^(?:включ|выключ|отключ|вруби|выруби|покажи|убери|добав|постав|смени|поменя|установ|задай|выбери|замени|измени|выстав|сделай|вкл |выкл |примерь|надень|активир|деактивир|запуст|скрой|без |хочу |давай |подбери|верни|настрой )/;
  function respond(input, s, mobile=false) {
    let q = input.toLowerCase().replace(/ё/g,'е').replace(/(\d),(?=\d)/g,'$1.')
      .replace(/[«»"'!?;:/–—]|\.(?!\d)|-(?!\d)/g,' ').replace(/\s+/g,' ').trim();
    q = q.replace(/\s*,\s*/g,' ');
    q = q.replace(/^(?:эй )?(?:парк |park )?(?:пожалуйста )?/, '');
    const deep = /skin ?deep|скин ?дип|\bvoxel\b|(?:^| )ро(?:й|я|ем)(?: |$)|облик моба|слизн|слизень|перенос|превра[тщ]/.test(q);
    const question = /^(как|зачем|что за|что такое|когда|почему|покажи как|помоги|расскажи|где|объясни|можно ли|какие|какой|подскажи|знаешь|научи) /.test(q)
      || (!command.test(q) && (input.includes('?') || / ли /.test(q)));
    const apply = (diff, title) => plan(diff,s,title,mobile);
    if (/^(отмена|отмени|верни как было|назад|undo)( |$)/.test(q)) return s.connected && s.canUndo ? {text:'Вернуть предыдущие значения?',undo:true,revision:s.revision} : {text:'Сейчас нет изменений для отмены.'};
    if (/^(статус|что включено|какие (модули|эффекты) (включены|активны)|какой (у меня )?(фпс|fps)|сколько (фпс|fps)|мои настройки|покажи (фпс|fps|настройки))/.test(q)) return {text:status(s,mobile)};
    if (/^(привет|здравствуй|хай|даров|доброе утро|добрый вечер|здарова|hello)( парк)?$/.test(q)) return {text:'Привет! Я Парк. '+starter};
    if (/^(что (ты )?(умеешь|можешь)|помощь|help|команды|кто ты|парк)$/.test(q)) return {text:starter};
    if (/^(спасибо|благодарю|спс)( большое)?$/.test(q)) return {text:'Пожалуйста! Если захочешь вернуть предыдущие настройки, напиши «Отмени».'};
    if (/(?:^| )не (?:включ|выключ|отключ|меняй|трогай|применяй|надо|нужно|хочу|делай|ставь|добавляй)/.test(q)) return {text:'Оставляю всё как есть.'};
    if (/крафт|рецепт|как .*сделать|как сделать|как .*создать|как создать/.test(q) && !/скин|текстур|студи|рисова|свечение|модул/.test(q)) {
      const recipe=first(q,recipes);
      if (recipe) return {text:recipe};
    }
    if (deep && (question || !/включ|выключ|запуст|активир|отключ|выруби|вруби/.test(q))) return {text:mobile ? mobileDeep : deepHelp};
    if (mobile && /qwen|модель парка|скачать модель|свободн.*диалог|настройки парка/.test(q))
      return {text:'В настройках Парка можно скачать Qwen3, продолжить загрузку или удалить файл. Модель отвечает на телефоне. Справка и команды доступны без неё.',action:'settings'};
    if (/(тормозит|лагает|подвиса|слабый пк|низкая производительность|оптимизируй|(?:подня|повыс|повысь|улучш|увелич|мало|больше|низк|просад|пада|упал).*?(фпс|fps)|(?:фпс|fps).*?(пада|низк|просед))/.test(q)) {
      if (!s.connected) return {text:'Начни с «Экономии» в World Tweaks и плотности 35 в Future. Отключи отражения в лужах и метеоры. В игре снизь дальность прорисовки и проверь FPS через '+(mobile?'кнопку «Debug».':'F3.')};
      return apply({'sky.quality':'Экономия','sky.meteor':false,'weather.reflections':false,'particles.density':Math.min(35,s.values['particles.density'])},'Можно снизить нагрузку на видеокарту. Сами эффекты останутся включены, если ты ими пользуешься.');
    }
    if (/^(открой|перейди|покажи|запусти|установи|обнови|проверь) /.test(q) && !deep) {
      if (mobile && /папк|профил|настройк.*лаунчер|параметры лаунчера/.test(q)) return {text:'Папку игры и настройки лаунчера можно открыть с главного экрана FXK Launcher.',action:'library'};
      if (/папк/.test(q)) return {text:'Открыть папку выбранного профиля Minecraft?',action:'folder'};
      if (/настройк.*лаунчер|профил|параметры лаунчера/.test(q)) return {text:'В настройках можно проверить профиль и подключение.',action:'settings'};
      if (/эффект|визуал/.test(q) && !/установ|обнови/.test(q)) return {text:'Здесь собраны доступные мне настройки.',action:'effects'};
      if (/сборк|моды|orbit|обнови/.test(q)) return {text:'Проверь состав сборки и файлы профиля.',action:'library'};
      if (/игру|майнкрафт|minecraft|лаунчер/.test(q)) return {text:'Открыть запуск Minecraft?',action:'play'};
    }
    if (question || /fxk skins|студи[яю]|скины|как .*меч/.test(q)) {
      const hint = first(q,tips);
      if (hint) return {text:typeof hint === 'function' ? hint(mobile) : hint};
      if (question) return null;
    }
    // Only explicit requests and short setting names can become proposals. Chat stays conversational.
    if (!command.test(q) && !/^(?:полярн|время сакуры|северн|аврор|звездн|светля|снеж|пыльц|снег|дожд|ливень|гроза|метель|осень|листопад|хэллоуин|тема |небо |качеств|яркост|плотност|размер|толщин|размах|громк|сила |дымк|ветер|частиц|погод|отраж|лужи|экономи|баланс|панорам|метеор|косметик|тотем|сияни|лунн|жар птиц|свечен|глоу|\d+ (?:частиц|светляч))/.test(q)
        && !/ (?:on|off|вкл|выкл)$/.test(q)) return null;
    // Merge independent clauses, including opposite actions, into a single transaction and undo step.
    const parts = q.split(/ (?:и |а |затем |потом )?(?=(?:включи|выключи|отключи|поставь|смени|убери|добавь|задай|надень|примерь|установи|выстави) )/);
    if (parts.length>1) {
      if (parts.length>8) return {text:'Раздели запрос на несколько сообщений.'};
      const changes={};
      for (const part of parts) {
        const proposal=respond(part,s,mobile);
        if (proposal && proposal.unchanged) continue;
        if (!proposal || !proposal.diff) return proposal || {text:'Уточни запрос: «'+part+'».'};
        Object.assign(changes,proposal.diff);
      }
      return apply(changes);
    }
    const off = /^(выключ|отключ|убери|без |выруби|скрой|отмени|деактивируй|выкл\s)/.test(q) || / (off|выкл)$/.test(q);
    if (deep) return apply({deep:!off});
    if (off && /все (эффект|визуал)/.test(q)) return apply({weather:false,sky:false,panorama:false,particles:false,cosmetics:false,glow:false,totem:false,hits:false},'Отключить визуальные эффекты? Настройки режимов сохранятся.');
    if (off && /полярн.*ноч|время сакуры/.test(q)) return apply({sky:false,particles:false});
    if (/полярн.*ноч/.test(q)) return apply({weather:false,sky:true,'sky.mode':'Aurora',particles:true,'particles.mode':'Светлячки','particles.density':65},'Полярная ночь. Включим сияние и немного светлячков.');
    if (/время сакуры/.test(q)) return apply({weather:false,sky:true,'sky.mode':'Sakura',particles:true,'particles.mode':'Сакура','particles.density':65},'Розовое небо и лепестки сакуры.');
    if (/тем[уаы] |цвет интерфейса|тему$/.test(q)) {
      const aliases = ['аметист','полночь','киберпанк','изумруд','багров','закат','север','сакур','океан','золот','матриц','мороз','жидкое стекло','монохром'];
      const theme = themes.find((name,i)=>q.includes(name.toLowerCase()) || q.includes(aliases[i]));
      return theme ? apply({theme}) : {text:'Какую тему выбрать? '+themes.join(', ')+'.',action:'effects'};
    }
    let edits = {};
    const mode = (key,v) => {edits[key]=!off; if (v && !off) edits[key+'.mode']=v;};
    const weather = first(q,[[/метел|вьюг|буран/,'Метель'],[/снег|снежн.*погод/,'Снегопад'],[/гроз|шторм/,'Гроза'],[/дожд|ливен|ливн/,'Дождь'],[/осен|листопад/,'Осень'],[/х[эе]ллоуин/,'Хэллоуин']]);
    const sky = first(q,[[/северн.*сияни|аврор|aurora/,'Aurora'],[/звездн.*ноч|звездн.*неб/,'Starry Night'],[/туманност/,'Void Nebula'],[/ясн.*неб/,'Clear Sky'],[/затмени/,'Crimson Eclipse'],[/сакур.*неб|неб.*сакур/,'Sakura']]);
    const look = first(q,[[/жар птиц|феникс/,'Жар-птица'],[/лунн.*мол|моль/,'Лунная моль'],[/мои настройки/,'Мои настройки'],[/сияни/,'Сияние'],[/затмени/,'Затмение'],[/сакур/,'Сакура']]);
    const particles = first(q,[[/светля/,'Светлячки'],[/лепест|сакур/,'Сакура'],[/пыльц/,'Пыльца'],[/снежин/,'Снежинки'],[/листь/,'Листья'],[/звезд[ыочек]/,'Звёзды']]);
    const costume = /космет|образ|комплект|надень|пример|крыл|моль|жар птиц/.test(q);
    const timed = /качеств|яркост|метеор|экономи/.test(q);
    const stormOptions = /громк|ветер|ветра|дымк|луж|отраж|следы|осадк/.test(q);
    if (costume) mode('cosmetics',look);
    if ((weather && !/след[а-я]* на снег|громкост[ьи] (?:дожд|снег|гроз)/.test(q)) || /погод/.test(q) && !stormOptions) mode('weather',weather);
    if (/панорам/.test(q)) mode('panorama',((s.choices && s.choices['panorama.mode']) || []).filter(x=>q.includes(x.toLowerCase())).sort((a,b)=>b.length-a.length)[0]);
    else if ((sky && (!costume || /неб|северн/.test(q))) || (/неб/.test(q) && !timed)) {
      mode('sky',sky);
      if (!off && s.values && s.values['weather.mode']==='Гроза' && s.values.weather && !weather) edits.weather=false;
    }
    if (/попадан|удар|черепк/.test(q)) mode('hits',/сакур|лепест/.test(q)?'Sakura':/черепк/.test(q)?'Черепки':null);
    else if (/тотем/.test(q)) mode('totem',first(q,[[/кольц/,'Gyro Rings'],[/спирал/,'Helix Tornado'],[/волн/,'Sphere Shockwave'],[/столп/,'Pillar Nova'],[/сакур/,'Sakura'],[/случайн/,'Random'],[/вспышк|икосаэдр/,'Icosahedron Burst']]));
    else if ((particles && !costume && (!sky || /светля|лепест|пыльц|снежин|листь/.test(q))) || (/частиц/.test(q) && !/плотност|размер/.test(q))) mode('particles',particles);
    if (/свечен|ореол|glow|глоу/.test(q) && !/толщин/.test(q)) mode('glow');
    if (/экономи/.test(q)) edits['sky.quality']='Экономия';
    if (/баланс/.test(q)) edits['sky.quality']='Баланс';
    if (/высок.*качеств|качеств.*высок/.test(q)) edits['sky.quality']='Высокое';
    if (/метеор/.test(q)) edits['sky.meteor']=!off && !/без метеор/.test(q);
    if (/следы|следов/.test(q)) edits['weather.tracks']=!off && !/без следов/.test(q);
    if (/луж/.test(q) && !/отраж/.test(q)) edits['weather.puddles']=!off && !/без луж/.test(q);
    if (/отраж/.test(q)) {
      edits['weather.reflections']=!off && !/без отраж/.test(q);
      if (edits['weather.reflections']) edits['weather.puddles']=true;
    }
    if (!off) {
      for (let [key,rx] of [
        ['weather.strength',/(?:сил[уаы]|осадк|снег|дожд|метел|гроз|ливн|погод)[а-я]*(?: сил[а-я]*)? (?:на |до )?(-?\d+(?:\.\d+)?)/],
        ['weather.wind',/вет[ер][а-я ]{0,10}(-?\d+)/], ['weather.haze',/дымк[а-я ]{0,10}(-?\d+)/],
        ['weather.volume',/громк[а-я ]{0,19}(-?\d+)/], ['sky.brightness',/яркост[а-я ]{0,16}(-?\d+)/],
        ['cosmetics.size',/размах[а-я ]{0,14}(-?\d+)/], ['particles.density',/(?:плотност|светляч|частиц)[а-я ]{0,12}(-?\d+)/],
        ['particles.density',/(-?\d+) (?:светляч|частиц|снежин)/], ['hits.count',/(-?\d+) (?:оскол|черепк)/],
        ['particles.size',/размер[а-я ]{0,16}частиц[а-я ]{0,10}(-?\d+(?:\.\d+)?)/],
        ['glow.width',/толщин[а-я ]{0,23}(-?\d+(?:\.\d+)?)/]
      ]) {
        const match = q.match(rx);
        if (match && !(key==='weather.strength' && /громк/.test(q) && !/сил/.test(q))
          && !(key==='particles.density' && /размер|удар/.test(q) && !/плотност/.test(q))) edits[key]=+match[1];
      }
    }
    if (Object.keys(edits).length) return apply(edits);
    if (/^(включи|запусти|выключи|поставь|отключи|установи|открой) /.test(q)) return {text:'Такой команды у меня нет. Могу менять визуальные настройки из раздела «Эффекты».',action:'effects'};
    return null;
  }
  return {respond, names, format, examples, plan, starter, offline, mobileOffline, solo};
})();

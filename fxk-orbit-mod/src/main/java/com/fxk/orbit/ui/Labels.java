package com.fxk.orbit.ui;

/** Only translate what is painted. Presets, saved values and preview lookups use FXK's original keys. */
final class Labels {
    private Labels() {}

    static String option(String name) {
        return switch (name) {
            case "Mode" -> "Режим";
            case "Preset" -> "Пресет";
            case "Theme" -> "Тема";
            case "Model" -> "Модель";
            case "Animation" -> "Анимация";
            case "Preview effect" -> "Предпросмотр эффекта";
            case "Particle Type" -> "Тип частиц";
            case "Count" -> "Количество";
            case "Density" -> "Плотность";
            case "Speed" -> "Скорость";
            case "Fall speed" -> "Скорость падения";
            case "Size" -> "Размер";
            case "Scale" -> "Масштаб";
            case "Strength" -> "Сила";
            case "Smooth" -> "Плавность";
            case "Duration" -> "Длительность";
            case "Distance" -> "Расстояние";
            case "Radius" -> "Радиус";
            case "Thickness" -> "Толщина";
            case "Color" -> "Цвет";
            case "Theme color" -> "Цвет темы";
            case "Rainbow" -> "Радуга";
            case "Glow" -> "Свечение";
            case "Glow color" -> "Цвет свечения";
            case "Leaf color" -> "Цвет листьев";
            case "Vines" -> "Лозы";
            case "Vine scale" -> "Размер лоз";
            case "Vine speed" -> "Скорость лоз";
            case "GUI size" -> "Размер интерфейса";
            case "Auto rotate" -> "Автовращение";
            case "Head item" -> "Головной убор";
            case "Hat height" -> "Высота головного убора";
            case "Hat scale" -> "Размер головного убора";
            case "Wings" -> "Крылья";
            case "Wing animation" -> "Анимация крыльев";
            case "Wing scale" -> "Размер крыльев";
            case "Flap speed" -> "Скорость взмаха";
            case "Special flap speed" -> "Скорость особого взмаха";
            case "Flap amount" -> "Амплитуда взмаха";
            case "Cape" -> "Плащ";
            case "Cape physics" -> "Физика плаща";
            case "All players" -> "Все игроки";
            case "Only players", "Players only" -> "Только игроки";
            case "Mobs" -> "Мобы";
            case "Sound" -> "Звук";
            case "Particles" -> "Частицы";
            case "Only targets" -> "Только цели";
            case "Only own kills" -> "Только мои убийства";
            case "Drag body" -> "Притягивать тело";
            case "Through walls" -> "Сквозь стены";
            case "Max active" -> "Лимит эффектов";
            case "Bob amplitude" -> "Амплитуда покачивания";
            case "Card count" -> "Количество карт";
            case "Card height" -> "Высота карт";
            case "Card width" -> "Ширина карт";
            case "Spin speed" -> "Скорость вращения";
            case "Orbit radius" -> "Радиус орбиты";
            case "Orbit speed" -> "Скорость на орбите";
            case "Time (hours)" -> "Время суток (ч)";
            case "Lock time" -> "Зафиксировать время";
            case "Next track key" -> "Следующий трек";
            case "Previous track key" -> "Предыдущий трек";
            case "Floating mode" -> "Текст в мире";
            case "Floating text size" -> "Размер текста";
            case "Floating distance" -> "Расстояние до текста";
            case "Floating height" -> "Высота текста";
            case "Floating opacity" -> "Непрозрачность текста";
            case "Floating animation" -> "Анимация текста";
            case "Visible floating lines" -> "Видимые строки";
            case "Text through walls" -> "Текст сквозь стены";
            case "Title window size" -> "Размер окна с названием";
            case "Lyrics window size" -> "Размер окна с текстом";
            default -> name;
        };
    }

    static String choice(String value) {
        return switch (value) {
            case "None", "Off" -> "Нет";
            case "Classic Hat" -> "Классическая шляпа";
            case "Automatic" -> "Автоматически";
            case "Random" -> "Случайно";
            case "Aurora" -> "Северное сияние";
            case "Starry Night" -> "Звёздная ночь";
            case "Clear Sky" -> "Ясное небо";
            case "Thunderstorm" -> "Гроза";
            case "Sakura" -> "Сакура";
            case "Void Nebula" -> "Туманность";
            case "Crimson Eclipse" -> "Багровое затмение";
            case "Sphere Shockwave" -> "Ударная волна";
            case "Helix Tornado" -> "Спираль";
            case "Gyro Rings" -> "Кольца";
            case "Icosahedron Burst" -> "Вспышка икосаэдра";
            case "Pillar Nova" -> "Столп света";
            case "Hold" -> "Удержание";
            case "Toggle" -> "Переключение";
            case "Smooth" -> "Плавно";
            default -> value;
        };
    }
}

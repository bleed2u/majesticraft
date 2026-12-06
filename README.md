<div align="center">
  <img src="https://raw.githubusercontent.com/bleed2u/majesticraft/main/majesticraft-banner.png" alt="Majesticraft — Minecraft mod banner" width="100%">
</div>


<div align="center">

**Majesticraft** — мод для Minecraft Java Edition, объединяющий атмосферу криминального экшена, оружие, анимированных персонажей и дополнительные игровые механики.

![Minecraft](https://img.shields.io/badge/Minecraft-1.20.1-2ea043?style=for-the-badge&logo=minecraft&logoColor=white)
![Fabric](https://img.shields.io/badge/Loader-Fabric-dbd0a4?style=for-the-badge)
![Version](https://img.shields.io/badge/Version-1.0.2--beta-orange?style=for-the-badge)
![Java](https://img.shields.io/badge/Java-17%2B-ed8b00?style=for-the-badge&logo=openjdk&logoColor=white)

</div>

Majesticraft добавляет в Minecraft новые виды оружия, боеприпасы, механику стрельбы, перезарядку, визуальные эффекты и дополнительные действия игрока. Проект ориентирован на более живой и динамичный игровой процесс.

---

## ✨ Возможности

### 🔫 Оружие

В моде есть несколько видов оружия с индивидуальными характеристиками, моделями, анимациями и звуковыми эффектами.

| Оружие | Урон | Вместимость магазина | Тип стрельбы |
|---|---:|---:|---|
| Револьвер | 9 | 6 патронов | Одиночная |
| M4A4 | 4 | 30 патронов | Автоматическая |

**Особенности:**
- Анимации доставания, убирания, стрельбы и перезарядки.
- Двуручное удержание револьвера.
- Покачивание оружия при ходьбе и опускание во время бега.
- Трассеры пуль, вылетающие из дула.
- Отдельные звуки стрельбы, перезарядки и пустого магазина.
- Собственная система боеприпасов и отображение патронов на экране.
- Отрисовка оружия от первого лица.

### 🎭 Свист

- Клавиша `V` запускает свист.
- Есть анимация движения руки к губам.
- Способность работает даже с предметом в руке.
- Свист слышат находящиеся поблизости игроки, а анимацию видят другие игроки.
- Перезарядка способности — 2,5 секунды.

### 🎮 Анимации и визуальные эффекты

Реализованы:
- Анимации оружия от первого и третьего лица.
- Отдельные анимации рук игрока.
- Дым при стрельбе и частицы при попадании пули в блок.
- Отдельные звуковые эффекты для игровых действий.
- Небольшая белая точка вместо стандартного прицела при использовании огнестрельного оружия.

---

## 🎮 Управление

| Клавиша | Действие |
|---|---|
| ПКМ | Выстрел |
| Удержание ПКМ | Автоматическая стрельба из M4A4 |
| `R` | Перезарядка оружия |
| `V` | Свист |
| `I` | Инвентарь (вместо `E`) |
| `1` / `2` / `3` | Быстрые слоты |

---

## 🔋 Боеприпасы

В Majesticraft предусмотрены два типа патронов:

- **Revolver Ammo** — для револьвера.
- **Rifle Ammo** — для M4A4.

В режиме выживания для перезарядки нужны соответствующие патроны в инвентаре. В творческом режиме оружие перезаряжается без расходования боеприпасов.

### Характеристики оружия

| Параметр | Револьвер | M4A4 |
|---|---:|---:|
| Урон | 9 | 4 |
| Магазин | 6 | 30 |
| Интервал между выстрелами | 10 тиков | 2 тика |
| Время перезарядки | 34 тика | 38 тиков |
| Скорость пули | 3.5 | 3.6 |

---

## 🛠️ Рецепты крафта

Все предметы можно найти во вкладке «Боевые предметы» творческого инвентаря.

### Револьвер

```text
Ж Ж Ж
- Р Ж
- Д -
```

- Ж — железный слиток
- Р — редстоун
- Д — дубовые доски

### M4A4

```text
Ж Ж Ж
Б Р Ж
- Ж Ж
```

- Ж — железный слиток
- Б — железный блок
- Р — редстоун

### Патроны для револьвера (12 шт.)

```text
С
П
М
```

- С — железный самородок
- П — порох
- М — медный слиток

### Патроны для M4A4 (24 шт.)

```text
М
П
М
```

- М — медный слиток
- П — порох

---

## 📦 Установка

**Требования:**
- Minecraft Java Edition 1.20.1.
- Fabric Loader 0.15.0 или новее.
- Fabric API.
- Player Animation Library (PlayerAnimator) для Fabric 1.20.1.
- Java 17 или новее.

**Инструкция:**
1. Установите Fabric Loader для Minecraft 1.20.1.
2. Скачайте Fabric API и Player Animation Library.
3. Скачайте **Majesticraft** из раздела [Releases](https://github.com/bleed2u/majesticraft/releases).
4. Поместите JAR-файлы Majesticraft, Fabric API и Player Animation Library в папку `.minecraft/mods`.
5. Запустите Minecraft с профилем Fabric 1.20.1.

---

## 🧰 Техническая информация

| Параметр | Значение |
|---|---|
| Название проекта | Majesticraft |
| Версия проекта в Gradle | 1.0.0 |
| Minecraft | Java Edition 1.20.1 |
| Mod Loader | Fabric |
| Язык программирования | Java |
| Минимальная Java | 17 |
| Библиотека анимаций | Player Animation Library |
| Mod ID | `majesticraft` |

**Используемые технологии:** Fabric API, Fabric Loom, Player Animation Library и Minecraft Yarn Mappings.

> Mod ID — `majesticraft` (раньше был `hoodedstranger`; предметы и конфиги старого ID не переносятся автоматически).

---

## 📝 История изменений

### Инвентарь
- Сеточный инвентарь на `I`: предметы занимают клетки (оружие 4×2 и 2×1, броня и инструменты 2×2), «Окружение» слева, экипировка и быстрые слоты по центру.
- ЛКМ зажать — перетаскивание, `Пробел` при перетаскивании — поворот, ПКМ — меню (использовать / разделить / выбросить), при наведении — подсказка с весом.
- Хотбар Minecraft убран; быстрые слоты — первые три слота хотбара (клавиши 1–3).

### 1.1.0 — Cleanup
- Из мода удалены NPC «Незнакомец в капюшоне» и нож.
- Проект переименован: Mod ID, пакеты и классы теперь `majesticraft`.
- Убрана зависимость GeckoLib.

### 1.0.2-beta — First Person & Whistle Update
- Добавлена способность свистеть на клавишу `V`.
- Добавлены анимация руки и звук свиста.
- Другие игроки видят анимацию и слышат свист.
- Добавлена отрисовка оружия от первого лица.
- Обновлён HUD при использовании огнестрельного оружия.
- Изменены шансы выпадения оружия с NPC.

### 1.0.1-beta — Weapons Update
- Добавлены револьвер, M4A4 и нож.
- Добавлены боеприпасы, магазины и перезарядка.
- Добавлены система пуль, урон и звуки оружия.
- Добавлены анимации оружия.
- Добавлены рецепты крафта и дроп с NPC.

### 1.0.0-beta — Initial Release
- Добавлен NPC Majesticraft.
- Добавлены собственная модель, текстуры и анимации.
- Реализовано нейтральное поведение и реакция на атаку.
- Добавлены ближний бой ножом и преследование цели.

---

## 🔨 Сборка проекта

Для самостоятельной сборки потребуется JDK 17 или новее.

**Windows:**
```bat
build.bat
```

**Linux / macOS:**
```bash
chmod +x gradlew
./gradlew build
```

После успешной сборки JAR-файл появится в папке:

```text
build/libs/
```

Автоматическая сборка также предусмотрена через GitHub Actions.

---

## 📄 Лицензия

**All Rights Reserved.**

Majesticraft разработан для Minecraft Java Edition с использованием Fabric. Minecraft является товарным знаком Microsoft/Mojang. Проект не связан с Microsoft или Mojang и не поддерживается ими.

---

<div align="center">

**MAJESTICRAFT** · Made for Minecraft Java Edition

</div>

## F2 menu (new)
- **F2** opens the main menu (`MajesticMenuScreen`), F2 / Esc closes it. The vanilla screenshot key, which was also F2,
  is moved to Print Screen once at the first start (only if it was still the default).
- Sidebar with sections (Character, Animations, Quests, Events, Support, Shop, Mini-games, Game statistics,
  Server rules, Settings), top bar with the page title and the cash / bank balance.
- Pages with real data: character (health, armor, position, money), statistics, transport distances, property
  (weapons with ammo), skills and jobs (from the vanilla statistics), quests (from statistics), achievements
  (the vanilla window), calendar, the shop (buys with cash, price list on the server: `ShopCatalog`), currency
  (deposit / withdraw through `/deposit` and `/withdraw`), game statistics, rules, and all settings (`SettingsPanel`).
- Events, Support, Mini-games, Factions, poses / dances have the place in the layout and say that they are empty.
- HUD: the logo, "online / server" and the time / date / money block are smaller and more compact.

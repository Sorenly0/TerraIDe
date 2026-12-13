import bpy
import json
import re
from collections import defaultdict
from pathlib import Path

ROOT = Path(__file__).resolve().parents[2]
BLEND_PATH = ROOT / "modelEtog" / "ModelEtog.blend"

NAME_MAP = {
    "Fill | мягкое отражение": "свет",
    "Key | северный солнечный свет справа": "свет",
    "Rim | контровой свет": "свет",
    "Алый вымпел": "флаг",
    "Бандана": "бандана",
    "Боковая царга стола": "царга",
    "Большая ручка кружки": "ручка",
    "Борода": "борода",
    "Ботинок": "ботинок",
    "Боцман | туловище": "туловище",
    "Бочка на палубе | корпус": "бочка",
    "Бочка на палубе | крышка": "крышка",
    "Бочка на палубе | обруч": "обруч",
    "Бочка у мачты | корпус": "бочка",
    "Бочка у мачты | крышка": "крышка",
    "Бочка у мачты | обруч": "обруч",
    "Бриджи": "бриджи",
    "Брызги": "брызги",
    "Бурун": "пена",
    "Ванты": "ванта",
    "Весёлый Роджер | кости": "кость",
    "Весёлый Роджер | череп": "череп",
    "Водопад | поток из кружки": "водопад",
    "Волосы": "волосы",
    "Выбленки": "верёвка",
    "Галун": "галун",
    "Глаз": "глаз",
    "Глазница": "глазница",
    "Гравировка | волны": "узор",
    "Гравюра | корпус": "узор",
    "Гравюра | парус": "узор",
    "Гравюра | рангоут": "узор",
    "Гравюра | рея": "узор",
    "Гравюра | снасти": "узор",
    "Грот | ликтрос": "канат",
    "Грот | просмолённая парусина": "парус",
    "Грот | шов": "шов",
    "Грот-мачта": "мачта",
    "Домик смотрителя маяка | дверь": "дверь",
    "Домик смотрителя маяка | крыша": "крыша",
    "Домик смотрителя маяка | окно": "окно",
    "Домик смотрителя маяка | стены": "стена",
    "Золочёный ободок": "ободок",
    "Иллюминатор | оправа": "оправа",
    "Иллюминатор | стекло": "стекло",
    "Камера | Над волнами": "камера",
    "Капитан | туловище": "туловище",
    "Капитель": "капитель",
    "Карта сокровищ | маршрут": "маршрут",
    "Карта сокровищ | пергамент": "карта",
    "Картограф | туловище": "туловище",
    "Керамический наплыв": "декор",
    "Кисть": "кисть",
    "Компас | деление": "метка",
    "Компас | роза ветров": "роза ветров",
    "Компас | шкала": "шкала",
    "Корабль | бухта каната": "канат",
    "Корабль | корпус фонаря": "фонарь",
    "Корабль | подвес фонаря": "подвес",
    "Корабль | свет фонаря": "свет",
    "Корабль | спица штурвала": "спица",
    "Корабль | цельный скульптурный корпус": "корабль",
    "Корабль | штурвал": "штурвал",
    "Корабль | ящик с припасами": "ящик",
    "Корпус | отделка": "отделка",
    "Кости": "кость",
    "Косынка": "косынка",
    "Кружка | полая керамика с толщиной стенок": "кружка",
    "Кушак": "кушак",
    "Лацкан": "лацкан",
    "Лицо": "лицо",
    "Локоть": "локоть",
    "Манжета": "манжета",
    "Марс": "марс",
    "Марс | обруч": "обруч",
    "Марс | планка": "рейка",
    "Маяк | балкон": "балкон",
    "Маяк | декоративный пояс": "пояс",
    "Маяк | каменная башня": "маяк",
    "Маяк | красная крыша": "крыша",
    "Маяк | лампа": "лампа",
    "Маяк | окно": "окно",
    "Маяк | перила": "перила",
    "Маяк | сигнальная полоса": "полоса",
    "Маяк | стойка": "стойка",
    "Маяк | фонарная комната": "фонарь",
    "Навершие": "навершие",
    "Ножка стола | резная": "ножка",
    "Нос": "нос",
    "Обшлаг": "обшлаг",
    "Объектив": "объектив",
    "Оковка": "оковка",
    "Опорная пятка ножки": "опора",
    "Остров | уступы": "скала",
    "Палуба | настил": "доска",
    "Пальма | перистый лист": "лист",
    "Пальма | ствол": "ствол",
    "Пена на волне": "пена",
    "Планширь | набалдашник": "навершие",
    "Плечо": "плечо",
    "Подзорная труба": "труба",
    "Полы камзола": "камзол",
    "Поперечная царга стола": "царга",
    "Поручень | балясина": "балясина",
    "Поток | кромка": "вода",
    "Прибой": "волна",
    "Пристань | настил доски": "доска",
    "Пристань | поручень": "перила",
    "Пристань | сваи": "свая",
    "Пристань | стойка": "стойка",
    "Пряжка": "пряжка",
    "Резной нос": "нос корабля",
    "Река | извилистая бирюзовая поверхность": "река",
    "Рея": "рея",
    "Рея | найтов": "крепление",
    "Руины | клин арки": "камень",
    "Руины | колонна": "колонна",
    "Рукав": "рукав",
    "Рулевой | туловище": "туловище",
    "Румб E": "буква",
    "Румб N": "буква",
    "Румб S": "буква",
    "Румб W": "буква",
    "Сапог": "сапог",
    "Сланец": "камень",
    "Солнце | северо-восток": "солнце",
    "Столешница | массив ореха": "столешница",
    "Топенант": "канат",
    "Треуголка": "шляпа",
    "Треуголка | поля": "поле шляпы",
    "Тропа | ступень": "ступень",
    "Форштевень | позолота": "позолота",
    "Цветы": "цветок",
    "Чайка | левое крыло": "крыло",
    "Чайка | правое крыло": "крыло",
    "Чайка | тело": "чайка",
    "Челюсть": "челюсть",
    "Шея": "шея",
    "Шкот": "канат",
    "Шов доски": "шов",
    "Штаг": "канат",
    "Штурвал | опора": "опора",
    "Юнга | туловище": "туловище",
    "Ящик | доска крышки": "доска",
}

GROUP_ORDER = {
    "камень": ["Сланец", "Руины | клин арки"],
    "пена": ["Пена на волне", "Бурун"],
    "узор": ["Гравюра | парус", "Гравировка | волны", "Гравюра | корпус", "Гравюра | рея", "Гравюра | рангоут", "Гравюра | снасти"],
    "канат": ["Грот | ликтрос", "Корабль | бухта каната", "Топенант", "Шкот", "Штаг"],
    "стойка": ["Маяк | стойка", "Пристань | стойка"],
    "перила": ["Маяк | перила", "Пристань | поручень"],
    "обруч": ["Бочка на палубе | обруч", "Бочка у мачты | обруч", "Марс | обруч"],
    "доска": ["Палуба | настил", "Пристань | настил доски", "Ящик | доска крышки"],
    "окно": ["Маяк | окно", "Домик смотрителя маяка | окно"],
    "крыша": ["Маяк | красная крыша", "Домик смотрителя маяка | крыша"],
    "навершие": ["Навершие", "Планширь | набалдашник"],
    "свет": ["Key | северный солнечный свет справа", "Fill | мягкое отражение", "Rim | контровой свет", "Корабль | свет фонаря"],
    "кость": ["Кости", "Весёлый Роджер | кости"],
    "опора": ["Штурвал | опора", "Опорная пятка ножки"],
    "шов": ["Шов доски", "Грот | шов"],
    "царга": ["Боковая царга стола", "Поперечная царга стола"],
}

def source_base(name):
    return re.sub(r"\.\d{3}$", "", name)

def source_index(name):
    match = re.search(r"\.(\d{3})$", name)
    return int(match.group(1)) if match else -1

objects = list(bpy.data.objects)
original = [(obj, obj.name, source_base(obj.name)) for obj in objects]
unknown = sorted({base for _, _, base in original if base not in NAME_MAP})
if unknown:
    raise RuntimeError("Не описаны категории для объектов: " + ", ".join(unknown))

groups = defaultdict(list)
for obj, old_name, base in original:
    groups[NAME_MAP[base]].append((obj, old_name, base))

# Temporary names prevent Blender from adding its own .001 suffix while names are reassigned.
for index, (obj, _, _) in enumerate(original):
    obj.name = f"__rename_tmp_{index:05d}__"

for label, members in groups.items():
    priority = GROUP_ORDER.get(label, [])
    def sort_key(item):
        _, old_name, base = item
        priority_index = priority.index(base) if base in priority else len(priority)
        index = source_index(old_name)
        return (priority_index, 0 if index == -1 else 1, index, old_name.casefold())
    members.sort(key=sort_key)
    for index, (obj, _, _) in enumerate(members):
        obj.name = label if index == 0 else f"{label}({index})"

# Restore normal object selection and the viewport grid/selection outline in every workspace.
for obj in bpy.data.objects:
    obj.hide_select = False
for collection in bpy.data.collections:
    collection.hide_select = False

viewport_count = 0
for screen in bpy.data.screens:
    for area in screen.areas:
        if area.type != "VIEW_3D":
            continue
        space = area.spaces.active
        overlay = space.overlay
        overlay.show_overlays = True
        overlay.show_floor = True
        overlay.show_axis_x = True
        overlay.show_axis_y = True
        overlay.show_ortho_grid = True
        overlay.show_outline_selected = True
        if hasattr(overlay, "show_extras"):
            overlay.show_extras = True
        if hasattr(space, "show_gizmo"):
            space.show_gizmo = True
        viewport_count += 1

# When Blender is running with a UI window, explicitly restore the Select Box tool.
tool_count = 0
for window in bpy.context.window_manager.windows:
    for area in window.screen.areas:
        if area.type != "VIEW_3D":
            continue
        region = next((r for r in area.regions if r.type == "WINDOW"), None)
        if region is None:
            continue
        try:
            with bpy.context.temp_override(window=window, area=area, region=region):
                bpy.ops.wm.tool_set_by_id(name="builtin.select_box")
            tool_count += 1
        except Exception:
            pass

active = bpy.context.view_layer.objects.active
if active and active.mode != "OBJECT":
    try:
        bpy.ops.object.mode_set(mode="OBJECT")
    except Exception:
        pass

names = [obj.name for obj in bpy.data.objects]
if len(names) != len(set(names)):
    raise RuntimeError("После переименования остались повторяющиеся имена объектов")

bpy.context.preferences.filepaths.save_version = 0
bpy.ops.wm.save_as_mainfile(filepath=str(BLEND_PATH))

report = {
    "objects": len(objects),
    "categories": len(groups),
    "viewports_restored": viewport_count,
    "selection_tool_set": tool_count,
    "selectable_objects": sum(not obj.hide_select for obj in bpy.data.objects),
    "selectable_collections": sum(not collection.hide_select for collection in bpy.data.collections),
    "examples": {
        label: [obj.name for obj, _, _ in sorted(members, key=lambda item: item[1].casefold())[:4]]
        for label, members in sorted(groups.items())
        if label in {"камень", "волна", "брызги", "пена", "дерево", "лист", "туловище", "канат"}
    },
}
print(json.dumps(report, ensure_ascii=False, indent=2))

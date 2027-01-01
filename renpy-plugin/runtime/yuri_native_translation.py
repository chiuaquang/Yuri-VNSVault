# -*- coding: utf-8 -*-
# Yuri VNSVault native translation hook. Compatible with Python 2.7 and 3.
# Adapted from the GPL RenPlay Text.set_text hook; keeps original text visible
# while asynchronous on-device translation is pending.
from __future__ import print_function
import weakref
import itertools
from collections import deque
import json
import time
import math
import re
import uuid
import renpy
try:
    string_types = (basestring,)
    text_type = unicode
    int_types = (int, long)
except NameError:
    string_types = (str,)
    text_type = str
    int_types = (int,)

_bridge = None
_original = None
_original_update = None
_original_render = None
_render_revision = weakref.WeakKeyDictionary()
_last_visible_pending = None
_text_token = None
_tokenized_misses = weakref.WeakKeyDictionary()
_tokenized_observed = weakref.WeakKeyDictionary()
_tokenized_captured = weakref.WeakKeyDictionary()
_last_retry = 0.0
_observed = weakref.WeakKeyDictionary()
_raw_observed = weakref.WeakKeyDictionary()
_applied = weakref.WeakKeyDictionary()
_in_set_text = set()
_generation = -1
_review_revision = None
_pending_text = weakref.WeakKeyDictionary()
_refresh_queue = deque()
_last_tick = 0.0
_translation_enabled = True
_translation_poll = 0.0
_performance = None
_perf_last_poll = 0.0
_perf_applied = None
_perf_original = None
_source_attempt = None
_source_cache = (None, None, 0.0)
_font_hook_installed = False
_font_last_poll = 0.0
_font_path = None
_font_name = None
_font_size_percent = 100
_font_assets = {}
_font_observed = weakref.WeakKeyDictionary()
_font_families = {}

# Trainer state is ephemeral and confined to the game process.
_trainer = None
_trainer_epoch = -1
_trainer_session = ""
_trainer_locks = {}
_trainer_ack = ""
_trainer_error = ""
_trainer_last = 0.0
_trainer_reserved = frozenset(("renpy", "config", "persistent", "preferences", "gui",
                                "main_menu", "mouse_visible", "suppress_overlay", "PY2",
                                "style", "build", "layout", "theme", "im", "audio"))

def _trainer_type(value):
    if type(value) is bool:
        return "boolean"
    if type(value) in int_types and abs(value) <= 10**12:
        return "integer"
    if type(value) is float and not math.isinf(value) and not math.isnan(value) and abs(value) <= 10**12:
        return "number"
    if (type(value) is str or type(value) is text_type) and len(value) <= 1024:
        return "string"
    return None

def _trainer_name(name):
    return isinstance(name, string_types) and len(name) <= 200 and bool(re.match(r"^[A-Za-z][A-Za-z0-9_]*$", name)) and name not in _trainer_reserved

# Only predictable game values are exposed. Name-based recognition is deliberately
# conservative: unknown strings, UI/layout data, IDs and script state stay hidden.
def _trainer_words(text):
    text = re.sub(r"([a-z0-9])([A-Z])", r"\1 \2", _string(text))
    text = re.sub(r"([A-Z])([A-Z][a-z])", r"\1 \2", text)
    return set(re.split(r"[^A-Za-z0-9]+", text.lower()))

def _trainer_setwords(s):
    return frozenset(s.split())

_trainer_money = _trainer_setwords("gold cash money coin coins wallet currency credits credit dollar dollars gems gem bank balance savings yen euro rupee rupees funds income tien vang ruby rubies")
_trainer_items = _trainer_setwords("inventory item items inv bag backpack stock supplies consumables equipment potion potions materials loot warehouse storage weapons armour armor items_owned owned_items vatpham")
_trainer_containers = _trainer_setwords("inventory items inv bag backpack stock supplies consumables equipment materials loot warehouse storage weapons resources possessions counts quantities itemcounts")
_trainer_material = _trainer_setwords("potion potions herb herbs wood stone food water medicine ammo ammunition resource resources ticket tickets key keys gift gifts")
_trainer_relation = _trainer_setwords("aff affections affection relationship relationships relation relations love romance favor favour friendship trust loyalty liking like hearts heart bond fondness intimacy reputation attraction affectionpoints likability respect thiencam quanhe")
_trainer_stats = _trainer_setwords("hp mp sp ep ap xp exp health hitpoints mana magic energy stamina hunger thirst fatigue sleep strength str dexterity dex intelligence int agility agi vitality vit charisma luck courage defense defence armor attack atk speed level rank experience skill skills score points power endurance stat stats attribute attributes chiso")
_trainer_progress = _trainer_setwords("day days week weeks month months hour hours minute minutes chapter chapters route quest quests mission missions progression progress unlocked unlock flag flags event events scene scenes stage step completed complete achievement achievements")
_trainer_ui = _trainer_setwords("screen widget button textbox label text font color colour texture image width height alpha opacity selected selection select scroll position xoffset yoffset xpos ypos padding margin index cursor page visible visibility animation icon tooltip")
_trainer_internal = _trainer_setwords("renpy config persistent preferences gui mainmenu mouse overlay style build layout theme im audio sound music python script code function callable callback callbacks file filename filepath path paths package module modules import imports debug developer class classes cache screen screens widget widgets text font image sprite animation cursor color colour coordinate coordinates keyboard input save saves menu menuitem log version traceback eventhandler registry descriptor descriptors temp")
_trainer_count = _trainer_setwords("count counts quantity quantities qty amount stack stacks owned possession have number num total")
_trainer_ident = _trainer_setwords("id ids identifier type name title description icon price cost pricelevel")
_trainer_itemmeta = _trainer_setwords("price cost weight durability healing heal effect effects damage attack defense description rarity cooldown speed")
_trainer_flags = _trainer_setwords("completed complete unlocked owned have possession")

def _trainer_editable(path, typ):
    if typ not in ("integer", "number", "boolean") or not path or len(path) > 4:
        return False
    leaf = _trainer_words(path[-1][1])
    all_words = set()
    for step in path:
        if len(step) != 2:
            return False
        all_words.update(_trainer_words(step[1]))
    if all_words & (_trainer_internal | _trainer_ui):
        return False
    if leaf & _trainer_ident and not leaf & _trainer_count:
        return False
    numeric = typ in ("integer", "number")
    parent = _trainer_words(path[-2][1]) if len(path)>1 else set()
    direct_inventory = len(path)>1 and ((path[-1][0]=="dict" and bool(parent & _trainer_containers)) or (path[-1][0]=="list" and bool(parent & _trainer_count)))
    item_context = bool(all_words & _trainer_containers or leaf & _trainer_material or all_words & _trainer_items and not leaf & _trainer_stats)
    if item_context:
        return not bool(leaf & _trainer_itemmeta) and bool(direct_inventory or leaf & (_trainer_count | _trainer_material) or typ=="boolean" and leaf & _trainer_flags)
    if numeric and (leaf & _trainer_money or leaf & _trainer_count and all_words & _trainer_money):
        return True
    if numeric and (leaf & _trainer_relation or len(path)>1 and path[-1][0]=="dict" and parent & _trainer_relation):
        return True
    if numeric and leaf & _trainer_stats:
        return True
    return typ=="boolean" and bool(leaf & _trainer_flags and all_words & _trainer_progress)

def _trainer_rows(store, limit=3000):
    # Stable, typed paths (never evaluated as code). Traverse game-defined
    # containers/objects only, bound both depth and total work, and stop cycles.
    rows = {}
    visited_nodes = [0]

    def add(path, label, container, key, kind, value):
        typ = _trainer_type(value)
        if not typ or not _trainer_editable(path, typ) or len(rows) >= limit:
            return
        ident = json.dumps(path, ensure_ascii=True, separators=(",", ":"))
        rows[ident] = (label, typ, container, key, kind, value)

    def safe_key(key):
        if type(key) in int_types:
            return abs(key) <= 10**12
        return isinstance(key, string_types) and len(key) <= 200 and not key.startswith("_") and key not in _trainer_reserved

    def game_fields(value):
        module = getattr(type(value), "__module__", "")
        if module == "store" or module.startswith("store."):
            return object.__getattribute__(value, "__dict__")
        return None

    def display_hint(value):
        # A direct scalar name field is useful for item or character objects;
        # no properties, descriptors, callable display methods or eval.
        try:
            fields = value if isinstance(value, dict) else game_fields(value)
            if fields:
                for key in ("name", "display_name", "title", "item_name", "character_name"):
                    hint = fields.get(key)
                    if isinstance(hint, string_types) and 0 < len(hint) <= 80 and not any(x in hint for x in '\r\n'):
                        return " (" + _string(hint) + ")"
        except Exception:
            pass
        return ""

    def walk(path, label, container, key, kind, value, depth, ancestors):
        if len(rows) >= limit or visited_nodes[0] >= 12000 or len(label) > 600 or callable(value) or _trainer_words(key) & (_trainer_internal | _trainer_ui):
            return
        visited_nodes[0] += 1
        if _trainer_type(value):
            add(path, label, container, key, kind, value)
            return
        if depth >= 3 or id(value) in ancestors:
            return
        stack = ancestors | set((id(value),))
        try:
            if isinstance(value, dict):
                for subkey, item in itertools.islice(value.items() if not hasattr(value, "iteritems") else value.iteritems(), 200):
                    if safe_key(subkey):
                        walk(path + [["dict", subkey]], _string(label) + "[" + _string(subkey) + "]"+display_hint(item),
                             value, subkey, "item", item, depth + 1, stack)
            elif isinstance(value, list):
                for index, item in enumerate(itertools.islice(value, 200)):
                    walk(path + [["list", index]], u"%s[%d]%s" % (label, index, display_hint(item)),
                         value, index, "item", item, depth + 1, stack)
            else:
                fields = game_fields(value)
                if fields is not None:
                    for subkey, item in itertools.islice(fields.items() if not hasattr(fields, "iteritems") else fields.iteritems(), 200):
                        if _trainer_name(subkey):
                            walk(path + [["object", subkey]], u"%s.%s" % (label, subkey),
                                 value, subkey, "attr", item, depth + 1, stack)
        except Exception:
            pass

    try:
        names = sorted(vars(store).keys())
    except Exception:
        return rows
    # Scan top-level scalars first so very large inventories do not hide basic
    # gold/health/quest values. Then traverse complex game containers.
    for phase in (0, 1):
        for name in names:
            if len(rows) >= limit or visited_nodes[0] >= 12000:
                break
            if not _trainer_name(name):
                continue
            try:
                value = vars(store)[name]
                if bool(_trainer_type(value)) == (phase == 0):
                    walk([["store", name]], name, store, name, "attr", value, 0, set((id(store),)))
            except Exception:
                continue
    return rows

def _trainer_set(row, value):
    label, typ, container, key, kind, previous = row
    if _trainer_type(value) != typ:
        # JSON may serialize a whole-number float as integer.
        if typ == "number" and _trainer_type(value) == "integer":
            value = float(value)
        else:
            raise ValueError("Giá trị mới không cùng kiểu hoặc vượt giới hạn")
    # Python 2 JSON decoder produces unicode; preserve a legacy byte-string
    # variable's type when it is safe to encode it.
    if typ == "string" and isinstance(previous, str) and not isinstance(previous, text_type):
        value = value.encode("utf-8") if isinstance(value, text_type) else value
    if kind == "attr":
        setattr(container, key, value)
    else:
        container[key] = value
    return value

def _trainer_reset(*args, **kwargs):
    global _trainer_session, _trainer_ack, _trainer_error, _trainer_last
    _trainer_locks.clear()
    _trainer_session = uuid.uuid4().hex
    _trainer_ack = ""
    _trainer_error = ""
    _trainer_last = 0.0

def _trainer_each_tick():
    global _trainer_epoch, _trainer_ack, _trainer_error, _trainer_last
    if _trainer is None:
        return
    try:
        epoch = _trainer.epoch()
        if epoch != _trainer_epoch:
            _trainer_epoch = epoch
            _trainer_reset()
        if not _trainer.isEnabled():
            return
        now = time.time()
        if now - _trainer_last < .35:
            return
        _trainer_last = now
        try:
            ready = not renpy.game.context().init_phase and not getattr(renpy.store, "main_menu", False)
        except Exception:
            ready = False
        # A closed trainer panel has no consumer for a full store snapshot.
        # Existing locks still run and commands are never deferred.
        try:
            requested = _trainer.snapshotRequested()
        except AttributeError:
            requested = True  # older test/runtime bridge
        if not requested and not _trainer_locks:
            return
        rows = _trainer_rows(renpy.store) if ready else {}
        changed = False
        for ident, (typ, value) in list(_trainer_locks.items()):
            row = rows.get(ident)
            if row is None or row[1] != typ:
                _trainer_locks.pop(ident, None)
            elif row[-1] != value:
                try:
                    _trainer_set(row, value)
                    changed = True
                except Exception:
                    _trainer_locks.pop(ident, None)
        raw = _trainer.takeCommand()
        if raw:
            command = json.loads(_string(raw))
            _trainer_ack = command.get("id", "")
            _trainer_error = ""
            try:
                if (command.get("epoch") != epoch or command.get("session") != _trainer_session
                        or not now*1000 <= command.get("expires", 0) <= now*1000+16000):
                    raise ValueError("Lệnh hết hạn hoặc game đã đổi phiên")
                if not ready:
                    raise ValueError("Hãy vào màn chơi trước")
                action, ident = command.get("action"), command.get("key")
                if action == "reset":
                    _trainer_locks.clear()
                elif ident not in rows:
                    raise ValueError("Biến không còn tồn tại")
                elif action == "unlock":
                    _trainer_locks.pop(ident, None)
                elif action in ("set", "lock"):
                    row = rows[ident]
                    value = _trainer_set(row, command.get("value"))
                    changed = changed or row[-1] != value
                    if action == "lock":
                        _trainer_locks[ident] = (row[1], value)
                    else:
                        _trainer_locks.pop(ident, None)
                else:
                    raise ValueError("Thao tác không được hỗ trợ")
            except Exception as ex:
                _trainer_error = _string(ex)
        if changed:
            # Retain edits across an interaction reload when supported, then
            # redraw the current screen without advancing the game script.
            try:
                renpy.retain_after_load()
            except Exception:
                pass
            try:
                renpy.restart_interaction()
            except Exception:
                pass
            rows = _trainer_rows(renpy.store)
        entries = []
        for ident in sorted(rows, key=lambda key: rows[key][0]):
            label, typ, container, key, kind, value = rows[ident]
            entries.append(dict(key=ident, name=label, type=typ, value=value, locked=ident in _trainer_locks))
        state = dict(epoch=epoch, session=_trainer_session, ready=ready, variables=entries,
                     ack=_trainer_ack, error=_trainer_error)
        payload = json.dumps(state, ensure_ascii=True, allow_nan=False)
        # Restrict JNI payload even for unusually large stores / long Unicode strings.
        while len(payload) > 1800000 and entries:
            del entries[(len(entries)+1)//2:]
            if len(entries) == 1:
                if len(payload) > 1800000:
                    entries[:] = []
            payload = json.dumps(state, ensure_ascii=True, allow_nan=False)
        _trainer.publish(payload)
    except Exception:
        # Optional trainer never breaks game startup or normal play.
        pass

def _trainer_callbacks():
    for name in ("periodic_callbacks", "interact_callbacks"):
        callbacks = getattr(renpy.config, name, None)
        if callbacks is not None:
            if _trainer_each_tick not in callbacks:
                callbacks.append(_trainer_each_tick)
            break
    for name in ("after_load_callbacks", "start_callbacks"):
        callbacks = getattr(renpy.config, name, None)
        if callbacks is not None and _trainer_reset not in callbacks:
            callbacks.append(_trainer_reset)


def _string(value):
    if isinstance(value, text_type):
        return value
    try:
        return value.decode("utf-8")
    except Exception:
        try:
            return text_type(value)
        except UnicodeError:
            return str(value).decode("utf-8", "replace")

# Match the workshop's source language policy. False means the hook has no
# authority to change language; None is Ren'Py's actual default/base language.
_source_languages = {
    "en": ("english","en"), "vi": ("vietnamese","vi"), "ja": ("japanese","ja"),
    "zh-CN": ("simplified_chinese","schinese","zh_cn","zh-cn","chinese","zh"),
    "zh-TW": ("traditional_chinese","tchinese","zh_tw","zh-tw"), "ko": ("korean","ko"),
    "th": ("thai","th"), "id": ("indonesian","id"), "fr": ("french","fr"),
    "de": ("german","de"), "es": ("spanish","es"), "pt": ("portuguese","portuguese_brazil","pt","pt_br"),
    "ru": ("russian","ru"), "it": ("italian","it"), "ar": ("arabic","ar"), "hi": ("hindi","hi"),
    "ms": ("malay","ms"), "nl": ("dutch","nl"), "pl": ("polish","pl"), "tr": ("turkish","tr"), "uk": ("ukrainian","uk")
}
def _english_selection():
    """Select explicit localization if available, otherwise game base scripts."""
    global _source_cache
    if _bridge is None:
        return False, None
    try:
        if not _bridge.isEnabled():
            return False, None
        source = _bridge.source()
        now = time.time()
        current = renpy.game.preferences.language
        if source == _source_cache[0] and now < _source_cache[2]:
            return _source_cache[1], current
        # known_languages can rebuild a set from game translation tables.
        # No need to do this repeatedly for every custom-screen Text.
        available = {name.lower():name for name in renpy.known_languages() if isinstance(name, string_types)}
        selected = next((available[name] for name in _source_languages.get(source, ()) if name in available), None)
        _source_cache = (source, selected, now + 1.0)
        return selected, current
    except Exception:
        return False, None

def _select_english_source():
    global _source_attempt
    selected, current = _english_selection()
    if selected is False or current == selected:
        _source_attempt = None
        return True
    request = (selected, current)
    if _source_attempt != request:
        _source_attempt = request
        try:
            renpy.change_language(selected)
        except Exception:
            pass
    return False

# Recover values from already substituted text, not by evaluating any Python
# expression a second time. Only simple, uniquely bounded interpolation
# placeholders are supported; more complex or ambiguous layouts fall back.
_simple_field = re.compile(r"(?<!\[)\[[A-Za-z_][A-Za-z0-9_.]*\](?!\])")
def _saved_template(raw, shown):
    if not isinstance(raw, string_types) or raw == shown or len(raw) > 8192 or len(shown) > 8192:
        return None
    raw, shown = _string(raw), _string(shown)
    fields = list(_simple_field.finditer(raw))
    escaped_percent = u"%%" in raw
    if (not fields and not escaped_percent) or len(fields) > 16:
        return None
    try:
        translated = _bridge.lookupSaved(_string(raw))
        if translated is None:
            return None
        translated = _string(translated)
    except Exception:
        return None
    targets = list(_simple_field.finditer(translated))
    if [m.group() for m in fields] != [m.group() for m in targets]:
        return None
    literals = []
    pos = 0
    for field in fields:
        literals.append(raw[pos:field.start()])
        pos = field.end()
    literals.append(raw[pos:])

    # Old Ren'Py substitutions unescape script-level %% before Text receives
    # it. Recover only from the verified raw template and do not touch
    # percent signs inside values inserted by the game's own evaluation.
    def apply(parts, percent):
        if not fields:
            return translated.replace(u"%%", u"%") if percent and parts[0] == shown else None
        if not shown.startswith(parts[0]) or not shown.endswith(parts[-1]):
            return None
        start = len(parts[0])
        limit = len(shown) - len(parts[-1])
        inserted = []
        for literal in parts[1:-1]:
            if not literal:
                return None
            where = shown.find(literal, start, limit)
            if where < 0 or shown.find(literal, where + 1, limit) >= 0:
                return None
            inserted.append(shown[start:where])
            start = where + len(literal)
        if start > limit:
            return None
        inserted.append(shown[start:limit])
        out = []
        pos = 0
        for field, value in zip(targets, inserted):
            prefix = translated[pos:field.start()]
            out.append(prefix.replace(u"%%", u"%") if percent else prefix)
            out.append(value)
            pos = field.end()
        suffix = translated[pos:]
        out.append(suffix.replace(u"%%", u"%") if percent else suffix)
        return u"".join(out)

    result = apply(literals, False)
    if result is None and escaped_percent and translated.count(u"%%") == raw.count(u"%%"):
        result = apply([part.replace(u"%%", u"%") for part in literals], True)
    return result


def _saved(value):
    try:
        result = _bridge.lookupSaved(_string(value))
        return _string(result) if result is not None else None
    except Exception:
        return None


def _request_line(line, complete, dialogue):
    if (dialogue or len(line) >= 32 or u"\n" in line) and hasattr(_bridge, "translateTextPriority"):
        value = _bridge.translateTextPriority(line)
    else:
        value = _bridge.translateText(line)
    if complete is not None and (value is None or _string(value) == line):
        try:
            if _bridge.shouldRetryText(line):
                complete[0] = False
        except AttributeError:
            complete[0] = False
    return _string(value) if value is not None else line


def _partial_lines(line, complete, dialogue):
    # When a paragraph already has some saved individual lines, apply those
    # immediately. Keep original line breaks and request only its missing rows.
    # For entirely new paragraphs retain context by requesting the whole text.
    if not (u"\n" in line or u"\r" in line):
        return None
    parts = re.split(u"(\r\n|\r|\n)", line)
    if len(parts) > 129:
        return None
    known = [_saved(part) if part.strip() else part for part in parts[::2]]
    if not any(part.strip() and value not in (None, part) for part, value in zip(parts[::2], known)):
        return None
    for index, value in enumerate(known):
        pos = index * 2
        parts[pos] = value if value is not None else _request_line(parts[pos], complete, dialogue)
    return u"".join(parts)


def _translation_on(force=False):
    global _translation_enabled, _translation_poll
    now = time.time()
    if force or now - _translation_poll >= .10:
        _translation_poll = now
        try:
            _translation_enabled = bool(_bridge.isEnabled())
        except AttributeError:
            _translation_enabled = True
        except Exception:
            pass
    return _translation_enabled


def _mapped(values, raw=None, complete=None, dialogue=False):
    if _bridge is None or not _translation_on():
        return list(values)
    selected, current = _english_selection()
    if selected is not False and current != selected:
        if complete is not None:
            complete[0] = False
        return list(values)
    # Some screens (including history) split a single paragraph into multiple
    # Text strings. Only apply a joined dictionary row if each boundary is
    # retained. Otherwise keep the individual children and their positions.
    if len(values) > 1 and all(isinstance(item, string_types) for item in values):
        joined = u"\n".join(_string(item) for item in values)
        value = _saved(joined)
        if value is not None:
            split = value.split(u"\n")
            if len(split) == len(values):
                return split
    output = []
    for index, item in enumerate(values):
        if isinstance(item, string_types) and item.strip():
            try:
                value = _saved_template(raw[index], item) if raw is not None and index < len(raw) else None
                if value is None:
                    # Prefer a reviewed value for the rendered full text before
                    # asking the async bridge to translate a genuinely new row.
                    value = _saved(item)
                if value is None:
                    line = _string(item)
                    value = _partial_lines(line, complete, dialogue)
                    if value is None:
                        template = raw[index] if raw is not None and index < len(raw) else None
                        # When the game supplied an exact escaped script row,
                        # translate that row (not the display variant). This
                        # keeps the workshop/native RPY key and %% tokens intact.
                        if isinstance(template, string_types) and u"%%" in template and _string(template).replace(u"%%", u"%") == line:
                            template = _string(template)
                            result = _request_line(template, complete, dialogue)
                            value = result.replace(u"%%", u"%") if result.count(u"%%") == template.count(u"%%") else line
                        else:
                            value = _request_line(line, complete, dialogue)
                output.append(_string(value) if value is not None else item)
            except Exception:
                if complete is not None:
                    complete[0] = False
                output.append(item)
        else:
            output.append(item)
    return output


def _frame_generation():
    # Only the atomic in-memory generation is read in the render path.
    # Older companion bridges are supported by the existing periodic path.
    try:
        return _bridge.renderGeneration()
    except Exception:
        return None

def _refresh(obj, values, redraw=True):
    revision = _frame_generation()
    complete = [True]
    updated = _mapped(values, _raw_observed.get(obj), complete, getattr(obj, "start", None) is not None)
    if complete[0]:
        _pending_text.pop(obj, None)
    else:
        _pending_text[obj] = True
    _applied[obj] = updated
    if revision is not None:
        _render_revision[obj] = revision
    if list(obj.text) != updated:
        obj.text = updated
        obj.dirty = True
        # Invalidate both virtual and drawable layout caches immediately,
        # including when a reused Text instance has already been laid out.
        kill = getattr(obj, "kill_layout", None)
        if callable(kill):
            kill()
        if redraw:
            renpy.display.render.redraw(obj, 0)


def _observe(obj, values, raw=None, redraw=True):
    # Text.text_parameter is a list after substitution on most Ren'Py
    # releases, but custom screens and older releases can use a scalar.
    if isinstance(raw, string_types):
        raw = [raw]
    if not isinstance(raw, (tuple, list)) or len(raw) != len(values):
        raw = None
    _observed[obj] = values
    if raw is not None:
        _raw_observed[obj] = list(raw)
    else:
        _raw_observed.pop(obj, None)
    # Disabled translation must not cross JNI for each glyph or string.
    if not _translation_on():
        _refresh(obj, values, redraw)
        return
    selected, current = _english_selection()
    if _bridge is not None and (selected is False or current == selected):
        for i, item in enumerate(values):
            if not isinstance(item, string_types) or not item.strip():
                continue
            try:
                original = raw[i] if raw is not None and isinstance(raw[i], string_types) else item
                # Prefer template keys. If a stored template already covers
                # the rendered text, do not capture each interpolated variant.
                _bridge.captureOriginal(_string(original))
                if original != item and _saved_template(original, item) is None:
                    _bridge.captureOriginal(_string(item))
            except Exception:
                pass
    _ensure_callback()
    _refresh(obj, values, redraw)

# Dialogue uses offsets from the original text (including tags), even when
# Text.set_text has already rendered a longer/shorter translation. Change the
# offsets only while building the layout; do not move the game's say/pause state.
def _layout_offset(original, translated, offset):
    if offset is None or offset == 0:
        return offset
    if offset == len(original):
        return len(translated)
    if original == translated:
        return offset
    # Ren'Py pause boundaries are attached to preserved tags. Never guess a
    # mid-word split: fall back to source for this layout if not identifiable.
    before = list(re.finditer(r"\{[^{}\r\n]*\}|\r\n|\r|\n", original))
    after = list(re.finditer(r"\{[^{}\r\n]*\}|\r\n|\r|\n", translated))
    if [m.group() for m in before] == [m.group() for m in after]:
        for a, b in zip(before, after):
            if offset == a.start():
                return b.start()
            if offset == a.end():
                return b.end()
    return None

def _track_font_text(obj):
    # Translation observation may be cleared when translation is disabled.
    # Weak references keep font relayout independent without retaining screens.
    if _font_hook_installed:
        try:
            if not renpy.game.context().init_phase:
                _font_observed[obj] = True
        except Exception:
            pass


def _refresh_for_frame(obj):
    if obj not in _pending_text:
        return
    revision = _frame_generation()
    if revision is None or revision == _render_revision.get(obj):
        return
    values = _observed.get(obj)
    if values is not None:
        _refresh(obj, values, False)

def _patched_render(self, *args, **kwargs):
    global _last_visible_pending
    # The visible text must not sit behind a periodic queue of retained
    # history/menu objects after a provider result becomes ready.
    try:
        if getattr(self, "tokenized", False) and self in _tokenized_misses:
            revision = _frame_generation()
            if revision is not None and revision != _tokenized_misses.get(self):
                self.dirty = True
        if not getattr(self, "locked", False) and not getattr(self, "tokenized", False):
            if self in _pending_text:
                _last_visible_pending = weakref.ref(self)
            _refresh_for_frame(self)
    except Exception:
        pass
    return _original_render(self, *args, **kwargs)

def _cached_tokens(obj, *args, **kwargs):
    # Ren'Py has already parsed this Text's tag/displayable sequence. Only
    # change ordinary TEXT tokens, never re-tokenize a translation into code
    # or run a second substitution. Original token list and layout controls
    # stay intact for the game and subsequent language changes.
    original = getattr(obj, "text", None)
    if isinstance(original, (list, tuple)) and _text_token is not None:
        _tokenized_observed[obj] = True
    if not isinstance(original, (list, tuple)) or _text_token is None or not _translation_on() or getattr(obj, "locked", False):
        return _original_update(obj, *args, **kwargs)
    try:
        if renpy.game.context().init_phase:
            return _original_update(obj, *args, **kwargs)
    except Exception:
        return _original_update(obj, *args, **kwargs)
    selected, current = _english_selection()
    if selected is not False and current != selected:
        return _original_update(obj, *args, **kwargs)
    mapped = []
    pending = False
    revision = _frame_generation()
    # A pre-tokenized displayable can contain name boxes and UI text that
    # never went through set_text. Submit real TEXT tokens only, and keep
    # every tag, image, and original token sequence unchanged.
    text_keys = tuple(_string(t[1]) for t in original if isinstance(t, (tuple, list)) and len(t) == 2 and t[0] == _text_token and isinstance(t[1], string_types) and t[1].strip())
    if _tokenized_captured.get(obj) != text_keys:
        _tokenized_captured[obj] = text_keys
        for key in text_keys[:128]:
            try:
                _bridge.captureOriginal(key)
            except Exception:
                pass
    prior = _tokenized_misses.get(obj)
    request = prior is None or prior != revision
    for token in original:
        if isinstance(token, (tuple, list)) and len(token) == 2 and token[0] == _text_token and isinstance(token[1], string_types) and token[1].strip():
            saved = _saved(token[1])
            if saved is None:
                # Bridge deduplicates pending work; bounded retry occurs on
                # generation change or the periodic pending-text sweep.
                complete = [True]
                try:
                    if request:
                        saved = _request_line(_string(token[1]), complete, False)
                    else:
                        complete[0] = bool(not _bridge.shouldRetryText(_string(token[1])))
                except Exception:
                    complete[0] = False
                pending = pending or not complete[0]
            if saved is not None:
                token = (token[0], saved)
        mapped.append(token)
    if pending:
        _tokenized_misses[obj] = revision
    else:
        _tokenized_misses.pop(obj, None)
    if mapped == list(original):
        return _original_update(obj, *args, **kwargs)
    try:
        obj.text = mapped
        return _original_update(obj, *args, **kwargs)
    finally:
        obj.text = original

def _patched_update(self, *args, **kwargs):
    _track_font_text(self)
    if getattr(self, "tokenized", False):
        return _cached_tokens(self, *args, **kwargs)
    if id(self) in _in_set_text:
        return _original_update(self, *args, **kwargs)
    try:
        _refresh_for_frame(self)
        values = _observed.get(self)
        if ((values is None or (getattr(self, "text", None) is not None and list(self.text) != _applied.get(self))) and not getattr(self, "locked", False)
                and not getattr(self, "tokenized", False)
                and not renpy.game.context().init_phase
                and isinstance(getattr(self, "text", None), (list, tuple))):
            # History/custom screen Text instances can assign their text and
            # call update directly without passing through set_text.
            values = list(self.text)
            _observe(self, values, getattr(self, "text_parameter", None), False)
    except Exception:
        values = None
    if not values or not getattr(self, "text", None) or not isinstance(values[0], string_types) or not isinstance(self.text[0], string_types):
        return _original_update(self, *args, **kwargs)
    start, end = getattr(self, "start", None), getattr(self, "end", None)
    if start is None or self.text[0] == values[0]:
        return _original_update(self, *args, **kwargs)
    mapped_start = _layout_offset(values[0], self.text[0], start)
    mapped_end = _layout_offset(values[0], self.text[0], end)
    visible = self.text
    try:
        if mapped_start is None or (end is not None and mapped_end is None):
            # Unknown split/offset from a custom game; preserve its exact
            # source layout rather than cut through a tag or expose hidden text.
            self.text = list(values)
        else:
            self.start, self.end = mapped_start, mapped_end
        return _original_update(self, *args, **kwargs)
    finally:
        self.start, self.end = start, end
        self.text = visible

def _performance_tick():
    global _perf_last_poll, _perf_applied, _perf_original
    if _performance is None:
        return
    now = time.time()
    if now - _perf_last_poll < .5:
        return
    _perf_last_poll = now
    try:
        if renpy.game.context().init_phase:
            return
        prefs = renpy.game.preferences
        mode, speed = int(_performance.mode()), int(_performance.speed())
        if _perf_original is None:
            _perf_original = (getattr(prefs,"gl_powersave",None),
                              getattr(prefs,"gl_framerate",None),
                              getattr(prefs,"text_cps",None))
        old_mode, old_speed = _perf_applied if _perf_applied is not None else (0,-1)
        if mode != old_mode:
            if hasattr(prefs,"gl_powersave"):
                prefs.gl_powersave = (_perf_original[0] if mode==0 else mode==2)
            if hasattr(prefs,"gl_framerate"):
                prefs.gl_framerate = (_perf_original[1] if mode==0 else (60 if mode==1 else 30))
        if speed != old_speed and hasattr(prefs,"text_cps"):
            prefs.text_cps = _perf_original[2] if speed<0 else speed
        _perf_applied = (mode,speed)
        # Official Ren'Py interface tracks actual draw-loop timestamps.
        # Never infer measured FPS from display mode or target framerate.
        interface = getattr(renpy.display,"interface",None)
        times = getattr(interface,"frame_times",())
        fps = 0.0
        if len(times)>1 and now-times[-1]<2.0 and times[-1]>times[0]:
            fps = (len(times)-1)/float(times[-1]-times[0])
        renderer = ""
        try:
            info = renpy.get_renderer_info()
            renderer = _string(info.get("renderer",""))
        except Exception:
            pass
        _performance.publishSample(fps,renderer)
    except Exception:
        pass


def _tick():
    global _generation, _last_retry, _review_revision, _last_tick
    if _bridge is None:
        return
    try:
        _performance_tick()
        _poll_selected_font()
        now = time.time()
        # Ren'Py periodic callbacks may run every frame. Poll JNI/config at
        # most 10Hz, but never delay a saved lookup in Text.set_text.
        frame_generation = _frame_generation()
        if now - _last_tick < .10 and _last_retry != 0 and hasattr(_bridge, "reviewRevision") and (frame_generation is None or frame_generation == _generation):
            # Continue a bounded backlog without repeating the JNI poll.
            if not _refresh_queue:
                return
            generation = _generation
            revision = _review_revision
        else:
            _last_tick = now
            _translation_on(True)
            if not _select_english_source():
                _observed.clear()
                _raw_observed.clear()
                _applied.clear()
                _pending_text.clear()
                _tokenized_misses.clear()
                _tokenized_captured.clear()
                _refresh_queue.clear()
                return
            generation = _bridge.generation()
            try:
                revision = _bridge.reviewRevision()
            except AttributeError:
                revision = generation
        changed = revision != _review_revision
        # Surface the most recently rendered unresolved Text ahead of
        # older off-screen history. A ready result is never tied to a timer.
        if generation != _generation and _last_visible_pending is not None:
            visible = _last_visible_pending()
            if visible is not None and visible in _pending_text:
                _refresh(visible, _observed.get(visible, list(visible.text)))
        due = generation != _generation or now - _last_retry >= 1.0
        if changed or (due and not _refresh_queue):
            _generation = generation
            _review_revision = revision
            _last_retry = now
            if changed:
                _refresh_queue.clear()
            # Ordinary provider completion affects unresolved rows only.
            # Explicit changes/manual edits still re-evaluate saved rows.
            candidates = _observed if changed else _pending_text
            _refresh_queue.extend(weakref.ref(obj) for obj in list(candidates.keys()))
            tokenized = _tokenized_observed if changed else _tokenized_misses
            _refresh_queue.extend(weakref.ref(obj) for obj in list(tokenized.keys()))
        deadline = time.time() + .004
        count = 0
        # Bound work on SDL's game thread, even for large retained histories.
        while _refresh_queue and count < 24 and (count == 0 or time.time() < deadline):
            obj = _refresh_queue.popleft()()
            count += 1
            if obj is None:
                continue
            if getattr(obj, "tokenized", False):
                try:
                    if obj in _tokenized_misses: _tokenized_misses[obj] = None
                    obj.dirty = True
                    renpy.display.render.redraw(obj, 0)
                except Exception:
                    pass
                continue
            values = _observed.get(obj)
            if values is not None:
                try:
                    _refresh(obj, values)
                except Exception:
                    pass
    except Exception:
        pass

def _ensure_callback():
    try:
        callbacks = getattr(renpy.config, "periodic_callbacks", None)
        if callbacks is not None and _tick not in callbacks:
            callbacks.append(_tick)
        elif callbacks is None:
            callbacks = getattr(renpy.config, "interact_callbacks", None)
            if callbacks is not None and _tick not in callbacks:
                callbacks.append(_tick)
        if _trainer is not None:
            _trainer_callbacks()
    except Exception:
        pass

def _patched(self, *args, **kwargs):
    locked = getattr(self, "locked", False)
    # The engine can call Text.update() from inside set_text. Observe only
    # after the engine completes substitution, never translate/capture twice.
    marker = id(self)
    before = list(self.text) if isinstance(getattr(self, "text", None), (list, tuple)) else None
    _in_set_text.add(marker)
    try:
        result = _original(self, *args, **kwargs)
    finally:
        _in_set_text.discard(marker)
    _track_font_text(self)
    try:
        if locked or renpy.game.context().init_phase or getattr(self, "tokenized", False):
            return result
        if not isinstance(self.text, (list, tuple)):
            return result
        values = list(self.text)
        raw = getattr(self, "text_parameter", None)
        if raw is None:
            raw = args[0] if args else kwargs.get("text")
        # Deferred update=False is common in screen construction. Set only
        # the text/dirty state; do not redraw an incompletely initialized object.
        redraw = kwargs.get("update", True) is not False and not (len(args) > 3 and args[3] is False)
        previous = _observed.get(self)
        if previous is not None and raw is not None:
            source = [raw] if isinstance(raw, string_types) else raw
            prior_raw = _raw_observed.get(self)
            # set_text may no-op when the same source parameter is reused.
            if isinstance(source, (list, tuple)) and list(source) == prior_raw and values == before:
                # A cached reply may have arrived after the last tick while
                # Ren'Py reused the same text object and returned a no-op.
                _refresh_for_frame(self)
                return result
        _observe(self, values, raw, redraw)
    except Exception:
        # Never stop a game because of an optional translation hook.
        pass
    return result

def _poll_selected_font(force=False):
    # The Java getter is a volatile in-memory value, not an IPC or read.
    # Poll on the engine thread independently of the translation/model.
    global _font_last_poll, _font_path, _font_name, _font_size_percent
    if not _font_hook_installed or _bridge is None:
        return
    now = time.time()
    if not force and 0 <= now - _font_last_poll < 0.25:
        return
    _font_last_poll = now
    try:
        import os
        path = _string(_bridge.selectedFontPath())
        try:
            size_percent = max(50, min(150, int(_bridge.selectedFontScale())))
        except Exception:
            size_percent = 100 # compatibility with older companions
        if path == _font_path:
            name = _font_name
        else:
            name = os.path.basename(path) if path else None
            if name and (not re.match(r"^YuriSelected-[a-f0-9]{64}\.(ttf|otf)$", name)
                         or not os.path.isfile(path)):
                path, name = _font_path, _font_name
        if path == _font_path and size_percent == _font_size_percent:
            return
        if name:
            # Keep previously registered names readable for native cached faces.
            # Unique filenames include full content digests.
            if name not in _font_assets and len(_font_assets) >= 256:
                return
            _font_assets[name] = path
        _font_path, _font_name, _font_size_percent = path, name, size_percent
        # Drop existing Text layout caches without restarting interaction,
        # touching style objects, changing dialogue offsets, or replaying code.
        for obj in list(_font_observed):
            try:
                kill = getattr(obj, "kill_layout", None)
                if callable(kill):
                    kill()
                obj.dirty = True
                renpy.display.render.redraw(obj, 0)
            except Exception:
                pass
    except Exception:
        pass


def _is_text_font(value):
    # The renderer already resolves {font=...}, custom styles, font aliases,
    # and FontGroup runs to the actual family here. Keep dedicated icon and
    # emoji faces, while ordinary custom/decorative TrueType/OpenType fonts
    # are replaced just like the game's default dialogue font.
    if not isinstance(value, string_types):
        return False
    result = _font_families.get(value)
    if result is not None:
        return result
    filename = value.replace("\\", "/").rsplit("/", 1)[-1].lower()
    stem, _, extension = filename.rpartition(".")
    words = set(re.split(r"[^a-z0-9]+", stem))
    compact = re.sub(r"[^a-z0-9]+", "", stem)
    result = (extension in ("ttf", "otf", "ttc", "otc")
              and not words.intersection(("icon", "icons", "emoji", "dingbat", "dingbats", "symbols"))
              and not any(token in compact for token in
                          ("fontawesome", "materialicons", "materialsymbols",
                           "notoemoji", "notocoloremoji", "applecoloremoji",
                           "segoeuiemoji", "gameicons", "wingdings", "webdings",
                           "ionicons", "symbolfont", "iconfont", "fontello",
                           "glyphicons", "notosanssymbols", "segoeuisymbol",
                           "seguisym")))
    # Game names are finite; keep this cache explicitly bounded.
    if len(_font_families) >= 512:
        _font_families.clear()
    _font_families[value] = result
    return result


def _install_selected_font():
    """Override typography at Ren'Py's common font resolution boundary.
    All custom styles, inline font tags and resolved FontGroup text runs use
    the selected family; registered image fonts and symbol faces stay native.
    This never changes game styles/assets, and sizes remain relative to their
    original value. Original-font mode leaves the game's family untouched."""
    global _font_hook_installed
    if _font_hook_installed:
        return
    try:
        import renpy.text.font as font_module
        import renpy.text.text as text_module
        native_load = renpy.loader.load
        native_get_font = font_module.get_font

        def selected_load(filename, *args, **kwargs):
            # One registered content-addressed asset only. No general
            # filesystem path override; delegate other assets to the engine.
            if isinstance(filename, string_types) and filename in _font_assets:
                return open(_font_assets[filename], "rb")
            return native_load(filename, *args, **kwargs)

        def selected_get_font(fn, *args, **kwargs):
            name = _font_name
            scale = _font_size_percent
            if (name or scale != 100) and isinstance(fn, string_types):
                # Image-font registrations take precedence (even if their
                # logical name happens to match the conventional family).
                try:
                    size = args[0] if len(args)>0 else kwargs.get("size")
                    bold = args[1] if len(args)>1 else kwargs.get("bold", False)
                    italics = args[2] if len(args)>2 else kwargs.get("italics", False)
                    mapped = getattr(renpy.config, "font_replacement_map", {}).get((fn, bold, italics), (fn, bold, italics))
                    if ((mapped[0], size, mapped[1], mapped[2]) in getattr(font_module, "image_fonts", {})
                            or mapped[0] in getattr(font_module, "image_font_names", ())):
                        return native_get_font(fn, *args, **kwargs)
                    if _is_text_font(mapped[0]):
                        if scale == 100 and (not name or (len(args) <= 9 and "instance" not in kwargs and "axis" not in kwargs)):
                            return native_get_font(name or fn, *args, **kwargs)
                        # Retain every alignment/color/outline/shaper option.
                        # A game's variable instance/axis belongs to its
                        # original face; clearing these avoids invalid axes
                        # when the selected replacement is a static font.
                        adjusted = list(args)
                        options = dict(kwargs)
                        if scale != 100 and isinstance(size, int_types + (float,)):
                            value = max(1, int(round(size * scale / 100.0)))
                            if adjusted:
                                adjusted[0] = value
                            else:
                                options["size"] = value
                        if name:
                            if len(adjusted) > 9:
                                adjusted[9] = None
                            elif "instance" in options:
                                options["instance"] = None
                            if len(adjusted) > 10:
                                adjusted[10] = None
                            elif "axis" in options:
                                options["axis"] = None
                        return native_get_font(name or fn, *adjusted, **options)
                except Exception:
                    # Leave a problematic face/layout operational, even if
                    # a custom user font cannot satisfy that renderer call.
                    pass
            return native_get_font(fn, *args, **kwargs)

        renpy.loader.load = selected_load
        font_module.get_font = selected_get_font
        if getattr(text_module, "get_font", None) is native_get_font:
            text_module.get_font = selected_get_font
        _font_hook_installed = True
        _poll_selected_font(True)
    except Exception:
        pass



# Live2D Core is proprietary and never embedded in an engine pack. The
# Android launcher exposes one validated user-installed private file for this
# runtime's API generation. Redirect only Ren'Py's Cubism native loader, not
# ctypes globally, not arbitrary game .so files, and not other assets.
_live2d_core_hook = False

def _install_live2d_core():
    global _live2d_core_hook
    if _live2d_core_hook:
        return
    try:
        import os
        if not getattr(renpy, "android", False):
            return
        import renpy.gl2.live2d as live2d
        import renpy.gl2.live2dmodel as model
        original_load = getattr(model, "load", None)
        original_init = getattr(live2d, "onetime_init", None)
        if not callable(original_load) or not callable(original_init):
            return
        name = "libLive2DCubismCore.so"
        state = [None]
        def selected_path():
            path = os.environ.get("YURI_CUBISM_CORE", "")
            if (os.path.isabs(path) and os.path.basename(path) == name
                    and os.path.basename(os.path.dirname(path)) in ("legacy", "modern")
                    and os.path.basename(os.path.dirname(os.path.dirname(path))) == "live2d-core"
                    and os.path.isfile(path)):
                return path
            raise RuntimeError(os.environ.get("YURI_CUBISM_ERROR",
                "Yuri Live2D: import the official Android ARM64 Cubism SDK in Plugin Renpy > Live2D Core."))
        def load_library(requested, *args, **kwargs):
            # Native API receives bytes on Python 3 and str on Python 2.
            try:
                requested_name = os.path.basename(requested)
                is_core = requested_name in (name, name.encode("utf-8"))
            except Exception:
                is_core = False
            if not is_core:
                return original_load(requested, *args, **kwargs)
            try:
                path = selected_path()
                if isinstance(requested, bytes) and not isinstance(path, bytes):
                    path = path.encode("utf-8")
                result = original_load(path, *args, **kwargs)
                if not result:
                    raise RuntimeError("Yuri Live2D: Core Android ARM64 khong nap duoc. Kiem tra phien ban SDK va API.")
                return result
            except Exception as error:
                state[0] = error
                raise
        def onetime_init(*args, **kwargs):
            if getattr(live2d, "did_onetime_init", False):
                return original_init(*args, **kwargs)
            selected_path()  # fail lazily only if a game actually asks for Live2D.
            state[0] = None
            result = original_init(*args, **kwargs)
            # Ren'Py 8.5 can catch and annotate the native load error internally.
            # Never leave a false successful initialization behind.
            if state[0] is not None:
                live2d.did_onetime_init = False
                raise state[0]
            return result
        model.load = load_library
        live2d.onetime_init = onetime_init
        _live2d_core_hook = True
    except Exception:
        # Engines without a built-in Live2D implementation remain untouched.
        pass


def init():
    global _bridge, _original, _original_update, _original_render, _trainer, _performance, _text_token
    _install_live2d_core()  # independent of translation/trainer enablement
    if _original is not None:
        return
    try:
        from jnius import autoclass
        _bridge = autoclass("yuri.vnsvault.renpy.NativeTranslationBridge")
        try:
            _performance = autoclass("yuri.vnsvault.renpy.NativePerformance")
        except Exception:
            _performance = None
        try:
            _trainer = autoclass("yuri.vnsvault.renpy.NativeTrainerBridge")
        except Exception:
            _trainer = None
        _install_selected_font()
        import renpy.text.text as text_module
        try:
            from renpy.text.textsupport import TEXT
            _text_token = TEXT
        except Exception:
            _text_token = None
        _original = text_module.Text.set_text
        text_module.Text.set_text = _patched
        _original_update = getattr(text_module.Text, "update", None)
        if _original_update is not None:
            text_module.Text.update = _patched_update
        _original_render = getattr(text_module.Text, "render", None)
        if _original_render is not None:
            text_module.Text.render = _patched_render
        _ensure_callback()
        print("Yuri native translation hook installed")
    except Exception as e:
        print("Yuri native translation unavailable:", e)

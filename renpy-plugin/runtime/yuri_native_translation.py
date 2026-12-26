# -*- coding: utf-8 -*-
# Yuri VNSVault native translation hook. Compatible with Python 2.7 and 3.
# Adapted from the GPL RenPlay Text.set_text hook; keeps original text visible
# while asynchronous on-device translation is pending.
from __future__ import print_function
import weakref
import itertools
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
_observed = weakref.WeakKeyDictionary()
_generation = -1
_source_attempt = None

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

def _trainer_rows(store, limit=3000):
    # Stable, typed paths (never evaluated as code). Traverse game-defined
    # containers/objects only, bound both depth and total work, and stop cycles.
    rows = {}
    visited_nodes = [0]

    def add(path, label, container, key, kind, value):
        typ = _trainer_type(value)
        if not typ or len(rows) >= limit:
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
            return vars(value)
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
        if len(rows) >= limit or visited_nodes[0] >= 12000 or len(label) > 600:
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

def _english_selection():
    """Use the actual English Ren'Py localization, not default-language dialogue."""
    if _bridge is None:
        return None, None
    try:
        if not _bridge.isEnabled() or _bridge.source() != "en":
            return None, None
        languages = renpy.known_languages()
        selected = next((name for name in languages if name.lower() == "english"), None)
        if selected is None:
            selected = next((name for name in languages if name.lower() == "en"), None)
        if selected is None:
            return None, None
        return selected, renpy.game.preferences.language
    except Exception:
        return None, None

def _select_english_source():
    global _source_attempt
    selected, current = _english_selection()
    if selected is None or current == selected:
        _source_attempt = None
        return True
    # Avoid recursive changes and repeated failures. Never translate text from
    # the wrong language while the requested English localization is inactive.
    request = (selected, current)
    if _source_attempt != request:
        _source_attempt = request
        try:
            renpy.change_language(selected)
        except Exception:
            pass
    return False

def _mapped(values):
    if _bridge is None:
        return list(values)
    selected, current = _english_selection()
    if selected is not None and current != selected:
        return list(values)
    output = []
    for item in values:
        if isinstance(item, string_types) and item.strip():
            try:
                value = _bridge.translateText(_string(item))
                output.append(_string(value) if value is not None else item)
            except Exception:
                output.append(item)
        else:
            output.append(item)
    return output

def _refresh(obj, values):
    updated = _mapped(values)
    if list(obj.text) != updated:
        obj.text = updated
        obj.dirty = True
        renpy.display.render.redraw(obj, 0)

def _tick():
    global _generation
    if _bridge is None:
        return
    try:
        if not _select_english_source():
            _observed.clear()
            return
        generation = _bridge.generation()
        if generation == _generation:
            return
        _generation = generation
        for obj, values in list(_observed.items()):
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
    result = _original(self, *args, **kwargs)
    try:
        if renpy.game.context().init_phase or getattr(self, "tokenized", False) or kwargs.get("update", True) is False or (len(args) > 3 and args[3] is False):
            return result
        if not isinstance(self.text, (list, tuple)):
            return result
        values = list(self.text)
        # Capture recent actual source text once when the game creates/updates
        # a Text object. Do not capture while switching to the selected English
        # localization, and never feed our asynchronous redraw into this history.
        selected, current = _english_selection()
        if _bridge is not None and (selected is None or current == selected):
            for item in values:
                if isinstance(item, string_types) and item.strip():
                    try:
                        _bridge.captureOriginal(_string(item))
                    except Exception:
                        pass
        _ensure_callback()
        try:
            _observed[self] = values
        except Exception:
            pass
        _refresh(self, values)
    except Exception:
        # Never stop a game because of an optional translation hook.
        pass
    return result

def init():
    global _bridge, _original, _trainer
    if _original is not None:
        return
    try:
        from jnius import autoclass
        _bridge = autoclass("yuri.vnsvault.renpy.NativeTranslationBridge")
        try:
            _trainer = autoclass("yuri.vnsvault.renpy.NativeTrainerBridge")
        except Exception:
            _trainer = None
        import renpy.text.text as text_module
        _original = text_module.Text.set_text
        text_module.Text.set_text = _patched
        _ensure_callback()
        print("Yuri native translation hook installed")
    except Exception as e:
        print("Yuri native translation unavailable:", e)

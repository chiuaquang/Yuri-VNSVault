# Yuri VNSVault native translation hook. Compatible with Python 2.7 and 3.
# Adapted from the GPL RenPlay Text.set_text hook; keeps original text visible
# while asynchronous on-device translation is pending.
from __future__ import print_function
import weakref
import renpy
try:
    string_types = (basestring,)
    text_type = unicode
except NameError:
    string_types = (str,)
    text_type = str

_bridge = None
_original = None
_observed = weakref.WeakKeyDictionary()
_generation = -1

def _string(value):
    if isinstance(value, text_type):
        return value
    try:
        return value.decode("utf-8")
    except Exception:
        return text_type(value)

def _mapped(values):
    if _bridge is None:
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
    global _bridge, _original
    if _original is not None:
        return
    try:
        from jnius import autoclass
        _bridge = autoclass("yuri.vnsvault.renpy.NativeTranslationBridge")
        import renpy.text.text as text_module
        _original = text_module.Text.set_text
        text_module.Text.set_text = _patched
        _ensure_callback()
        print("Yuri native translation hook installed")
    except Exception as e:
        print("Yuri native translation unavailable:", e)

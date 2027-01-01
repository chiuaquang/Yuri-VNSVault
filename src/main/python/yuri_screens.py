"""Recover only the provided original compiled screen file; never run game code."""
import base64
import collections
import io
import pickletools
import decompiler
from decompiler import magic, renpycompat

_LIMIT = 8 * 1024 * 1024

class ScreenUnpickler(magic.SafeUnpickler):
    def find_class(self, module, name):
        # Real collections containers only. Other Ren'Py references are fake,
        # inert classes, not imports or actual game/engine functions.
        if module == "collections" and name in ("OrderedDict", "defaultdict"):
            return getattr(collections, name)
        if module.startswith("renpy.") or (module in ("builtins", "__builtin__") and name in ("list", "set", "frozenset", "dict", "tuple", "object")):
            return self.class_factory(name, module)
        raise ValueError("Unsupported pickle global")

class LimitedOutput(io.StringIO):
    def write(self, text):
        if self.tell()+len(text)>4*1024*1024:
            raise ValueError("Recovered source too large")
        return super().write(text)

def check_ast(root):
    # Prevent pathological source line padding and deeply nested/cyclic trees
    # from producing unlimited output. No attribute descriptors are evaluated.
    stack=[(root,0)]
    seen=set()
    while stack:
        item,depth=stack.pop()
        if isinstance(item,(str,bytes,int,float,bool,type(None),type)):
            continue
        if depth>128 or len(seen)>200000:
            raise ValueError("AST too large")
        if id(item) in seen:
            continue
        seen.add(id(item))
        if isinstance(item,dict):
            children=list(item.items())
        elif isinstance(item,(tuple,list,set,frozenset)):
            children=item
        else:
            fields=vars(item) if hasattr(item,"__dict__") else {}
            for key in ("linenumber","location","loc"):
                loc=fields.get(key)
                lineno=loc if isinstance(loc,int) else loc[1] if isinstance(loc,(list,tuple)) and len(loc)>1 else None
                if isinstance(lineno,int) and not 0<=lineno<=100000:
                    raise ValueError("Invalid source line")
            children=fields.values()
        if len(children)>200000:
            raise ValueError("AST collection too large")
        stack.extend((child,depth+1) for child in children)

def recover(encoded):
    data = base64.b64decode(encoded, validate=True)
    if not data or len(data) > _LIMIT:
        raise ValueError("Invalid compiled screen size")
    # Fail on persistence/extensions before deserialization. Bound opcode
    # count and input, already extracted by the bounded Java RPYC reader.
    for i, (op, _, _) in enumerate(pickletools.genops(data)):
        if i >= 250000 or op.name in ("PERSID", "BINPERSID", "EXT1", "EXT2", "EXT4"):
            raise ValueError("Unsupported pickle opcode")
    value = ScreenUnpickler(io.BytesIO(data), renpycompat.CLASS_FACTORY, (), encoding="ASCII").load()
    if not isinstance(value, tuple) or len(value) != 2 or not isinstance(value[1], list):
        raise ValueError("Invalid script AST")
    check_ast(value[1])
    log = []
    out = LimitedOutput()
    decompiler.pprint(out, value[1], decompiler.Options(log=log, init_offset=True))
    text = out.getvalue()
    if log or "<<<COULD NOT DECOMPILE" in text or len(text) > 4 * 1024 * 1024:
        raise ValueError("Incomplete screen source recovery")
    return text

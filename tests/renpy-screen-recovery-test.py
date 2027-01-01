"""Recover real-shaped synthetic screen; refuse unsafe and incomplete pickles."""
import base64, pathlib, pickle, struct, sys, zlib, os
sys.path.insert(0,str(pathlib.Path(__file__).resolve().parents[1]/"src/main/python"))
from yuri_screens import recover
root=pathlib.Path(sys.argv[1])
raw=(root/"original-screens.fixture").read_bytes()
_,s,n=struct.unpack_from("<III",raw,10)
result=recover(base64.b64encode(zlib.decompress(raw[s:s+n])))
assert 'screen preferences:' in result and 'textbutton "English" action Language("english")' in result
(root/"recovered-screens.fixture").write_text(result,encoding="utf-8")
class Unsafe:
    def __reduce__(self):
        return (os.system,("touch "+str(root/"unsafe-executed"),))
try:
    recover(base64.b64encode(pickle.dumps(({},[Unsafe()]))))
except ValueError:pass
else:raise AssertionError("Unsafe pickle accepted")
assert not (root/"unsafe-executed").exists()
try:recover(base64.b64encode(b"random"))
except Exception:pass
else:raise AssertionError("Malformed pickle accepted")
print("PASS original screens recovered, unsafe and malformed inputs rejected")

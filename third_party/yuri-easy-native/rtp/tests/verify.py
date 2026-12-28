import pathlib,zipfile,hashlib,sys,subprocess,tempfile
root=pathlib.Path(__file__).resolve().parents[1]
zip_path=pathlib.Path(sys.argv[1]) if len(sys.argv)>1 else root/'assets/yuri-rtp-graphics.zip'
with zipfile.ZipFile(zip_path) as z:
    assert z.testzip() is None
    names=z.namelist()
    png=[n for n in names if not n.endswith('/') and not n.startswith('licenses/')]
    assert len(png)==128 and all(n.endswith('.png') for n in png)
    assert len({n.split('/')[0] for n in png})==13
    assert not any(n.lower().startswith(('music/','sound/','movie/')) for n in names)
    assert all(z.read(n).startswith(b'\x89PNG\r\n\x1a\n') for n in png)
    assert {'licenses/AUTHORS.md','licenses/COPYING','licenses/README.md','licenses/YURI-NOTICE.txt'} <= set(names)
    assert 'CharSet/Actor1.png' in png
    assert 'BattleCharSet/Armored Warror A.png' in png
    assert 'Title/Title1.png' in png
    assert len(names)==len(set(names))
    assert hashlib.sha256(zip_path.read_bytes()).hexdigest()=='cf081688dc2c812dac7eb4e6934a701e31151c654e3f271aa39b2dc596693bd2'
if len(sys.argv)>2:
    with tempfile.TemporaryDirectory() as tmp:
        out=pathlib.Path(tmp)/'repeat.zip'
        subprocess.check_call([sys.executable,str(root/'pack-graphics.py'),sys.argv[2],str(out)])
        assert out.read_bytes()==zip_path.read_bytes()
print('EasyRPG licensed graphics RTP package: 12 checks + deterministic rebuild passed')

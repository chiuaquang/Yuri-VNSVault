# Android WebAssembly adapter for the original Tsumigeya Ren'Py assistance module.
init 999 python:
    try:
        import os as _yuri_os, importlib.util as _yuri_import
        _yuri_path = _yuri_os.path.join(config.gamedir, '.tsumigeya-assist', 'renpy.py')
        _yuri_spec = _yuri_import.spec_from_file_location('_yuri_runtime', _yuri_path)
        _yuri_mod = _yuri_import.module_from_spec(_yuri_spec)
        _yuri_spec.loader.exec_module(_yuri_mod)
        _yuri_runtime = _yuri_mod.install(renpy)
    except Exception as _yuri_err:
        renpy.log('Yuri assistance unavailable: ' + str(_yuri_err))

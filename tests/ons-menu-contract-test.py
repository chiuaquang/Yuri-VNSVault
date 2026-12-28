#!/usr/bin/env python3
"""Source contract for the ONS Android entrypoint (not a device/instrumentation test)."""
import pathlib
import re
import sys
root = pathlib.Path(sys.argv[1]) if len(sys.argv)>1 else pathlib.Path(__file__).resolve().parent.parent
activity = (root/'src/main/java/yuri/vnsvault/vn/ONSActivity.java').read_text()
palette = (root/'mkxp-runtime/src/main/java/com/hatkid/mkxpz/ui/QuickGameMenu.java').read_text()
sdl = (root/'third_party/onscripter-engine/src/main/cpp/sdl/src/video/android/SDL_androidinput.c').read_text()
checks = [
    ('real native Android Activity instantiates shared RPG palette',
      'createControls();' in activity and 'new QuickGameMenu(this)' in activity and 'QuickGameMenu.iconButton(this,QuickGameMenu.PAD' in activity),
    ('real click toggles palette and anchors it', 'quickMenu.setAnchor(controlMenu);quickMenu.toggle();' in activity),
    ('six compact primary actions and shared tools page', len(re.findall(r'primary\.add\(new QuickGameMenu.Action', activity))==6 and 'quickMenu.setControls(primary,tools);' in activity and 'QuickGameMenu.STAR,"Công cụ trò chơi",null' in activity and 'if(a.run==null){showTools();return;}' in palette),
    ('native menu opens through old SDL mapped Back key, not unmapped Escape',
      'void nativeMenu(){pressNative(KeyEvent.KEYCODE_BACK);}' in activity and 'keymap[KEYCODE_BACK] = SDL_SCANCODE_ESCAPE' in sdl and 'keymap[KEYCODE_ESCAPE]' not in sdl),
    ('all reading commands mapped by native SDL',
      all(re.search(r'keymap\[KEYCODE_'+k+r'\]\s*=\s*SDL_SCANCODE_',sdl) and 'KeyEvent.KEYCODE_'+k in activity for k in ['ENTER','A','S','O','1','2','3'])),
    ('native presses guarded for lifecycle', 'if(canControl())game.sendNativeKeyPress(key);' in activity and 'nativeReady&&!nativeError&&!exiting&&!paused&&game!=null&&!isFinishing()' in activity),
    ('back closes palette first and background closes it', 'quickMenu!=null&&quickMenu.back()' in activity and 'paused=true;if(quickMenu!=null&&quickMenu.isOpen())quickMenu.close();' in activity),
    ('translation pause wired to real running worker; workshop configured for actual game', 'running.pause(directPaused);' in activity and 'new Intent(this,TranslatorActivity.class).putExtra("game",entry.json().toString())' in activity),
    ('font picker changes actual native sizing, no fake reset/save/cheat',
      'game.setFontScaling(fontScale)' in activity and 'loadSaveFile(' not in activity and 'QuickGameMenu.TRAINER' not in activity and 'pressNative(KeyEvent.KEYCODE_ESCAPE)' not in activity),
    ('safe exit retains confirmation and engine shutdown', 'Hãy lưu game trước khi thoát.' in activity and 'game.exitApp()' in activity),
]
for title, ok in checks:
    assert ok,title
    print('PASS '+title)
print(f'ONS menu contract: {len(checks)} checks passed')

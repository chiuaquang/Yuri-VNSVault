package com.hatkid.mkxpz.touch;

import android.view.KeyEvent;
import cyou.joiplay.joipad.util.KeyboardUtils;
import java.util.*;

/**
 * Yuri's live keyboard presentation, based on the MIT-licensed JoiPad
 * KeyboardUtils layouts. Charset is a UI action; it never reaches the game.
 */
final class KeyboardPages {
    static final int LETTERS=0,SYMBOLS=1,FUNCTIONS=2;
    static int nextCharset(int page){return page==LETTERS?SYMBOLS:LETTERS;}
    static List<Map<Integer,String>> rows(int page) {
        if(page==FUNCTIONS)return functionRows();
        List<Map<Integer,String>> source=page==SYMBOLS?KeyboardUtils.getKeyboardLayoutSpecial():KeyboardUtils.getKeyboardLayout();
        List<Map<Integer,String>> rows=new ArrayList<>();
        for(int i=0;i<source.size()-1;i++)rows.add(new LinkedHashMap<>(source.get(i)));
        // Keep the original Shift / Space / Enter row, with always-available modifiers.
        Map<Integer,String> bottom=new LinkedHashMap<>();
        bottom.put(KeyEvent.KEYCODE_ESCAPE,"Esc");
        bottom.put(KeyEvent.KEYCODE_TAB,"Tab");
        bottom.put(KeyEvent.KEYCODE_CTRL_LEFT,"Ctrl");
        bottom.put(KeyEvent.KEYCODE_ALT_LEFT,"Alt");
        bottom.putAll(source.get(source.size()-1));rows.add(bottom);
        return rows;
    }
    private static List<Map<Integer,String>> functionRows(){
        List<Map<Integer,String>> rows=new ArrayList<>();
        for(int group=0;group<2;group++){
            Map<Integer,String> row=new LinkedHashMap<>();
            for(int k=0;k<6;k++){int i=group*6+k;row.put(KeyEvent.KEYCODE_F1+i,"F"+(i+1));}
            rows.add(row);
        }
        Map<Integer,String> nav=new LinkedHashMap<>();
        nav.put(KeyEvent.KEYCODE_MOVE_HOME,"Home");
        nav.put(KeyEvent.KEYCODE_MOVE_END,"End");
        nav.put(KeyEvent.KEYCODE_PAGE_UP,"PgUp");
        nav.put(KeyEvent.KEYCODE_PAGE_DOWN,"PgDn");
        nav.put(KeyEvent.KEYCODE_INSERT,"Ins");
        nav.put(KeyEvent.KEYCODE_FORWARD_DEL,"Del");rows.add(nav);
        Map<Integer,String> bottom=new LinkedHashMap<>();
        bottom.put(KeyEvent.KEYCODE_SWITCH_CHARSET,"ABC");
        bottom.put(KeyEvent.KEYCODE_ESCAPE,"Esc");
        bottom.put(KeyEvent.KEYCODE_TAB,"Tab");
        bottom.put(KeyEvent.KEYCODE_DPAD_LEFT,"←");
        bottom.put(KeyEvent.KEYCODE_DPAD_UP,"↑");
        bottom.put(KeyEvent.KEYCODE_DPAD_DOWN,"↓");
        bottom.put(KeyEvent.KEYCODE_DPAD_RIGHT,"→");
        bottom.put(KeyEvent.KEYCODE_SPACE,"Space");
        bottom.put(KeyEvent.KEYCODE_ENTER,"⏎");rows.add(bottom);
        return rows;
    }
    /** SDL receives key scancodes, including a modifier chord for literal @/#/parentheses. */
    static int[] nativeSequence(int code){
        switch(code){
            case KeyEvent.KEYCODE_SWITCH_CHARSET:return new int[0];
            case KeyEvent.KEYCODE_AT:return new int[]{KeyEvent.KEYCODE_SHIFT_LEFT,KeyEvent.KEYCODE_2};
            case KeyEvent.KEYCODE_POUND:return new int[]{KeyEvent.KEYCODE_SHIFT_LEFT,KeyEvent.KEYCODE_3};
            case KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN:return new int[]{KeyEvent.KEYCODE_SHIFT_LEFT,KeyEvent.KEYCODE_9};
            case KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN:return new int[]{KeyEvent.KEYCODE_SHIFT_LEFT,KeyEvent.KEYCODE_0};
            default:return new int[]{code};
        }
    }
}

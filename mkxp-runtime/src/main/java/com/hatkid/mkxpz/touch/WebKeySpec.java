package com.hatkid.mkxpz.touch;

import android.view.KeyEvent;

/** Maps Android's literal keyboard key codes to DOM key, code, and legacy keyCode. */
public final class WebKeySpec {
    public final String key,code;
    public final int number;
    private WebKeySpec(String key,String code,int number){this.key=key;this.code=code;this.number=number;}
    private static WebKeySpec k(String key,String code,int n){return new WebKeySpec(key,code,n);}
    public static WebKeySpec forAndroid(int a) {
        if(a>=KeyEvent.KEYCODE_A&&a<=KeyEvent.KEYCODE_Z){
            char ch=(char)('A'+a-KeyEvent.KEYCODE_A);
            return k(String.valueOf(Character.toLowerCase(ch)),"Key"+ch,ch);
        }
        if(a>=KeyEvent.KEYCODE_0&&a<=KeyEvent.KEYCODE_9){
            char ch=(char)('0'+a-KeyEvent.KEYCODE_0);
            return k(String.valueOf(ch),"Digit"+ch,ch);
        }
        if(a>=KeyEvent.KEYCODE_F1&&a<=KeyEvent.KEYCODE_F12){
            int n=a-KeyEvent.KEYCODE_F1+1;
            return k("F"+n,"F"+n,111+n);
        }
        switch(a){
            case KeyEvent.KEYCODE_DPAD_UP:return k("ArrowUp","ArrowUp",38);
            case KeyEvent.KEYCODE_DPAD_DOWN:return k("ArrowDown","ArrowDown",40);
            case KeyEvent.KEYCODE_DPAD_LEFT:return k("ArrowLeft","ArrowLeft",37);
            case KeyEvent.KEYCODE_DPAD_RIGHT:return k("ArrowRight","ArrowRight",39);
            case KeyEvent.KEYCODE_ENTER:return k("Enter","Enter",13);
            case KeyEvent.KEYCODE_ESCAPE:return k("Escape","Escape",27);
            case KeyEvent.KEYCODE_SPACE:return k(" ","Space",32);
            case KeyEvent.KEYCODE_SHIFT_LEFT:return k("Shift","ShiftLeft",16);
            case KeyEvent.KEYCODE_CTRL_LEFT:return k("Control","ControlLeft",17);
            case KeyEvent.KEYCODE_ALT_LEFT:return k("Alt","AltLeft",18);
            case KeyEvent.KEYCODE_TAB:return k("Tab","Tab",9);
            case KeyEvent.KEYCODE_DEL:return k("Backspace","Backspace",8);
            case KeyEvent.KEYCODE_FORWARD_DEL:return k("Delete","Delete",46);
            case KeyEvent.KEYCODE_MOVE_HOME:return k("Home","Home",36);
            case KeyEvent.KEYCODE_MOVE_END:return k("End","End",35);
            case KeyEvent.KEYCODE_PAGE_UP:return k("PageUp","PageUp",33);
            case KeyEvent.KEYCODE_PAGE_DOWN:return k("PageDown","PageDown",34);
            case KeyEvent.KEYCODE_INSERT:return k("Insert","Insert",45);
            case KeyEvent.KEYCODE_MINUS:return k("-","Minus",189);
            case KeyEvent.KEYCODE_EQUALS:return k("=","Equal",187);
            case KeyEvent.KEYCODE_COMMA:return k(",","Comma",188);
            case KeyEvent.KEYCODE_PERIOD:return k(".","Period",190);
            case KeyEvent.KEYCODE_SLASH:return k("/","Slash",191);
            case KeyEvent.KEYCODE_SEMICOLON:return k(";","Semicolon",186);
            case KeyEvent.KEYCODE_LEFT_BRACKET:return k("[","BracketLeft",219);
            case KeyEvent.KEYCODE_RIGHT_BRACKET:return k("]","BracketRight",221);
            case KeyEvent.KEYCODE_APOSTROPHE:return k("'","Quote",222);
            case KeyEvent.KEYCODE_AT:return k("@","Digit2",50);
            case KeyEvent.KEYCODE_POUND:return k("#","Digit3",51);
            case KeyEvent.KEYCODE_NUMPAD_ADD:return k("+","NumpadAdd",107);
            case KeyEvent.KEYCODE_NUMPAD_MULTIPLY:return k("*","NumpadMultiply",106);
            case KeyEvent.KEYCODE_NUMPAD_DIVIDE:return k("/","NumpadDivide",111);
            case KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN:return k("(","NumpadParenLeft",57);
            case KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN:return k(")","NumpadParenRight",48);
            case KeyEvent.KEYCODE_GRAVE:return k("`","Backquote",192);
            case KeyEvent.KEYCODE_BACKSLASH:return k("\\","Backslash",220);
            default:return null;
        }
    }
}

package com.hatkid.mkxpz.touch;

import android.view.KeyEvent;
import cyou.joiplay.joipad.util.KeyboardUtils;
import java.util.*;

public final class JoiPadKeyboardTest {
    static void check(boolean pass,String what){if(!pass)throw new AssertionError(what);System.out.println("PASS "+what);}
    static Set<Integer> keys(List<Map<Integer,String>> rows){
        Set<Integer> out=new LinkedHashSet<>();
        for(Map<Integer,String> row:rows)out.addAll(row.keySet());
        return out;
    }
    public static void main(String[] args){
        List<Map<Integer,String>> abc=KeyboardPages.rows(KeyboardPages.LETTERS);
        List<Map<Integer,String>> symbols=KeyboardPages.rows(KeyboardPages.SYMBOLS);
        List<Map<Integer,String>> functions=KeyboardPages.rows(KeyboardPages.FUNCTIONS);
        check(abc.size()==4&&symbols.size()==4&&functions.size()==4,"compact four-row keyboard pages");
        List<Map<Integer,String>> ojAbc=KeyboardUtils.getKeyboardLayout(),ojSymbols=KeyboardUtils.getKeyboardLayoutSpecial();
        check(abc.subList(0,3).equals(ojAbc.subList(0,3))&&symbols.subList(0,3).equals(ojSymbols.subList(0,3)),"authentic JoiPad ABC and symbol row ordering preserved");
        check(abc.get(3).entrySet().containsAll(ojAbc.get(3).entrySet())&&symbols.get(3).entrySet().containsAll(ojSymbols.get(3).entrySet()),"original Shift Space and Enter retained");
        check("123".equals(abc.get(2).get(KeyEvent.KEYCODE_SWITCH_CHARSET))&&"ABC".equals(symbols.get(2).get(KeyEvent.KEYCODE_SWITCH_CHARSET)),"in-row charset toggles match upstream");
        check(KeyboardPages.nextCharset(KeyboardPages.LETTERS)==KeyboardPages.SYMBOLS&&KeyboardPages.nextCharset(KeyboardPages.SYMBOLS)==KeyboardPages.LETTERS&&KeyboardPages.nextCharset(KeyboardPages.FUNCTIONS)==KeyboardPages.LETTERS,"page navigation");
        for(int i=0;i<26;i++)check(keys(abc).contains(KeyEvent.KEYCODE_A+i),"ABC literal "+(char)('A'+i));
        for(int i=0;i<10;i++)check(keys(symbols).contains(KeyEvent.KEYCODE_0+i),"123 number "+i);
        for(int i=0;i<12;i++)check(keys(functions).contains(KeyEvent.KEYCODE_F1+i),"function F"+(i+1));
        check(keys(abc).containsAll(Arrays.asList(KeyEvent.KEYCODE_DPAD_UP,KeyEvent.KEYCODE_DPAD_DOWN,KeyEvent.KEYCODE_DPAD_LEFT,KeyEvent.KEYCODE_DPAD_RIGHT)),"directional arrows");
        check(keys(symbols).containsAll(Arrays.asList(KeyEvent.KEYCODE_AT,KeyEvent.KEYCODE_POUND,KeyEvent.KEYCODE_NUMPAD_ADD,KeyEvent.KEYCODE_NUMPAD_MULTIPLY,KeyEvent.KEYCODE_NUMPAD_DIVIDE,KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN,KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN,KeyEvent.KEYCODE_GRAVE)),"symbol coverage");
        for(List<Map<Integer,String>> page:Arrays.asList(abc,symbols,functions)){
            Set<Integer> pageKeys=keys(page);
            int total=0;for(Map<Integer,String> row:page)total+=row.size();
            check(total==pageKeys.size(),"unique keys on page");
            for(int code:pageKeys)if(code!=KeyEvent.KEYCODE_SWITCH_CHARSET)
                check(WebKeySpec.forAndroid(code)!=null&&KeyboardPages.nativeSequence(code).length>0,"dispatchable web and native key "+code);
        }
        check(WebKeySpec.forAndroid(KeyEvent.KEYCODE_SWITCH_CHARSET)==null&&KeyboardPages.nativeSequence(KeyEvent.KEYCODE_SWITCH_CHARSET).length==0,"charset UI action never sent to engine");
        int[] codes={KeyEvent.KEYCODE_AT,KeyEvent.KEYCODE_POUND,KeyEvent.KEYCODE_NUMPAD_LEFT_PAREN,KeyEvent.KEYCODE_NUMPAD_RIGHT_PAREN};
        int[] digits={KeyEvent.KEYCODE_2,KeyEvent.KEYCODE_3,KeyEvent.KEYCODE_9,KeyEvent.KEYCODE_0};
        String[] labels={"@","#","(",")"};
        for(int i=0;i<codes.length;i++){
            check(labels[i].equals(WebKeySpec.forAndroid(codes[i]).key),"DOM logical symbol "+labels[i]);
            check(Arrays.equals(KeyboardPages.nativeSequence(codes[i]),new int[]{KeyEvent.KEYCODE_SHIFT_LEFT,digits[i]}),"SDL shifted symbol "+labels[i]);
        }
        check(WebKeySpec.forAndroid(KeyEvent.KEYCODE_NUMPAD_ADD).number==107&&WebKeySpec.forAndroid(KeyEvent.KEYCODE_NUMPAD_MULTIPLY).number==106&&WebKeySpec.forAndroid(KeyEvent.KEYCODE_NUMPAD_DIVIDE).number==111,"numeric keypad legacy keyCode");
        List<String> events=new ArrayList<>();HeldKeys held=new HeldKeys((code,down)->events.add(code+":"+down));
        int shift=KeyEvent.KEYCODE_SHIFT_LEFT,num=KeyEvent.KEYCODE_2;
        held.down(shift);
        for(int code:KeyboardPages.nativeSequence(KeyEvent.KEYCODE_AT))held.down(code);
        held.up(num);held.up(shift);
        check(events.equals(Arrays.asList(shift+":true",num+":true",num+":false")),"symbol chord preserves independently held Shift");
        held.releaseAll();check(events.get(events.size()-1).equals(shift+":false"),"release all clears modifier latch");
        // The vendor table methods return new collections; editing one never corrupts later calls.
        abc.get(0).clear();check(KeyboardPages.rows(KeyboardPages.LETTERS).get(0).size()==10,"keyboard pages independent");
    }
}

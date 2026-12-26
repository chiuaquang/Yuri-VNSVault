package com.hatkid.mkxpz;

import java.util.*;

/** Iterative value search over engine-exposed numeric state only, inspired by
 * Tsumigeya LiveAssistanceScanner. Never reads process memory or executes code. */
final class TrainerValueScan {
    enum Mode {
        EXACT("Chính xác",1), ABOVE("Lớn hơn",1), BELOW("Nhỏ hơn",1), RANGE("Trong khoảng",2),
        UNKNOWN("Chưa biết giá trị",0), INCREASED("Đã tăng",0), INCREASED_BY("Tăng đúng số",1),
        DECREASED("Đã giảm",0), DECREASED_BY("Giảm đúng số",1),
        CHANGED("Đã thay đổi",0), UNCHANGED("Không thay đổi",0);
        final String label;final int inputs;
        Mode(String text,int inputs){label=text;this.inputs=inputs;}
        boolean relative(){return ordinal()>=INCREASED.ordinal();}
    }
    private final LinkedHashMap<String,Double> previous=new LinkedHashMap<>();
    private final LinkedHashMap<String,Double> compareFrom=new LinkedHashMap<>();
    private int step;
    int step(){return step;}
    int count(){return previous.size();}
    boolean contains(String key){return step==0||previous.containsKey(key);}
    Double old(String key){return compareFrom.get(key);}
    void clear(){step=0;previous.clear();compareFrom.clear();}
    static Double number(Object value){
        if(!(value instanceof Number))return null;
        double d=((Number)value).doubleValue();
        return Double.isFinite(d)&&Math.abs(d)<=1e12?d:null;
    }
    static Mode[] modes(boolean next){
        ArrayList<Mode> out=new ArrayList<>();
        for(Mode m:Mode.values())if(next?m!=Mode.UNKNOWN:!m.relative())out.add(m);
        return out.toArray(new Mode[0]);
    }
    void scan(Map<String,Object> values,Mode mode,Double a,Double b){
        if(mode.relative()&&step==0)throw new IllegalArgumentException("Hãy quét lần đầu trước");
        if(mode.inputs>0&&!finite(a)||mode.inputs>1&&!finite(b))throw new IllegalArgumentException("Nhập số hợp lệ");
        if((mode==Mode.INCREASED_BY||mode==Mode.DECREASED_BY)&&a<0)throw new IllegalArgumentException("Mức thay đổi phải không âm");
        LinkedHashMap<String,Double> next=new LinkedHashMap<>(),older=new LinkedHashMap<>();
        for(Map.Entry<String,Object> entry:values.entrySet()){
            Double now=number(entry.getValue());if(now==null)continue;
            String key=entry.getKey();Double old=previous.get(key);
            if(step>0&&old==null)continue;
            if(matches(now,old,mode,a,b)){next.put(key,now);if(old!=null)older.put(key,old);}
        }
        previous.clear();previous.putAll(next);compareFrom.clear();compareFrom.putAll(older);step++;
    }
    private static boolean finite(Double n){return n!=null&&Double.isFinite(n)&&Math.abs(n)<=1e12;}
    private static boolean matches(double now,Double old,Mode mode,Double a,Double b){
        switch(mode){
            case EXACT:return now==a;
            case ABOVE:return now>a;
            case BELOW:return now<a;
            case RANGE:return now>=Math.min(a,b)&&now<=Math.max(a,b);
            case UNKNOWN:return true;
            case INCREASED:return now>old;
            case INCREASED_BY:return Math.abs((now-old)-a)<=1e-6;
            case DECREASED:return now<old;
            case DECREASED_BY:return Math.abs((old-now)-a)<=1e-6;
            case CHANGED:return now!=old;
            case UNCHANGED:return now==old;
            default:return false;
        }
    }
}

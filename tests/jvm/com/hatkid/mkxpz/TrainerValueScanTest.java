package com.hatkid.mkxpz;

import java.util.*;

/** Regression for iterative RGSS number search, using the exact model used by UI. */
public final class TrainerValueScanTest {
    static void ok(boolean v,String label){if(!v)throw new AssertionError(label);System.out.println("PASS "+label);}
    static Map<String,Object> map(Object... raw){Map<String,Object> out=new LinkedHashMap<>();for(int i=0;i<raw.length;i+=2)out.put((String)raw[i], raw[i+1]);return out;}
    public static void main(String[] args){
        TrainerValueScan scanner=new TrainerValueScan();
        Map<String,Object> initial=map("gold",100,"actor:1:hp",100L,"actor:1:mp",40,"variables:1",100.0,"switches:1",true,"text","100","nonfinite",Double.NaN);
        scanner.scan(initial,TrainerValueScan.Mode.EXACT,100.0,null);
        ok(scanner.count()==3&&scanner.step()==1&&!scanner.contains("switches:1")&&!scanner.contains("text"),"Exact numeric scan rejects flags/strings/non-finite");
        Map<String,Object> changed=map("gold",110,"actor:1:hp",90,"actor:1:mp",100,"variables:1",100);
        scanner.scan(changed,TrainerValueScan.Mode.INCREASED_BY,10.0,null);
        ok(scanner.count()==1&&scanner.contains("gold")&&scanner.old("gold")==100.0&&!scanner.contains("actor:1:mp"),"Next scan intersects prior candidates and checks precise delta");
        scanner.scan(map("gold",110L),TrainerValueScan.Mode.UNCHANGED,null,null);
        ok(scanner.count()==1&&scanner.step()==3,"Integer/double JSON types compare by numeric value");
        scanner.scan(map("gold",105),TrainerValueScan.Mode.DECREASED_BY,5.0,null);
        ok(scanner.count()==1,"Decrease by exact amount");
        scanner.scan(map("gold",104),TrainerValueScan.Mode.DECREASED,null,null);
        ok(scanner.count()==1,"Decrease comparison");
        scanner.clear();scanner.scan(initial,TrainerValueScan.Mode.RANGE,45.0,130.0);
        ok(scanner.count()==3,"Range scan");
        scanner.clear();scanner.scan(initial,TrainerValueScan.Mode.ABOVE,50.0,null);
        ok(scanner.count()==3,"Greater-than scan");
        scanner.clear();scanner.scan(initial,TrainerValueScan.Mode.BELOW,50.0,null);
        ok(scanner.count()==1&&scanner.contains("actor:1:mp"),"Less-than scan");
        scanner.clear();scanner.scan(initial,TrainerValueScan.Mode.UNKNOWN,null,null);
        ok(scanner.count()==4,"Unknown first scan uses numeric state only");
        scanner.scan(changed,TrainerValueScan.Mode.CHANGED,null,null);
        ok(scanner.count()==3&&!scanner.contains("variables:1"),"Changed scan compares previous snapshot exactly");
        scanner.scan(map("gold",110),TrainerValueScan.Mode.UNCHANGED,null,null);
        ok(scanner.count()==1,"Removed actor/variable cannot re-enter scan");
        scanner.clear();
        boolean rejected=false;try{scanner.scan(initial,TrainerValueScan.Mode.CHANGED,null,null);}catch(IllegalArgumentException e){rejected=true;}
        ok(rejected&&scanner.step()==0,"Relative mode requires first scan");
        rejected=false;try{scanner.scan(initial,TrainerValueScan.Mode.EXACT,Double.POSITIVE_INFINITY,null);}catch(IllegalArgumentException e){rejected=true;}
        ok(rejected&&scanner.step()==0,"Invalid scan input cannot alter candidates");
    }
}

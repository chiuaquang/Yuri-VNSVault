package com.tyranor.runtime.wolf
fun main() {
    val p=GamePointer()
    val a=PointerSample(30,50,1)
    val b=PointerSample(100,120,0)
    check(p.down(1,a));check(p.up(1,b));check(p.hasPending)
    check(p.read()==a);check(p.read()==b);check(!p.hasPending)
    println("PASS quick touch preserves down and up coordinates")
    check(p.down(2,a));check(!p.down(3,a));check(p.move(2,PointerSample(40,60,1)))
    check(p.up(2,b));check(p.down(3,PointerSample(70,90,1)));check(p.up(3,b))
    check(p.read()==a);check(p.read()==b);check(p.read()==PointerSample(70,90,1));check(p.read()==b)
    println("PASS consecutive taps do not overwrite earlier edges")
    p.down(4,a);p.clear();check(!p.hasPending&&p.read()==PointerSample.Outside)
    check(PointerSample.fromViewport(.5f,.625f,1280,720,1)==PointerSample(640,450,1))
    println("PASS focus loss clears input and viewport maps native coordinates")
}

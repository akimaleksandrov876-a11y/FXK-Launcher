package com.fxk.orbit.effects;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ParticlePoolTest {
    @Test void capacityAndRenderOrder(){
        var pool=new ParticlePool(4);
        for(int i=0;i<4;i++)pool.add().start(i*2,0,0,0,0,0,0,0,20,0,0,1);
        assertEquals(2,pool.sort(0,0,0,5));
        assertSame(pool.get(2),pool.visible(0));
        assertSame(pool.get(1),pool.visible(1));
        var first=pool.get(0);
        assertSame(first,pool.add());
        assertEquals(4,pool.size);
        pool.remove(1);assertEquals(3,pool.size);
        assertEquals(6,pool.get(1).x);
        pool.clear();assertEquals(0,pool.sort(0,0,0,5));
    }
    @Test void interpolationIsRelativeToLastTickAndAlphaIsBounded(){
        var p=new ParticlePool(1).add();
        p.start(29_000_000,128,3,0.0625f,0,-0.25f,1,0,34,0,0,1);
        assertEquals(0,p.fade(0));p.move();
        assertEquals(29_000_000,p.oldX);assertEquals(29_000_000.0625,p.x);
        for(;p.age<=p.life;p.age++)for(float t=0;t<=1;t+=0.2f)assertTrue(p.fade(t)>=0 && p.fade(t)<=1);
        assertEquals(0,p.fade(1));
    }
}

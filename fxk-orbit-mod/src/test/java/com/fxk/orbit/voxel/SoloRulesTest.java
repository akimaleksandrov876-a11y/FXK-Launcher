package com.fxk.orbit.voxel;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class SoloRulesTest {
    @Test void onlyOneCombinationOfClientSignalsAllowsActivation() {
        for(int bits=0;bits<128;bits++) {
            assertEquals(bits==123,SoloRules.client((bits&1)!=0,(bits&2)!=0,(bits&4)!=0,(bits&8)!=0,
                    (bits&16)!=0,(bits&32)!=0,(bits&64)!=0),"bits="+bits);
        }
    }
    @Test void lanAndNonOwnerAndShutdownAreRejectedEvenWhenAlone() {
        for(int bits=0;bits<32;bits++)for(int size=0;size<4;size++) {
            assertEquals(bits==21 && size==1,SoloRules.server((bits&1)!=0,(bits&2)!=0,(bits&4)!=0,
                    (bits&8)!=0,(bits&16)!=0,size));
        }
    }
    @Test void teleportNeverExceedsFifty() {
        assertTrue(SoloRules.inRange(2500,50));
        for(double n:new double[]{2500.1,-1,Double.NaN,Double.POSITIVE_INFINITY})assertFalse(SoloRules.inRange(n,50));
        assertFalse(SoloRules.inRange(4,51));assertFalse(SoloRules.inRange(101,10));
    }
}

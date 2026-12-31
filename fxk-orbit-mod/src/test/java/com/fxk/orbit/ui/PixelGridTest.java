package com.fxk.orbit.ui;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PixelGridTest {
    @Test void diagonalStrokeWithMirrorAndUndo() {
        var grid=new PixelGrid();grid.begin();grid.line(0,123,true);grid.line(255,123,true);grid.end();
        for(int i=0;i<16;i++){assertEquals(123,grid.pixels[i*17]);assertEquals(123,grid.pixels[15+i*15]);}
        int[] picture=grid.pixels.clone();grid.undo(false);assertArrayEquals(new int[256],grid.pixels);
        grid.undo(true);assertArrayEquals(picture,grid.pixels);
    }
    @Test void fillCannotWrapToNextLine() {
        var grid=new PixelGrid();grid.begin();grid.line(8,1,false);grid.line(248,1,false);grid.end();
        grid.begin();grid.fill(2,2);grid.end();assertEquals(2,grid.pixels[240]);assertEquals(0,grid.pixels[15]);
        grid.undo(false);assertEquals(0,grid.pixels[2]);assertEquals(1,grid.pixels[248]);
    }
}

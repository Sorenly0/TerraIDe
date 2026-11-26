package ru.gravityforest.terrainmorph.core;

import java.util.List;

public final class BrushVolume3DTest {
    private static long checks;
    private static void verify(boolean condition,String message) {
        checks++;
        if(!condition)throw new AssertionError(message);
    }
    public static void main(String[] args) {
        String[] shapes={"circle","oval","square","rectangle","diamond"};
        for(String shape:shapes)for(int radius=1;radius<=16;radius++)for(int secondary=1;secondary<=16;secondary++){
            verify(BrushVolume.contains(shape,0,0,0,radius,secondary),"missing center");
            int rv=BrushVolume.halfV(shape,radius,secondary);
            for(int n=-radius-1;n<=radius+1;n++)for(int v=-rv-1;v<=rv+1;v++)for(int u=-radius-1;u<=radius+1;u++) {
                boolean inside=BrushVolume.contains(shape,u,v,n,radius,secondary);
                verify(inside==BrushVolume.contains(shape,-u,-v,-n,radius,secondary),"asymmetry");
                if(Math.abs(u)>radius || Math.abs(v)>rv || Math.abs(n)>radius)verify(!inside,"outside bounds");
                if(n==0) verify(inside==BrushFootprint.contains(shape,u,v,radius,secondary),"wrong central slice");
            }
        }
        for(String face:new String[]{"up","down","east","west","north","south"}){
            for(String shape:shapes)for(int r=1;r<=16;r++){
                List<BiomeBrushArea.Span> spans=BiomeBrushArea.spans(-103,-29,46,face,shape,r,5,1,-64,319);
                verify(!spans.isEmpty(),"empty biome area");
                for(BiomeBrushArea.Span span:spans){
                    verify(span.minX()<=span.maxX(),"invalid span");
                    verify(span.minY()%4==0 && span.minX()%4==0 && span.minZ()%4==0,"unaligned quart cell");
                    verify(span.cells()>0,"empty span");
                }
            }
        }
        verify(BrushVolume.contains("square",2,2,2,2,2),"cube must contain corner");
        verify(!BrushVolume.contains("circle",2,2,2,2,2),"sphere must reject corner");
        verify(!BrushVolume.contains("circle",0,0,3,2,2),"sphere must reject distant depth");
        verify(BrushVolume.contains("oval",0,5,0,3,5),"ellipsoid must accept secondary extent");
        verify(!BrushVolume.contains("oval",0,6,0,3,5),"ellipsoid beyond secondary extent");
        System.out.println("PASS "+checks+" volumetric geometry and biome tests");
    }
}

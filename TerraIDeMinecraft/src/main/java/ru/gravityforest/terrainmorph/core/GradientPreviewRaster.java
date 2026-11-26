package ru.gravityforest.terrainmorph.core;

import java.util.*;
import java.util.function.ToIntFunction;

/**
 * UI-owned, resource-revision-aware raster cache. The exact old dither and
 * band formulas are retained; consecutive equal colors are coalesced.
 * Cache size is bounded (four recent geometries) and no GPU/world objects
 * are retained. All calls belong to the client/render thread.
 */
public final class GradientPreviewRaster {
    public record Run(int row,int from,int to,int color) {}
    public record Raster(int columns,int rows,List<Run> runs) {}
    private List<String> stops=List.of();
    private List<Integer> weights=List.of();
    private int softness;
    private long revision=Long.MIN_VALUE;
    private final Raster[] values=new Raster[4];
    private final int[] widths=new int[4],heights=new int[4];
    private final boolean[] ribbons=new boolean[4];
    private int replace;
    private int[] palette;

    private void prepare(List<String> ids,List<Integer> shares,int blend,long rev,ToIntFunction<String> color) {
        if(palette!=null && revision==rev && softness==blend && stops.equals(ids) && weights.equals(shares))return;
        if(ids.isEmpty() || ids.size()!=shares.size())throw new IllegalArgumentException("palette");
        stops=List.copyOf(ids);weights=List.copyOf(shares);softness=blend;revision=rev;
        palette=new int[ids.size()];
        for(int i=0;i<palette.length;i++)palette[i]=0xFF000000|color.applyAsInt(ids.get(i));
        Arrays.fill(values,null);replace=0;
    }
    public Raster transition(List<String> ids,List<Integer> shares,int blend,long rev,int width,int height,
                             ToIntFunction<String> color) {
        return raster(ids,shares,blend,rev,width,height,false,color);
    }
    public Raster ribbon(List<String> ids,List<Integer> shares,int blend,long rev,int width,
                         ToIntFunction<String> color) {
        return raster(ids,shares,blend,rev,width,1,true,color);
    }
    private Raster raster(List<String> ids,List<Integer> shares,int blend,long rev,int width,int height,boolean ribbon,
                          ToIntFunction<String> color) {
        if(width<1||height<1)throw new IllegalArgumentException("geometry");
        prepare(ids,shares,blend,rev,color);
        for(int i=0;i<values.length;i++)if(values[i]!=null&&widths[i]==width&&heights[i]==height&&ribbons[i]==ribbon)return values[i];
        int columns=ribbon?(width+1)/2:Math.max(stops.size(),(width+1)/2);
        int rows=ribbon?1:Math.max(1,(height+1)/2);
        List<Integer> proportions=ribbon?weights:GradientWeights.normalize(stops,weights);
        int[] bands=ribbon?null:GradientPreviewBands.indices(proportions,columns);
        var dither=GradientDither.prepare(proportions,softness);
        var runs=new ArrayList<Run>();
        for(int row=0;row<rows;row++){
            int start=0,previous=0;
            for(int col=0;col<columns;col++){
                int index;
                if(ribbon)index=dither.index((col*2+0.5)/(double)width,col*6,0,0);
                else {
                    int base=bands[col],mixed=dither.index((col+0.5)/(double)columns,col*2,row*2,0);
                    index=Math.abs(mixed-base)<=1?mixed:base;
                }
                int rgb=palette[index];
                if(col==0)previous=rgb;
                else if(previous!=rgb){runs.add(new Run(row,start,col,previous));start=col;previous=rgb;}
            }
            runs.add(new Run(row,start,columns,previous));
        }
        Raster result=new Raster(columns,rows,List.copyOf(runs));
        int slot=replace++&(values.length-1);
        widths[slot]=width;heights[slot]=height;ribbons[slot]=ribbon;values[slot]=result;
        return result;
    }
    public void clear(){palette=null;Arrays.fill(values,null);stops=List.of();weights=List.of();}
}

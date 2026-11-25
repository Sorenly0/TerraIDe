package ru.gravityforest.terrainmorph.core;

import java.util.ArrayList;
import java.util.List;

/** Converts a frozen row-major raster into exact horizontal color runs. */
public final class PixelRuns {
    public record Run(int row,int from,int to,int color){}
    private int[] source;
    private int columns,rows;
    private List<Run> runs=List.of();
    /** Input must remain immutable while cached. */
    public List<Run> resolve(int[] colors,int columns,int rows){
        if(columns<=0||rows<=0||colors.length!=Math.multiplyExact(columns,rows))throw new IllegalArgumentException("raster dimensions");
        if(source==colors&&this.columns==columns&&this.rows==rows)return runs;
        var result=new ArrayList<Run>();
        for(int y=0;y<rows;y++){
            int start=0,color=colors[y*columns];
            for(int x=1;x<columns;x++)if(colors[y*columns+x]!=color){
                result.add(new Run(y,start,x,color));start=x;color=colors[y*columns+x];
            }
            result.add(new Run(y,start,columns,color));
        }
        source=colors;this.columns=columns;this.rows=rows;runs=List.copyOf(result);return runs;
    }
}
